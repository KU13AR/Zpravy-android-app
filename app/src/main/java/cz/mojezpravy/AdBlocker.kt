package cz.mojezpravy

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import android.webkit.WebResourceResponse
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Blokátor reklam podle seznamu domén.
 * - vestavěný seznam: assets/adhosts.txt
 * - stažený seznam: StevenBlack/hosts (jednou týdně sám přes Wi-Fi, nebo ručně v Nastavení)
 * Blokuje doménu i všechny její subdomény. Hlavní stránka webu se neblokuje nikdy.
 */
object AdBlocker {
    const val REMOTE_URL = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"
    private const val REMOTE_FILE = "adhosts_remote.txt"
    private val WHITESPACE = Regex("\\s+")

    /** Menší stažený seznam je nejspíš chybný a nepoužije se. */
    private const val MIN_DOMAINS = 10_000
    private val MAX_AGE = TimeUnit.DAYS.toMillis(7)
    private val RETRY_AFTER = TimeUnit.DAYS.toMillis(1)

    @Volatile
    private var hosts: Set<String> = emptySet()

    /** Počet blokovaných domén (stav pro Nastavení). */
    var count by mutableIntStateOf(0)
        private set

    /** Kdy byl seznam naposledy ověřen nebo stažen, 0 = nikdy (stav pro Nastavení). */
    var updatedAt by mutableLongStateOf(0L)
        private set

    private val autoRunning = AtomicBoolean(false)

    private fun prefs(context: Context) = context.getSharedPreferences("zpravy", Context.MODE_PRIVATE)

    /** Načte vestavěný i stažený seznam. Volat mimo hlavní vlákno. */
    fun load(context: Context) {
        val set = HashSet<String>()
        context.assets.open("adhosts.txt").bufferedReader().useLines { parseInto(it, set) }
        val remote = File(context.filesDir, REMOTE_FILE)
        if (remote.exists()) remote.bufferedReader().useLines { parseInto(it, set) }
        hosts = set
        count = set.size
        updatedAt = if (remote.exists()) prefs(context).getLong("ads_updated", remote.lastModified()) else 0L
    }

    /** Stáhne aktuální veřejný seznam (jen když se změnil) a načte ho. Volat mimo hlavní vlákno. */
    @Synchronized
    fun downloadUpdate(context: Context) {
        val target = File(context.filesDir, REMOTE_FILE)
        val prefs = prefs(context)
        val etag = downloadTo(
            REMOTE_URL,
            target,
            etag = if (target.exists()) prefs.getString("ads_etag", null) else null,
            check = { file ->
                val set = HashSet<String>()
                file.bufferedReader().useLines { parseInto(it, set) }
                if (set.size < MIN_DOMAINS) throw IOException("Stažený seznam není úplný")
            },
        )
        prefs.edit().putString("ads_etag", etag).putLong("ads_updated", System.currentTimeMillis()).remove("ads_failed").apply()
        load(context)
    }

    /** Na pozadí obnoví seznam starší než týden, jen přes neměřené připojení (Wi-Fi). Chyby nehlásí. */
    fun autoUpdate(context: Context, settings: AppSettings) {
        if (!settings.adAutoUpdate || !autoRunning.compareAndSet(false, true)) return
        thread(priority = Thread.MIN_PRIORITY) {
            try {
                val now = System.currentTimeMillis()
                val failedAt = prefs(context).getLong("ads_failed", 0L)
                if (now - updatedAt > MAX_AGE && now - failedAt > RETRY_AFTER && isUnmetered(context)) {
                    try {
                        downloadUpdate(context)
                    } catch (e: Exception) {
                        Log.w("AdBlocker", "Automatická aktualizace selhala, další pokus nejdřív za den", e)
                        prefs(context).edit().putLong("ads_failed", now).apply()
                    }
                }
            } finally {
                autoRunning.set(false)
            }
        }
    }

    private fun isUnmetered(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun parseInto(lines: Sequence<String>, set: MutableSet<String>) {
        lines.forEach { raw ->
            val line = raw.substringBefore('#').trim().lowercase()
            if (line.isEmpty()) return@forEach
            val parts = line.split(WHITESPACE)
            val host = if (parts.size > 1 && (parts[0] == "0.0.0.0" || parts[0] == "127.0.0.1")) parts[1] else parts[0]
            if (host.contains('.') && host != "0.0.0.0" && host != "localhost") set.add(host)
        }
    }

    fun isAd(uri: Uri): Boolean {
        val set = hosts
        if (set.isEmpty()) return false
        var h = uri.host?.lowercase() ?: return false
        while (true) {
            if (h in set) return true
            val dot = h.indexOf('.')
            if (dot < 0) return false
            h = h.substring(dot + 1)
            if (!h.contains('.')) return false
        }
    }

    /**
     * Odpověď místo reklamy. Musí to být chyba, ne prázdný úspěch: přehrávače videa pak vědí, že se
     * reklama nebo měření nenačetly, a pustí video rovnou. Jinak na ně čekají.
     */
    fun blockedResponse() =
        WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    /** Skryje prázdná místa po reklamních blocích. Selektory jsou záměrně opatrné. */
    const val HIDE_JS = """
        (function(){
          if (document.getElementById('mz-adhide')) return;
          var s = document.createElement('style');
          s.id = 'mz-adhide';
          s.textContent = '.adsbygoogle,ins.adsbygoogle,[id^="google_ads"],[id^="div-gpt-ad"],' +
            'iframe[src*="doubleclick"],iframe[id^="google_ads"],[id*="sklik"],[class*="sklik"]' +
            '{display:none!important}';
          (document.head || document.documentElement).appendChild(s);
        })();
    """
}

/**
 * Stáhne soubor přes HTTPS do cíle (přes dočasný soubor, aby se při chybě nepoškodil starý).
 * @param etag verze, kterou už máme: když se na serveru nezměnila, nic se nestahuje
 * @param check vyhodí výjimku, když stažený obsah není v pořádku
 * @return ETag aktuální verze
 */
fun downloadTo(url: String, target: File, etag: String? = null, check: (File) -> Unit = {}): String? {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 15_000
    conn.readTimeout = 60_000
    conn.instanceFollowRedirects = true
    conn.setRequestProperty("User-Agent", "Zpravy-Android")
    if (etag != null) conn.setRequestProperty("If-None-Match", etag)
    try {
        val code = conn.responseCode
        if (code == HttpURLConnection.HTTP_NOT_MODIFIED) return etag
        if (code !in 200..299) throw IOException("Server vrátil HTTP $code")
        val tmp = File(target.parentFile, target.name + ".tmp")
        conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        try {
            check(tmp)
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
        if (!tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) throw IOException("Nelze uložit ${target.name}")
        }
        return conn.getHeaderField("ETag")
    } finally {
        conn.disconnect()
    }
}

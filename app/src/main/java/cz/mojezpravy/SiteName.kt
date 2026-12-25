package cz.mojezpravy

import android.text.Html
import java.net.HttpURLConnection
import java.net.URL

/** Název webu pro ruční přidání: co web sám o sobě uvádí, jinak jeho doména. Volat mimo hlavní vlákno. */
fun findSiteName(url: String): String {
    val host = hostOf(url)
    val html = runCatching { readStart(httpsUrl(url)) }.getOrNull() ?: return host
    return siteNameFrom(html, host)
}

private const val MAX_NAME = 30
private val META = Regex("<meta\\s[^>]*>", RegexOption.IGNORE_CASE)
private val CONTENT = Regex("content\\s*=\\s*(\"([^\"]*)\"|'([^']*)')", RegexOption.IGNORE_CASE)
private val TITLE = Regex("<title[^>]*>([^<]*)</title>", RegexOption.IGNORE_CASE)
private val SEPARATOR = Regex("\\s+[-–—|·•:]\\s+|\\s*[|•:]\\s+")

private fun siteNameFrom(html: String, host: String): String {
    fun clean(s: String) = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString().trim()

    val meta = META.findAll(html).firstOrNull { "og:site_name" in it.value }?.value
        ?.let { CONTENT.find(it) }?.let { it.groupValues[2] + it.groupValues[3] }?.let(::clean)
    if (!meta.isNullOrEmpty() && meta.length <= MAX_NAME) return meta

    // Titulek bývá „Název – slogan“, vezme se část, která odpovídá doméně
    val label = host.substringBeforeLast('.').substringAfterLast('.')
    return TITLE.find(html)?.groupValues?.get(1)?.let(::clean).orEmpty().split(SEPARATOR).map { it.trim() }
        .filter { it.length in 2..MAX_NAME }
        .firstOrNull { part ->
            val letters = part.searchable().filter { it.isLetterOrDigit() }
            letters.isNotEmpty() && (label.filter { it.isLetterOrDigit() } in letters || letters in label)
        } ?: host
}

/** Začátek stránky, hlavička s názvem bývá v prvních desítkách kB. */
private fun readStart(url: String): String {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 5_000
    conn.readTimeout = 5_000
    conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Mobile")
    try {
        if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
        val bytes = java.io.ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buffer = ByteArray(8192)
            while (bytes.size() < 200_000) {
                val n = input.read(buffer)
                if (n < 0) break
                bytes.write(buffer, 0, n)
            }
        }
        val raw = bytes.toByteArray()
        val declared = Regex("charset=[\"']?([\\w-]+)", RegexOption.IGNORE_CASE)
            .find(conn.contentType.orEmpty() + " " + String(raw, 0, minOf(raw.size, 2048), Charsets.ISO_8859_1))?.groupValues?.get(1)
        return String(raw, runCatching { charset(declared ?: "UTF-8") }.getOrDefault(Charsets.UTF_8))
    } finally {
        conn.disconnect()
    }
}

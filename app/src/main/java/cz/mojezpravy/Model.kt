package cz.mojezpravy

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Jeden zpravodajský web.
 * @param enabled zobrazit v záložkách
 * @param rememberLogin pamatovat přihlášení a volby webu (jazyk…) v jeho vlastním profilu
 * @param blockAds blokovat reklamy na tomto webu (vypněte např. u webu s předplatným)
 * @param darken smí se web bez vlastní tmavé verze ztmavit (jen když je to zapnuté v nastavení)
 * @param fontPercent velikost písma tohoto webu v procentech, násobí se s velikostí z nastavení (100 = beze změny)
 */
data class Source(
    val id: String,
    val name: String,
    val url: String,
    val group: String,
    val enabled: Boolean = true,
    val custom: Boolean = false,
    val rememberLogin: Boolean = true,
    val blockAds: Boolean = true,
    val darken: Boolean = true,
    val fontPercent: Int = 100,
)

/** Povolená velikost písma jednoho webu ([Source.fontPercent]) a krok tlačítek. */
val FONT_RANGE = 50..200
const val FONT_STEP = 10

/** Weby, které jsou v "Moje weby" po první instalaci. */
object DefaultSites {
    val all = listOf(
        Source("ct24", "ČT24", "https://ct24.ceskatelevize.cz/", "Česko"),
        Source("irozhlas", "iRozhlas", "https://www.irozhlas.cz/", "Česko"),
        Source("seznamzpravy", "Seznam Zprávy", "https://www.seznamzpravy.cz/", "Česko"),
        Source("novinky", "Novinky", "https://www.novinky.cz/", "Česko"),
        Source("idnes", "iDNES", "https://www.idnes.cz/", "Česko"),
        Source("aktualne", "Aktuálně", "https://zpravy.aktualne.cz/", "Česko"),
        Source("denikn", "Deník N", "https://denikn.cz/", "Česko"),
        Source("denik", "Deník", "https://www.denik.cz/", "Česko"),
    )

    /** Výchozí weby do verze 0.8, pro toho, kdo si seznam nikdy neupravil, a nemá ho proto uložený. */
    val beforeUpdate = all + listOf(
        Source("bbc", "BBC News", "https://www.bbc.com/news", "Svět"),
        Source("reuters", "Reuters", "https://www.reuters.com/", "Svět"),
        Source("apnews", "AP News", "https://apnews.com/", "Svět"),
    )
}

/** Seřadí zdroje podle kategorií (v pořadí, v jakém se kategorie poprvé objeví). */
fun List<Source>.groupedOrder(): List<Source> {
    val groups = map { it.group }.distinct()
    return groups.flatMap { g -> filter { it.group == g } }
}

/** Doména bez www. */
fun hostOf(url: String): String =
    (android.net.Uri.parse(url).host ?: url).lowercase().removePrefix("www.")

/** Weby, které v různých seznamech mají jinou doménu. */
private val sameSites = mapOf(
    "zpravy.aktualne.cz" to "aktualne.cz",
    "ihned.cz" to "hn.cz",
    "isport.cz" to "isport.blesk.cz",
)

/** Doména pro porovnání, jestli už web v seznamu je. */
fun siteHost(url: String): String = hostOf(url).let { sameSites[it] ?: it }

/** Stejná stránka bez ohledu na http/https, www. a lomítko na konci. */
fun samePage(a: String, b: String): Boolean {
    fun key(url: String) = siteHost(url) + url.substringAfter("://").dropWhile { it != '/' }.trimEnd('/')
    return key(a) == key(b)
}

/** Uložený seznam "Moje weby". */
class SourceStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("zpravy", Context.MODE_PRIVATE)

    /** Seznam pro první spuštění. Hned se uloží, aby ho pozdější změna výchozích webů neovlivnila. */
    private fun firstList(): List<Source> {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val updated = info.lastUpdateTime != info.firstInstallTime
        return (if (updated) DefaultSites.beforeUpdate else DefaultSites.all).also(::save)
    }

    fun load(): List<Source> {
        val raw = prefs.getString("sources_v2", null) ?: return firstList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Source(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    url = o.getString("url"),
                    group = o.optString("group", "Vlastní"),
                    enabled = o.optBoolean("enabled", true),
                    custom = o.optBoolean("custom", false),
                    rememberLogin = o.optBoolean("rememberLogin", true),
                    blockAds = o.optBoolean("blockAds", true),
                    darken = o.optBoolean("darken", true),
                    fontPercent = o.optInt("fontPercent", 100).coerceIn(FONT_RANGE),
                )
            }
        } catch (e: Exception) {
            DefaultSites.all
        }
    }

    fun save(list: List<Source>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("name", it.name)
                put("url", it.url)
                put("group", it.group)
                put("enabled", it.enabled)
                put("custom", it.custom)
                put("rememberLogin", it.rememberLogin)
                put("blockAds", it.blockAds)
                put("darken", it.darken)
                put("fontPercent", it.fontPercent)
            })
        }
        prefs.edit().putString("sources_v2", arr.toString()).apply()
    }
}

/** Nastavení celé aplikace. Čte se přímo ze SharedPreferences (i z vláken WebView). */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("zpravy", Context.MODE_PRIVATE)

    var adBlock: Boolean
        get() = prefs.getBoolean("adblock", true)
        set(v) = prefs.edit().putBoolean("adblock", v).apply()

    /** Jednou týdně sám obnovit seznam reklam (jen přes Wi-Fi). */
    var adAutoUpdate: Boolean
        get() = prefs.getBoolean("ads_auto", true)
        set(v) = prefs.edit().putBoolean("ads_auto", v).apply()

    /** Výchozí hodnota "Pamatovat přihlášení" pro nově přidané weby. */
    var rememberNewSites: Boolean
        get() = prefs.getBoolean("remember_new", true)
        set(v) = prefs.edit().putBoolean("remember_new", v).apply()

    /** Velikost písma na webech v procentech (100 = výchozí). */
    var textZoom: Int
        get() = prefs.getInt("text_zoom", 100)
        set(v) = prefs.edit().putInt("text_zoom", v).apply()

    /** Velikost horní lišty, záložek a jejich nabídek v procentech, násobí se s velikostí písma v Androidu. */
    var menuScale: Int
        get() = prefs.getInt("menu_scale", 100)
        set(v) = prefs.edit().putInt("menu_scale", v).apply()

    /** Tmavý vzhled aplikace a webů, které tmavou verzi mají. */
    var darkMode: Boolean
        get() = prefs.getBoolean("dark", false)
        set(v) = prefs.edit().putBoolean("dark", v).apply()

    /** V tmavém režimu ztmavit i weby, které vlastní tmavou verzi nemají. */
    var darkenSites: Boolean
        get() = prefs.getBoolean("darken_sites", false)
        set(v) = prefs.edit().putBoolean("darken_sites", v).apply()

    /** Nápověda k podržení záložky už byla potvrzená. */
    var tabHintSeen: Boolean
        get() = prefs.getBoolean("hint_tabs", false)
        set(v) = prefs.edit().putBoolean("hint_tabs", v).apply()

    /** Po spuštění otevřít první záložku zleva, jinak naposledy otevřený web. */
    var startWithFirst: Boolean
        get() = prefs.getBoolean("start_first", false)
        set(v) = prefs.edit().putBoolean("start_first", v).apply()

    var lastTab: String?
        get() = prefs.getString("last_tab", null)
        set(v) = prefs.edit().putString("last_tab", v).apply()
}

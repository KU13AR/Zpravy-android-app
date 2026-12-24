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

/**
 * Doporučené weby. U položek s enabled = true se objeví v "Moje weby" při prvním spuštění,
 * ostatní jsou k přidání v Přidat web → Doporučené.
 */
object Recommended {
    val all = listOf(
        // Česko
        Source("ct24", "ČT24", "https://ct24.ceskatelevize.cz/", "Česko"),
        Source("irozhlas", "iRozhlas", "https://www.irozhlas.cz/", "Česko"),
        Source("seznamzpravy", "Seznam Zprávy", "https://www.seznamzpravy.cz/", "Česko"),
        Source("novinky", "Novinky", "https://www.novinky.cz/", "Česko"),
        Source("idnes", "iDNES", "https://www.idnes.cz/", "Česko"),
        Source("aktualne", "Aktuálně", "https://zpravy.aktualne.cz/", "Česko"),
        Source("denikn", "Deník N", "https://denikn.cz/", "Česko"),
        Source("denik", "Deník", "https://www.denik.cz/", "Česko"),
        Source("ihned", "iHNed", "https://ihned.cz/", "Česko", enabled = false),
        Source("e15", "E15", "https://www.e15.cz/", "Česko", enabled = false),
        Source("lidovky", "Lidovky", "https://www.lidovky.cz/", "Česko", enabled = false),
        Source("respekt", "Respekt", "https://www.respekt.cz/", "Česko", enabled = false),
        Source("ceskenoviny", "České noviny (ČTK)", "https://www.ceskenoviny.cz/", "Česko", enabled = false),
        Source("cnnprima", "CNN Prima News", "https://cnn.iprima.cz/", "Česko", enabled = false),
        Source("tn", "TN.cz", "https://tn.nova.cz/", "Česko", enabled = false),
        Source("echo24", "Echo24", "https://echo24.cz/", "Česko", enabled = false),
        Source("forum24", "Forum24", "https://www.forum24.cz/", "Česko", enabled = false),
        Source("reflex", "Reflex", "https://www.reflex.cz/", "Česko", enabled = false),
        Source("blesk", "Blesk", "https://www.blesk.cz/", "Česko", enabled = false),
        // Slovensko
        Source("dennikn_sk", "Denník N (SK)", "https://dennikn.sk/", "Slovensko", enabled = false),
        Source("sme", "SME", "https://www.sme.sk/", "Slovensko", enabled = false),
        Source("aktuality_sk", "Aktuality.sk", "https://www.aktuality.sk/", "Slovensko", enabled = false),
        // Svět
        Source("bbc", "BBC News", "https://www.bbc.com/news", "Svět"),
        Source("reuters", "Reuters", "https://www.reuters.com/", "Svět"),
        Source("apnews", "AP News", "https://apnews.com/", "Svět"),
        Source("guardian", "The Guardian", "https://www.theguardian.com/international", "Svět", enabled = false),
        Source("dw", "DW", "https://www.dw.com/en/", "Svět", enabled = false),
        Source("euronews", "Euronews", "https://www.euronews.com/", "Svět", enabled = false),
        Source("politico", "Politico Europe", "https://www.politico.eu/", "Svět", enabled = false),
        Source("aljazeera", "Al Jazeera", "https://www.aljazeera.com/", "Svět", enabled = false),
        Source("nytimes", "The New York Times", "https://www.nytimes.com/", "Svět", enabled = false),
        Source("economist", "The Economist", "https://www.economist.com/", "Svět", enabled = false),
        Source("ft", "Financial Times", "https://www.ft.com/", "Svět", enabled = false),
        Source("tagesschau", "Tagesschau", "https://www.tagesschau.de/", "Svět", enabled = false),
        Source("spiegel", "Der Spiegel", "https://www.spiegel.de/", "Svět", enabled = false),
        Source("lemonde", "Le Monde", "https://www.lemonde.fr/", "Svět", enabled = false),
        // Tech a věda
        Source("zive", "Živě.cz", "https://www.zive.cz/", "Tech a věda", enabled = false),
        Source("lupa", "Lupa.cz", "https://www.lupa.cz/", "Tech a věda", enabled = false),
        Source("osel", "OSEL.cz", "https://www.osel.cz/", "Tech a věda", enabled = false),
        Source("arstechnica", "Ars Technica", "https://arstechnica.com/", "Tech a věda", enabled = false),
        Source("theverge", "The Verge", "https://www.theverge.com/", "Tech a věda", enabled = false),
        Source("nature", "Nature News", "https://www.nature.com/news", "Tech a věda", enabled = false),
        Source("sciencemag", "Science News", "https://www.science.org/news", "Tech a věda", enabled = false),
        // Sport
        Source("ctsport", "ČT sport", "https://sport.ceskatelevize.cz/", "Sport", enabled = false),
        Source("sportcz", "Sport.cz", "https://www.sport.cz/", "Sport", enabled = false),
        Source("isport", "iSport", "https://isport.blesk.cz/", "Sport", enabled = false),
    )
}

/** Seřadí zdroje podle kategorií (v pořadí, v jakém se kategorie poprvé objeví). */
fun List<Source>.groupedOrder(): List<Source> {
    val groups = map { it.group }.distinct()
    return groups.flatMap { g -> filter { it.group == g } }
}

/** Doména bez www., pro porovnání, jestli už web v seznamu je. */
fun hostOf(url: String): String =
    (android.net.Uri.parse(url).host ?: url).lowercase().removePrefix("www.")

/** Uložený seznam "Moje weby". */
class SourceStore(context: Context) {
    private val prefs = context.getSharedPreferences("zpravy", Context.MODE_PRIVATE)

    private fun defaults() = Recommended.all.filter { it.enabled }

    fun load(): List<Source> {
        val raw = prefs.getString("sources_v2", null) ?: return defaults()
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
            defaults()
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

    var lastTab: String?
        get() = prefs.getString("last_tab", null)
        set(v) = prefs.edit().putString("last_tab", v).apply()
}

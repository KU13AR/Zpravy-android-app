package cz.mojezpravy

import android.content.Context
import java.io.File
import java.io.IOException
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Katalog zpravodajských webů z Wikidat, jak ho každý měsíc publikuje Datahub
 * (https://datahub.io/core/news-outlets, licence CC0).
 * Stáhne se při prvním otevření katalogu a uloží do telefonu, pak funguje offline.
 */
data class CatalogEntry(
    val name: String,
    val website: String,
    val countryCodes: List<String>,
    /** Jazyky česky, prázdné = v datech chybí. */
    val languages: List<String>,
    val type: String,
    /** Počet jazykových verzí Wikipedie apod. – hrubé měřítko známosti média. */
    val prominence: Int,
)

data class CountryOption(val code: String, val name: String, val count: Int)

val czech: Locale = Locale.Builder().setLanguage("cs").setRegion("CZ").build()

/** Text bez diakritiky a malými písmeny, pro hledání. */
fun String.searchable(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

object Catalog {
    const val URL = "https://datahub.io/core/news-outlets/_r/-/data/news-outlets.csv"
    private const val FILE = "news-outlets.csv"

    /** Kód pro média, u kterých země v datech chybí. */
    const val NO_COUNTRY = ""

    private val COUNTRY_CODE = Regex("[A-Z]{2}")

    private fun file(context: Context) = File(context.filesDir, FILE)

    fun hasCache(context: Context) = file(context).exists()

    fun isOld(context: Context) =
        System.currentTimeMillis() - file(context).lastModified() > TimeUnit.DAYS.toMillis(30)

    /** Stáhne katalog. Volat mimo hlavní vlákno. */
    fun download(context: Context) {
        downloadTo(URL, file(context), check = { if (parse(it.readText()).isEmpty()) throw IOException("Katalog je prázdný") })
    }

    /** Načte katalog z telefonu. Volat mimo hlavní vlákno. */
    fun load(context: Context): List<CatalogEntry> = parse(file(context).readText())

    /** Země podle české abecedy, na konci média bez uvedené země. */
    fun countries(entries: List<CatalogEntry>): List<CountryOption> {
        val byCode = entries.flatMap { e -> e.countryCodes.ifEmpty { listOf(NO_COUNTRY) }.map { it to e } }
            .groupBy({ it.first }, { it.second })
        val collator = Collator.getInstance(czech)
        return byCode.map { (code, list) -> CountryOption(code, countryName(code), list.distinctBy { siteKey(it.website) }.size) }
            .sortedWith(compareBy<CountryOption> { it.code == NO_COUNTRY }.thenBy(collator) { it.name })
    }

    /** Média jedné země od nejznámějšího, každý web jen jednou. */
    fun inCountry(entries: List<CatalogEntry>, code: String): List<CatalogEntry> =
        entries.filter { if (code == NO_COUNTRY) it.countryCodes.isEmpty() else code in it.countryCodes }
            .sortedByDescending { it.prominence }
            .distinctBy { siteKey(it.website) }

    fun countryName(code: String): String =
        if (code == NO_COUNTRY) "Bez uvedené země" else Locale.Builder().setRegion(code).build().getDisplayCountry(czech)

    /** Adresa bez http(s), www. a koncového lomítka, pro hledání duplicit. */
    private fun siteKey(url: String) =
        url.substringAfter("://").lowercase().removePrefix("www.").trimEnd('/')

    /** Anglické názvy jazyků z Wikidat → česky. */
    private val languageNames: Map<String, String> by lazy {
        val map = HashMap<String, String>()
        Locale.getISOLanguages().forEach { code ->
            val l = Locale.Builder().setLanguage(code).build()
            map.putIfAbsent(l.getDisplayLanguage(Locale.ENGLISH).lowercase(), l.getDisplayLanguage(czech))
        }
        map += mapOf(
            "bokmål" to "norština (bokmål)",
            "nynorsk" to "norština (nynorsk)",
            "multiple languages" to "více jazyků",
            "slovene" to "slovinština",
            "standard taiwanese mandarin" to "čínština",
            "dari" to "darí",
            "maldivian" to "maledivština",
            "kurdish language" to "kurdština",
            "crimean tatar" to "krymská tatarština",
        )
        map
    }

    /** Varianty (American English, Brazilian Portuguese…) se počítají k základnímu jazyku. */
    private fun languageName(english: String): String {
        val key = english.lowercase()
        return languageNames[key] ?: languageNames[key.substringAfterLast(' ')] ?: english
    }

    fun parse(text: String): List<CatalogEntry> {
        val rows = parseCsv(text)
        if (rows.isEmpty()) return emptyList()
        // Sloupce hledáme podle názvu v hlavičce, aby změna pořadí nevadila.
        val header = rows.first().map { it.trim().lowercase() }
        fun idx(vararg keys: String): Int {
            val exact = header.indexOfFirst { h -> keys.any { h == it } }
            if (exact >= 0) return exact
            return header.indexOfFirst { h -> keys.any { h.contains(it) } }
        }
        val iName = idx("name", "label")
        val iWeb = idx("website", "url")
        val iCc = idx("country_code")
        val iLang = idx("language")
        val iType = idx("type")
        val iClosed = idx("closed", "dissolved", "end")
        val iProm = idx("sitelinks", "wikimedia", "links")

        fun List<String>.at(i: Int) = if (i >= 0) getOrNull(i)?.trim().orEmpty() else ""

        return rows.drop(1).mapNotNull { r ->
            val name = r.at(iName)
            val web = r.at(iWeb).split(" | ").firstOrNull { it.startsWith("http") }
            if (name.isEmpty() || web == null) return@mapNotNull null
            if (r.at(iClosed).isNotEmpty()) return@mapNotNull null // médium už nevychází
            CatalogEntry(
                name = name,
                website = web,
                countryCodes = r.at(iCc).split(" | ").map { it.trim().uppercase() }
                    .filter { it.matches(COUNTRY_CODE) && it != "SU" }.distinct(),
                languages = r.at(iLang).split(" | ").map { it.trim() }.filter { it.isNotEmpty() }
                    .map(::languageName).distinct(),
                type = r.at(iType),
                prominence = r.at(iProm).toIntOrNull() ?: 0,
            )
        }
    }

    /** Jednoduchý CSV parser (RFC 4180: uvozovky, zdvojené uvozovky, nové řádky v poli). */
    fun parseCsv(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        sb.append('"'); i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    sb.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> { row.add(sb.toString()); sb.setLength(0) }
                    '\n' -> { row.add(sb.toString()); sb.setLength(0); rows.add(row); row = ArrayList() }
                    '\r' -> {}
                    else -> sb.append(c)
                }
            }
            i++
        }
        if (sb.isNotEmpty() || row.isNotEmpty()) {
            row.add(sb.toString()); rows.add(row)
        }
        return rows
    }
}

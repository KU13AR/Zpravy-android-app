package cz.mojezpravy

import android.text.Html
import org.json.JSONArray
import org.json.JSONObject
import java.text.Collator

/**
 * České weby z Mapy médií Nadačního fondu nezávislé žurnalistiky
 * (https://github.com/nfnz/mapamedii, licence ODC-BY: vždy uvést zdroj).
 *
 * Hodnocení A–C z mapy se záměrně nepoužívá: týká se dohledatelnosti redakce, vlastníka a označení reklamy,
 * v seznamu by ale vypadalo jako známka důvěryhodnosti.
 */
data class CzechSite(val name: String, val url: String, val category: String, val description: String)

object CzechMedia : Dataset<CzechSite>("https://raw.githubusercontent.com/nfnz/mapamedii/main/mapa_medii.json", "mapa-medii.json") {
    const val SOURCE_URL = "https://www.nfnz.cz/mapa-medii/"
    const val NEWS = "Zpravodajské a komentářové portály"

    /** Pořadí kategorií ve výběru a kategorie, do které se web v aplikaci přidá. */
    private val groups = linkedMapOf(
        NEWS to "Česko",
        "Regionální weby" to "Regiony",
        "Ekonomické a finanční weby" to "Ekonomika",
        "Sportovní weby" to "Sport",
        "IT a technologické weby" to "Tech a věda",
        "Kulturní weby" to "Kultura",
        "Bulvární a lifestylové weby" to "Magazíny",
        "Zájmové weby" to "Zájmy",
    )

    fun groupOf(category: String) = groups[category] ?: "Vlastní"

    /** Kategorie, které v datech jsou. Neznámé nakonec. */
    fun categories(sites: List<CzechSite>): List<String> {
        val present = sites.map { it.category }.distinct()
        return groups.keys.filter { it in present } + present.filter { it !in groups }
    }

    /** Doména na konci názvu, např. „Alarm (denikalarm.cz)“. Závorka někdy chybí. */
    private val DOMAIN_SUFFIX = Regex("\\s*\\([^()\\s]*[.-][^()\\s]*\\)?\\s*$")

    private fun JSONObject.text(key: String): String {
        val value = opt(key)
        val text = if (value is JSONArray) value.optString(0) else value?.toString().orEmpty()
        return if (text.any { it == '&' || it == '<' }) Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString().trim() else text.trim()
    }

    override fun parse(text: String): List<CzechSite> {
        val items = JSONObject(text).getJSONArray("mapa_medii")
        val collator = Collator.getInstance(czech)
        // Názvy sjednocené s výchozími weby (v datech je třeba „ct24“)
        val known = DefaultSites.all.associate { siteHost(it.url) to it.name }
        return (0 until items.length()).mapNotNull { i ->
            val d = items.optJSONObject(i)?.optJSONObject("web")?.optJSONObject("detail_o_webu") ?: return@mapNotNull null
            val url = httpsUrl(d.text("adresa_webu"))
            if (!url.startsWith("https://") || '.' !in hostOf(url)) return@mapNotNull null
            val name = d.text("nazev").replace(DOMAIN_SUFFIX, "").trimEnd('*', ' ')
            CzechSite(known[siteHost(url)] ?: name.ifBlank { hostOf(url) }, url, d.text("kategorie"), d.text("popis"))
        }.sortedWith(compareBy(collator) { it.name })
    }

    /**
     * Weby kategorie, bez kategorie všechny seřazené po kategoriích. Hledání prochází všechny kategorie.
     * Každý web jen jednou, u webu ve více kategoriích platí ta, která je v pořadí dřív.
     */
    fun find(sites: List<CzechSite>, category: String?, query: String): List<CzechSite> {
        val q = query.trim().searchable()
        val order = categories(sites)
        return sites.sortedBy { order.indexOf(it.category) }.filter {
            if (q.isEmpty()) category == null || it.category == category
            else "${it.name} ${hostOf(it.url)} ${it.description}".searchable().contains(q)
        }.let { found ->
            // Shoda v názvu nebo adrese před shodou v popisu
            if (q.isEmpty()) found else found.sortedByDescending { "${it.name} ${hostOf(it.url)}".searchable().contains(q) }
        }.distinctBy { hostOf(it.url) }
    }
}

package cz.mojezpravy

import android.annotation.SuppressLint
import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Článek vytažený ze stránky (HTML obsahu je z webu, zobrazuje se jen bez JavaScriptu). */
data class Article(
    val title: String,
    val byline: String,
    val date: String,
    val site: String,
    val lead: String,
    val picture: String,
    val content: String,
    val lang: String,
)

/**
 * Kopie stránky připravená pro PDF.
 * @param page celá stránka bez reklam, lišt a skriptů
 * @param article null, když v ní souvislý text není
 * @param isArticle stránka je nejspíš článek (ne úvodní stránka)
 */
class PageExport(val url: String, val page: String, val article: Article?, val isArticle: Boolean) {

    fun html(asArticle: Boolean, images: Boolean): String {
        val noImages = if (images) "" else NO_IMAGES
        if (asArticle && article != null) return articleHtml(article, noImages)
        val end = page.lastIndexOf("</body>").let { if (it < 0) page.length else it }
        return page.substring(0, end) + noImages + page.substring(end)
    }

    private fun articleHtml(a: Article, extra: String): String {
        fun e(s: String) = TextUtils.htmlEncode(s)
        val info = listOf(a.site, a.byline.takeIf { it != a.site }.orEmpty(), czechDate(a.date)).filter { it.isNotBlank() }
        return buildString {
            append("<!DOCTYPE html><html lang=\"${e(a.lang)}\"><head><meta charset=\"utf-8\">")
            append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
            append("<title>${e(a.title)}</title><style>$ARTICLE_CSS</style></head><body>")
            append("<h1>${e(a.title)}</h1><p class=\"mz-info\">${info.joinToString(" · ") { e(it) }}</p>")
            if (a.lead.isNotBlank()) append("<p class=\"mz-lead\">${e(a.lead)}</p>")
            if (a.picture.isNotBlank()) append("<figure><img src=\"${e(a.picture)}\"></figure>")
            append(a.content)
            append("<p class=\"mz-source\">Zdroj: <a href=\"${e(url)}\">${e(url)}</a></p>$extra</body></html>")
        }
    }

    companion object {
        /** Připraví export z otevřené stránky. Když to web nedovolí, vrátí null. */
        fun from(web: WebView, onResult: (PageExport?) -> Unit) {
            fun asset(name: String) = web.context.assets.open(name).bufferedReader().use { it.readText() }
            // Vše v jedné funkci, aby stránce nepřibyly žádné globální názvy
            val js = "(function(){var module;\n${asset("readability.js")}\n${asset("export.js")}\nreturn mzExport();})()"
            web.evaluateJavascript(js) { json ->
                onResult(runCatching { parse(JSONObject(json)) }.getOrNull())
            }
        }

        private fun parse(o: JSONObject): PageExport {
            val article = o.optJSONObject("article")?.let {
                Article(
                    it.optString("title"), it.optString("byline"), it.optString("date"), it.optString("site"),
                    it.optString("lead"), it.optString("picture"), it.optString("content"), it.optString("lang"),
                )
            }
            return PageExport(o.getString("url"), o.getString("page"), article, o.optBoolean("isArticle"))
        }
    }
}

private fun czechDate(iso: String): String {
    val format = DateTimeFormatter.ofPattern("d. MMMM yyyy", Locale("cs"))
    val date = runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate() }.getOrNull()
        ?: runCatching { LocalDate.parse(iso.take(10)) }.getOrNull()
    return date?.format(format).orEmpty()
}

private const val NO_IMAGES = "<style>img,picture,figure{display:none!important}</style>"

private const val ARTICLE_CSS = """
@page{margin:18mm 17mm}
html{background:#fff}
body{margin:0 auto;padding:20px 18px;max-width:720px;color:#1a1a1a;background:#fff;
  font:17px/1.55 Georgia,'Noto Serif',serif;overflow-wrap:break-word}
h1,h2,h3,h4{font-family:Roboto,sans-serif;line-height:1.25;break-after:avoid}
h1{font-size:1.65em;margin:0 0 .35em}
h2{font-size:1.25em;margin:1.4em 0 .4em}
h3,h4{font-size:1.08em;margin:1.2em 0 .3em}
p,ul,ol,blockquote,table{margin:0 0 .85em;orphans:3;widows:3}
a{color:inherit;text-decoration:none}
figure{margin:1.1em 0;text-align:center;break-inside:avoid}
img{display:block;margin:0 auto;max-width:100%;max-height:420px;height:auto;width:auto;break-inside:avoid}
figcaption{font:.8em/1.4 Roboto,sans-serif;color:#555;margin-top:.45em}
blockquote{margin-left:0;padding-left:1em;border-left:3px solid #ccc;color:#333}
table{border-collapse:collapse;width:100%;font-size:.88em}
td,th{border:1px solid #ccc;padding:.35em .5em;text-align:left;vertical-align:top}
.mz-info{font:.82em/1.4 Roboto,sans-serif;color:#555;padding-bottom:.8em;border-bottom:1px solid #ccc;margin-bottom:1.2em}
.mz-lead{font-weight:bold}
.mz-source{font:.75em/1.4 Roboto,sans-serif;color:#555;border-top:1px solid #ccc;padding-top:.8em;margin-top:2em;word-break:break-all}
@media print{body{padding:0;max-width:none;font-size:11.5pt}img{max-height:95mm}}
"""

/** Okno náhledu, ze kterého se i tiskne. Skripty v něm neběží a odkazy se neotevírají. */
@SuppressLint("SetJavaScriptEnabled")
fun createExportView(context: Context, source: Source, blockAds: Boolean, onReady: () -> Unit): WebView {
    // Světlý motiv i v tmavém režimu, tiskne se na bílý papír
    val wv = WebView(ContextThemeWrapper(context, R.style.AppLight))
    Profiles.attach(wv, Profiles.forSource(source)) // musí být první; obrázky můžou vyžadovat přihlášení
    wv.settings.apply {
        javaScriptEnabled = false
        loadWithOverviewMode = true
        useWideViewPort = true
        builtInZoomControls = true
        displayZoomControls = false
    }
    CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !source.blockAds)
    wv.webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
            if (blockAds && !request.isForMainFrame && AdBlocker.isAd(request.url)) AdBlocker.blockedResponse() else null

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

        override fun onPageFinished(view: WebView, url: String?) = onReady()
    }
    return wv
}

/** Otevře systémový tisk, kde zvolíte "Uložit jako PDF". context musí být Activity. */
fun exportPdf(context: Context, webView: WebView, title: String?) {
    val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    val name = (title ?: "Clanek").replace(Regex("[^\\p{L}\\p{N} ._-]"), "").take(60).trim().ifBlank { "Clanek" }
    val paper = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()
    pm.print(name, webView.createPrintDocumentAdapter(name), paper)
}

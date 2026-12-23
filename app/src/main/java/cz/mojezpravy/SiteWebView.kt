package cz.mojezpravy

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Android nešifrované http:// blokuje, proto se vždy zkouší https://. */
fun httpsUrl(url: String): String =
    if (url.startsWith("http://", ignoreCase = true)) {
        val rest = url.substring("http://".length)
        val end = rest.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) rest.length else it }
        "https://" + rest.substring(0, end).removeSuffix(":80") + rest.substring(end)
    } else {
        url
    }

/**
 * Stránka, kterou se nepodařilo načíst.
 * @param browserUrl původní adresa (třeba http://) pro otevření v prohlížeči
 * @param insecure web nemá platné zabezpečení (certifikát nebo jen http://)
 * @param committed WebView už má místo stránky svou chybovou stránku (zůstane v historii)
 */
data class PageFailure(val url: String, val browserUrl: String, val insecure: Boolean, val committed: Boolean)

/** WebView jednoho webu: převádí http na https a pamatuje si chybu načtení. */
@SuppressLint("ViewConstructor")
class SiteWebView(context: Context) : WebView(context) {
    private val failureState = mutableStateOf<PageFailure?>(null)

    var failure: PageFailure?
        get() = failureState.value
        private set(value) {
            failureState.value = value
            page.showFailure(value != null)
        }

    /** Poslední převod http → https: (nová adresa, původní adresa). */
    private var upgraded: Pair<String, String>? = null

    /** Stránka i s chybovou obrazovkou, tohle se vkládá do rozvržení. */
    val page: SitePage by lazy { SitePage(this) }

    fun open(url: String) {
        failure = null
        val https = httpsUrl(url)
        if (https != url) upgraded = https to url
        loadUrl(https)
    }

    /**
     * Přesměrování nebo odkaz na http://. Když web z https jen vrací zpátky na http, ukáže chybu
     * (jinak by se přesměrovávalo pořád dokola).
     */
    fun openUpgraded(url: String, isRedirect: Boolean) {
        val https = httpsUrl(url)
        if (isRedirect && upgraded?.first == https) {
            stopLoading()
            fail(https, insecure = true, committed = false)
        } else {
            open(url)
        }
    }

    fun fail(url: String, insecure: Boolean, committed: Boolean) {
        val original = upgraded?.takeIf { it.first == url }?.second ?: url
        failure = PageFailure(url, original, insecure, committed)
    }

    fun refresh() {
        val f = failure
        if (f != null) open(f.browserUrl) else reload()
    }

    /** O kolik bodů jde stránku ještě posunout do strany (1 = doprava, -1 = doleva), hlavně při zvětšení. */
    fun horizontalRoom(direction: Int): Int {
        val position = computeHorizontalScrollOffset()
        return if (direction < 0) position else computeHorizontalScrollRange() - computeHorizontalScrollExtent() - position
    }

    /** Zjistí, jestli tah v daném místě patří stránce (galerie, posuvná tabulka, mapa…). */
    fun usesHorizontalSwipe(x: Float, y: Float, onResult: (Boolean) -> Unit) {
        evaluateJavascript("(${SWIPE_CHECK_JS})(${x / width}, ${y / height})") { onResult(it != "false") }
    }

    /** Krok zpět v historii. Vrací false, když už není kam. */
    fun back(): Boolean {
        val f = failure
        if (f != null && !f.committed && copyBackForwardList().size > 0) {
            failure = null
            return true
        }
        if (!canGoBack()) return false
        failure = null
        goBack()
        return true
    }
}

/** Sleduje, jestli si stránka tah prstu zpracovává sama (preventDefault), typicky vlastní galerie. */
const val SWIPE_WATCH_JS = """
    (function(){
      if (window.__mzSwipe) return;
      var w = window.__mzSwipe = { taken: false };
      window.addEventListener('touchstart', function(){ w.taken = false; }, { capture: true, passive: true });
      window.addEventListener('touchmove', function(e){ if (e.defaultPrevented) w.taken = true; }, { passive: true });
    })();
"""

/** Vrací true, když je v místě dotyku (podíl šířky a výšky) prvek, který se posouvá do strany. */
private const val SWIPE_CHECK_JS = """
    function(fx, fy){
      try {
        if (window.__mzSwipe && window.__mzSwipe.taken) return true;
        var v = window.visualViewport;
        var x = fx * v.width + v.offsetLeft, y = fy * v.height + v.offsetTop;
        var el = document.elementFromPoint(x, y);
        while (el && el.shadowRoot) {
          var inner = el.shadowRoot.elementFromPoint(x, y);
          if (!inner || inner === el) break;
          el = inner;
        }
        var names = /(^|[\s_-])(swiper|slick|splide|glide|flickity|owl|embla|keen-slider|carousel|slider|slideshow|gallery|galerie|lightbox|fotorama|photoswipe|pswp)/i;
        for (; el && el !== document.body && el !== document.documentElement; el = el.parentNode || el.host) {
          if (el.nodeType !== 1) continue;
          var tag = el.tagName.toLowerCase();
          if (tag === 'iframe' || tag === 'canvas' || tag === 'video' || (tag === 'input' && el.type === 'range')) return true;
          var s = getComputedStyle(el);
          if (el.scrollWidth > el.clientWidth + 4 && /auto|scroll/.test(s.overflowX)) return true;
          if (/^(none|pan-y|pan-y pinch-zoom|pinch-zoom)$/.test(s.touchAction)) return true;
          if (names.test(el.getAttribute('class') || '') && el.clientHeight < innerHeight * 1.5) return true;
        }
        return false;
      } catch (e) { return true; }
    }
"""

/** WebView a nad ním obrazovka „Web se nepodařilo načíst“ (jinak skrytá). */
@SuppressLint("ViewConstructor")
class SitePage(val web: SiteWebView) : FrameLayout(web.context) {
    private val overlay = ComposeView(context).apply {
        visibility = View.GONE
        setContent {
            val failure = web.failure
            if (failure != null) {
                MaterialTheme(colorScheme = lightColorScheme(primary = Accent)) {
                    FailureScreen(failure, onRetry = { web.refresh() }, onBrowser = { openInBrowser(context, failure.browserUrl) })
                }
            }
        }
    }

    init {
        addView(web, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(overlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun showFailure(show: Boolean) {
        overlay.visibility = if (show) View.VISIBLE else View.GONE
    }

    fun detach() {
        (parent as? ViewGroup)?.removeView(this)
    }
}

fun openInBrowser(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "V telefonu není žádný prohlížeč", Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun FailureScreen(failure: PageFailure, onRetry: () -> Unit, onBrowser: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Web se nepodařilo načíst", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(hostOf(failure.url), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            if (failure.insecure) "Web nemá platné zabezpečení, proto ho aplikace neotevře."
            else "Zkontrolujte připojení k internetu. Je také možné, že web už nefunguje nebo nepodporuje zabezpečené připojení.",
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRetry) { Text("Zkusit znovu") }
        OutlinedButton(onClick = onBrowser) { Text("Otevřít v prohlížeči") }
    }
}

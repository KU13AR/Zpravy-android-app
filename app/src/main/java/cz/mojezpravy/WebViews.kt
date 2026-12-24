package cz.mojezpravy

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.view.View
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateMapOf
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

class NewsWebViewClient(private val blockAds: () -> Boolean) : WebViewClient() {
    /** Doména právě načítané stránky (nastavuje se i z vlákna WebView). */
    @Volatile
    private var mainHost: String? = null

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        if (request.isForMainFrame) {
            mainHost = request.url.host
            return null
        }
        return if (blockAds() && AdBlocker.isAd(request.url)) AdBlocker.blockedResponse() else null
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val scheme = request.url.scheme?.lowercase()
        if (scheme == "https") {
            if (request.isForMainFrame) mainHost = request.url.host
            return false
        }
        if (scheme == "http") {
            if (!request.isForMainFrame) return false
            (view as SiteWebView).openUpgraded(request.url.toString(), request.isRedirect)
            return true
        }
        // mailto:, tel:, intent: … otevřeme v jiné aplikaci
        try {
            view.context.startActivity(Intent(Intent.ACTION_VIEW, request.url))
        } catch (e: Exception) {
            // žádná aplikace pro tento odkaz
        }
        return true
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (!request.isForMainFrame) return
        (view as SiteWebView).fail(
            request.url.toString(),
            insecure = error.errorCode == ERROR_FAILED_SSL_HANDSHAKE,
            committed = true,
        )
    }

    /** Neplatný certifikát se nikdy neobchází, načítání se zruší. */
    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
        if (Uri.parse(error.url).host == mainHost) (view as SiteWebView).fail(error.url, insecure = true, committed = false)
    }

    override fun onPageCommitVisible(view: WebView, url: String?) {
        view.evaluateJavascript(SWIPE_WATCH_JS, null)
    }

    override fun onPageFinished(view: WebView, url: String?) {
        view.evaluateJavascript(SWIPE_WATCH_JS, null)
        if (blockAds()) view.evaluateJavascript(AdBlocker.HIDE_JS, null)
    }
}

/**
 * Zvuk a video smí hrát až po prvním klepnutí na stránku, pak ale i se zpožděním (čekání na reklamu, pomalá
 * síť). Zámek přímo ve WebView zpožděné spuštění odmítne a video se po klepnutí nerozběhne.
 */
private const val MEDIA_GUARD_JS = """
    (function(){
      var ua = navigator.userActivation;
      if (!ua) return;
      var proto = HTMLMediaElement.prototype, play = proto.play;
      proto.play = function(){
        if (ua.hasBeenActive) return play.apply(this, arguments);
        return Promise.reject(new DOMException('play() can only be initiated by a user gesture.', 'NotAllowedError'));
      };
      document.addEventListener('play', function(e){
        if (!ua.hasBeenActive && e.target instanceof HTMLMediaElement) e.target.pause();
      }, true);
    })();
"""

/** Umí tohle WebView ztmavit web, který vlastní tmavou verzi nemá? */
val canDarkenSites: Boolean get() = WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)

/** Projeví se jen v tmavém motivu a jen u webů bez vlastní tmavé verze. Platí hned, bez načtení. */
fun WebView.allowDarkening(allowed: Boolean) {
    if (canDarkenSites) WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, allowed)
}

@SuppressLint("SetJavaScriptEnabled")
fun createWebView(
    context: Context,
    profileName: String?,
    blockAds: () -> Boolean,
    textZoom: Int,
    acceptThirdPartyCookies: Boolean,
    onProgress: (Int) -> Unit,
): SiteWebView {
    val wv = SiteWebView(context)
    Profiles.attach(wv, profileName) // musí být první
    wv.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        loadWithOverviewMode = true
        useWideViewPort = true
        builtInZoomControls = true
        displayZoomControls = false
        mediaPlaybackRequiresUserGesture = true
        this.textZoom = textZoom
    }
    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
        WebViewCompat.addDocumentStartJavaScript(wv, MEDIA_GUARD_JS, setOf("*"))
        wv.settings.mediaPlaybackRequiresUserGesture = false
    }
    // Cookies třetích stran jen u webů bez blokování (typicky předplatné, přihlášení přes cizí doménu)
    CookieManager.getInstance().setAcceptThirdPartyCookies(wv, acceptThirdPartyCookies)
    wv.webViewClient = NewsWebViewClient(blockAds)
    wv.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            onProgress(newProgress)
        }

        private val fullscreen = (context as? ComponentActivity)?.let(::FullscreenVideo)

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            fullscreen?.show(view, callback) ?: callback.onCustomViewHidden()
        }

        /** Povolí jen přehrávání chráněného videa (DRM, vyžaduje ho např. ČT24). Kameru, mikrofon apod. nikdy. */
        override fun onPermissionRequest(request: PermissionRequest) {
            if (PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID in request.resources) {
                request.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
            } else {
                request.deny()
            }
        }

        override fun onHideCustomView() {
            fullscreen?.hide()
        }
    }
    return wv
}

/** Drží jedno WebView pro každý web, aby se při přepínání záložek neztratilo místo na stránce. */
class WebViewCache(private val settings: AppSettings) {
    private val views = HashMap<String, SiteWebView>()
    private val signatures = HashMap<String, String>()
    private val profileOf = HashMap<String, String>()
    private val darken = HashMap<String, Boolean>()
    private val fontPercent = HashMap<String, Int>()

    /** Průběh načítání stránky (0–100) podle id webu, pro ukazatel pod záložkami. */
    val progress = mutableStateMapOf<String, Int>()

    private fun signature(s: Source) = "${Profiles.forSource(s)}|${s.url}|${s.blockAds}"

    fun get(context: Context, s: Source): SiteWebView {
        val sig = signature(s)
        darken[s.id] = s.darken
        if (fontPercent.put(s.id, s.fontPercent) != s.fontPercent) views[s.id]?.settings?.textZoom = zoomFor(s.id)
        views[s.id]?.allowDarkening(settings.darkenSites && s.darken)
        views[s.id]?.let { if (signatures[s.id] == sig) return it else destroy(s.id) }
        val profile = Profiles.forSource(s)
        val blockThisSite = s.blockAds
        val wv = createWebView(
            context = context,
            profileName = profile,
            blockAds = { blockThisSite && settings.adBlock },
            textZoom = zoomFor(s.id),
            acceptThirdPartyCookies = !blockThisSite,
            onProgress = { progress[s.id] = it },
        )
        wv.allowDarkening(settings.darkenSites && s.darken)
        wv.open(s.url)
        views[s.id] = wv
        signatures[s.id] = sig
        profileOf[s.id] = profile
        return wv
    }

    fun peek(id: String): SiteWebView? = views[id]

    fun destroy(id: String) {
        views.remove(id)?.let {
            it.page.detach()
            it.page.removeAllViews()
            it.destroy()
        }
        signatures.remove(id)
        profileOf.remove(id)
        progress.remove(id)
    }

    /** Zruší WebView webů, které už nejsou v seznamu. */
    fun retain(ids: Set<String>) {
        (views.keys - ids).toList().forEach { destroy(it) }
    }

    /** Velikost písma z nastavení upravená pro daný web. */
    private fun zoomFor(id: String) = settings.textZoom * (fontPercent[id] ?: 100) / 100

    /** Použije novou velikost písma z nastavení na otevřené stránky. */
    fun applyTextZoom() {
        views.forEach { (id, wv) -> wv.settings.textZoom = zoomFor(id) }
    }

    /** Otevřené stránky si po změně motivu znovu zjistí, jestli mají být tmavé. */
    fun refreshAppearance() {
        views.forEach { (id, wv) ->
            wv.allowDarkening(settings.darkenSites && darken[id] != false)
            wv.dispatchConfigurationChanged(wv.resources.configuration)
        }
    }

    /** Smaže přihlášení a data jednoho webu. */
    fun forgetLogin(context: Context, s: Source) {
        destroy(s.id)
        if (Profiles.supported) Profiles.delete(context, Profiles.forSource(s)) else Profiles.clearAllDefault()
    }

    fun flushCookies() = Profiles.flush(profileOf.values.toSet())
}

fun shareUrl(context: Context, url: String, title: String?) {
    val text = if (title.isNullOrBlank()) url else "$title\n$url"
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title ?: "")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Sdílet článek"))
}

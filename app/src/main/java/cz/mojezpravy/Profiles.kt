package cz.mojezpravy

import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Profily WebView: každý web má vlastní cookies, úložiště a cache.
 *
 *  - "src_<id>"  web s pamatovaným přihlášením (trvalý profil)
 *  - "eph_<id>"  web bez pamatování (smaže se při dalším spuštění aplikace)
 *  - "anon_<čas>" anonymní okno (smaže se po zavření)
 *
 * Pokud WebView v telefonu profily nepodporuje (staré WebView), vše běží ve výchozím
 * profilu a anonymní režim se nenabízí.
 */
object Profiles {
    private const val TAG = "Profiles"

    val supported: Boolean by lazy { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }

    fun forSource(s: Source) = if (s.rememberLogin) "src_${s.id}" else "eph_${s.id}"

    fun newAnonymous() = "anon_" + System.currentTimeMillis()

    /** Přiřadí WebView profil. Musí se volat hned po vytvoření WebView, před loadUrl. */
    fun attach(webView: WebView, name: String?) {
        if (!supported || name == null) return
        ProfileStore.getInstance().getOrCreateProfile(name)
        WebViewCompat.setProfile(webView, name)
    }

    /** Smaže profil. Pokud je ještě používán, smaže se při příštím spuštění. */
    fun delete(context: Context, name: String) {
        if (!supported) return
        try {
            ProfileStore.getInstance().deleteProfile(name)
        } catch (e: Exception) {
            Log.w(TAG, "Profil $name teď nejde smazat, smažu ho při dalším spuštění", e)
            val prefs = context.getSharedPreferences("zpravy", Context.MODE_PRIVATE)
            val pending = prefs.getStringSet("pending_delete", emptySet())!!.toMutableSet()
            pending.add(name)
            prefs.edit().putStringSet("pending_delete", pending).apply()
        }
    }

    /** Při startu aplikace (před vytvořením WebView) smaže dočasné profily. */
    fun cleanupTemporary(context: Context) {
        if (!supported) return
        val prefs = context.getSharedPreferences("zpravy", Context.MODE_PRIVATE)
        val pending = prefs.getStringSet("pending_delete", emptySet())!!
        val store = ProfileStore.getInstance()
        val toDelete = store.allProfileNames.filter { it.startsWith("eph_") || it.startsWith("anon_") || it in pending }
        toDelete.forEach { name ->
            try {
                store.deleteProfile(name)
            } catch (e: Exception) {
                Log.w(TAG, "Nelze smazat $name", e)
            }
        }
        prefs.edit().remove("pending_delete").apply()
    }

    /** Zapíše cookies na disk (aby se přihlášení neztratilo při ukončení aplikace). */
    fun flush(names: Collection<String>) {
        if (!supported) {
            CookieManager.getInstance().flush()
            return
        }
        val store = ProfileStore.getInstance()
        names.forEach { n -> store.getProfile(n)?.cookieManager?.flush() }
    }

    /** Záloha bez profilů: smaže přihlášení všech webů najednou. */
    fun clearAllDefault() {
        CookieManager.getInstance().removeAllCookies(null)
        WebStorage.getInstance().deleteAllData()
    }
}

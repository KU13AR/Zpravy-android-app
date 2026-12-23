package cz.mojezpravy

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** Video z webu přes celou obrazovku. Bez něj weby tlačítko celé obrazovky nenabídnou nebo video nespustí. */
class FullscreenVideo(private val activity: ComponentActivity) {
    private var container: FrameLayout? = null
    private var callback: WebChromeClient.CustomViewCallback? = null
    private var previousOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    private val back = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = hide()
    }

    private val bars get() = WindowCompat.getInsetsController(activity.window, activity.window.decorView)

    fun show(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (container != null) {
            callback.onCustomViewHidden()
            return
        }
        this.callback = callback
        container = FrameLayout(activity).apply {
            setBackgroundColor(Color.BLACK)
            keepScreenOn = true
            isClickable = true // dotyky nesmí propadnout na stránku pod videem
            addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        (activity.window.decorView as ViewGroup).addView(
            container,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        // Video jde otočit na šířku i při zamknutém otáčení telefonu
        previousOrientation = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
        activity.onBackPressedDispatcher.addCallback(back)
    }

    fun hide() {
        val shown = container ?: return
        container = null
        back.remove()
        shown.removeAllViews()
        (shown.parent as? ViewGroup)?.removeView(shown)
        bars.show(WindowInsetsCompat.Type.systemBars())
        activity.requestedOrientation = previousOrientation
        callback?.onCustomViewHidden()
        callback = null
    }
}

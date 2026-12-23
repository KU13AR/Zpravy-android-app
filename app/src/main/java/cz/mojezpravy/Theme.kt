package cz.mojezpravy

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Světlý nebo tmavý vzhled celé aplikace podle přepínače v Nastavení, nezávisle na systému. */
object Appearance {
    var dark by mutableStateOf(false)
        private set

    /** Musí proběhnout dřív, než vznikne první WebView. Podle motivu aktivity poznají weby, že mají být tmavé. */
    fun apply(activity: ComponentActivity, dark: Boolean) {
        this.dark = dark
        val theme = if (dark) R.style.AppDark else R.style.AppLight
        activity.setTheme(theme)
        val clear = android.graphics.Color.TRANSPARENT
        activity.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(clear),
            navigationBarStyle = if (dark) SystemBarStyle.dark(0x801B1B1B.toInt()) else SystemBarStyle.light(0xE6FFFFFF.toInt(), 0x801B1B1B.toInt()),
        )
        if (Build.VERSION.SDK_INT >= 31) activity.splashScreen.setSplashScreenTheme(theme)
    }
}

private val Light = lightColorScheme(primary = Accent, inversePrimary = Color(0xFFFF8A80))

private val Dark = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    inversePrimary = Color(0xFFC62828),
    secondaryContainer = Color(0xFF5B302D),
    onSecondaryContainer = Color(0xFFFFDAD6),
    background = Color(0xFF15191C),
    onBackground = Color(0xFFE2E5E7),
    surface = Color(0xFF15191C),
    onSurface = Color(0xFFE2E5E7),
    surfaceVariant = Color(0xFF3A444B),
    onSurfaceVariant = Color(0xFFB4BEC5),
    surfaceTint = Color(0xFFB4BEC5),
    surfaceContainerLowest = Color(0xFF101315),
    surfaceContainerLow = Color(0xFF1B2024),
    surfaceContainer = Color(0xFF20262A),
    surfaceContainerHigh = Color(0xFF283035),
    surfaceContainerHighest = Color(0xFF323B41),
    outline = Color(0xFF85919A),
    outlineVariant = Color(0xFF3A444B),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val colors = if (Appearance.dark) Dark else Light
    MaterialTheme(colorScheme = colors) {
        // Text mimo Scaffold a Surface by byl jinak vždy černý
        CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
    }
}

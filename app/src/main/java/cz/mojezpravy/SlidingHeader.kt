package cz.mojezpravy

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import kotlin.math.roundToInt

/**
 * Horní lišta, která se při čtení zasune nahoru, pod ní řádky záložek a obsah.
 *
 * [tabs] vloží jeden nebo víc prvků pod sebe. S [hideFirstTabs] se s lištou zasune i první z nich
 * (hlavní záložky, když je pod nimi řádek otevřené složky), ostatní jsou vidět vždy.
 *
 * Během animace se obsah jen posouvá a výšku změní jednou (při schování na začátku, při vysunutí na konci),
 * aby webová stránka nemusela při každém snímku počítat své rozvržení znovu.
 */
@Composable
fun SlidingHeader(
    barVisible: Boolean,
    hideFirstTabs: Boolean,
    bar: @Composable () -> Unit,
    tabs: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // 0 = lišta celá vidět, 1 = celá zasunutá
    val hidden = remember { Animatable(if (barVisible) 0f else 1f) }
    var settledVisible by remember { mutableStateOf(barVisible) }
    LaunchedEffect(barVisible) {
        if (!barVisible) settledVisible = false
        hidden.animateTo(if (barVisible) 0f else 1f, tween(200))
        settledVisible = barVisible
    }
    Layout(
        contents = listOf({ Box { bar() } }, tabs, { Box { content() } }),
        modifier = modifier.clipToBounds(),
    ) { (barM, tabsM, contentM), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val barP = barM.first().measure(loose)
        val tabsP = tabsM.map { it.measure(loose) }
        val hideable = barP.height + if (hideFirstTabs) tabsP.first().height else 0
        val header = barP.height + tabsP.sumOf { it.height }
        val height = constraints.maxHeight - header + if (settledVisible) 0 else hideable
        val contentP = contentM.first().measure(constraints.copy(minHeight = height.coerceAtLeast(0), maxHeight = height.coerceAtLeast(0)))
        layout(constraints.maxWidth, constraints.maxHeight) {
            var y = -(hideable * hidden.value).roundToInt()
            contentP.place(0, y + header)
            barP.place(0, y)
            y += barP.height
            tabsP.forEach {
                it.place(0, y)
                y += it.height
            }
        }
    }
}

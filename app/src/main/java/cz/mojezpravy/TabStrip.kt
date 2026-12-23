package cz.mojezpravy

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

data class TabItem(val key: String, val name: String, val isFolder: Boolean = false)

private data class Slot(val x: Float, val width: Float) {
    val middle get() = x + width / 2
}

private class TabDrag(val key: String, val grabX: Float) {
    var offset by mutableFloatStateOf(0f)
    var moved by mutableStateOf(false)
    var travelled = 0f
}

/**
 * Vodorovný řádek záložek: červený text, vybraná bílá s červeným podtržením.
 * Podržení a puštění otevře nabídku, podržení a tažení záložku přesune.
 */
@Composable
fun TabStrip(
    items: List<TabItem>,
    selectedKey: String?,
    compact: Boolean = false,
    onClick: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    menu: @Composable (key: String, onClose: () -> Unit) -> Unit,
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val density = LocalDensity.current
    val slots = remember { mutableStateMapOf<String, Slot>() }
    var viewport by remember { mutableIntStateOf(0) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var drag by remember { mutableStateOf<TabDrag?>(null) }
    // Puštěná záložka dojede na své nové místo
    var settleKey by remember { mutableStateOf<String?>(null) }
    var settleOffset by remember { mutableFloatStateOf(0f) }

    val currentItems by rememberUpdatedState(items)
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnReorder by rememberUpdatedState(onReorder)

    /** Pozice, na kterou by tažená záložka teď dopadla. */
    fun dropIndex(d: TabDrag): Int {
        val middle = (slots[d.key] ?: return -1).middle + d.offset
        return currentItems.count { it.key != d.key && (slots[it.key]?.middle ?: Float.MAX_VALUE) < middle }
    }

    fun moveBy(d: TabDrag, delta: Float) {
        val slot = slots[d.key] ?: return
        val last = slots[currentItems.last().key] ?: return
        val first = slots[currentItems.first().key] ?: return
        d.offset = (d.offset + delta).coerceIn(first.x - slot.x, maxOf(first.x - slot.x, last.x + last.width - slot.width - slot.x))
    }

    fun drop(d: TabDrag) {
        val keys = currentItems.map { it.key }
        val slot = slots[d.key]
        val to = dropIndex(d)
        if (slot != null && to >= 0 && d.key in keys) {
            val newKeys = (keys - d.key).toMutableList().apply { add(to, d.key) }
            val newX = (slots[keys.first()]?.x ?: 0f) + newKeys.take(to).sumOf { (slots[it]?.width ?: 0f).toDouble() }.toFloat()
            settleKey = d.key
            settleOffset = slot.x + d.offset - newX
            if (newKeys != keys) currentOnReorder(newKeys)
            scope.launch {
                animate(settleOffset, 0f) { value, _ -> if (settleKey == d.key) settleOffset = value }
                if (settleKey == d.key) settleKey = null
            }
        }
        drag = null
    }

    // Vybraná záložka je vždycky celá vidět
    LaunchedEffect(selectedKey, viewport) {
        if (selectedKey == null || viewport == 0) return@LaunchedEffect
        val slot = snapshotFlow { slots[selectedKey] }.filterNotNull().first()
        val margin = with(density) { 32.dp.toPx() }
        val left = (slot.x - margin).toInt()
        val right = (slot.x + slot.width + margin).toInt() - viewport
        if (scroll.value > left) scroll.animateScrollTo(maxOf(left, 0))
        else if (scroll.value < right) scroll.animateScrollTo(right)
    }

    // U kraje displeje se lišta při přetahování sama posouvá
    LaunchedEffect(drag) {
        val d = drag ?: return@LaunchedEffect
        val edge = with(density) { 56.dp.toPx() }
        val step = with(density) { 9.dp.toPx() }
        while (true) {
            withFrameNanos { }
            val slot = slots[d.key] ?: continue
            if (!d.moved) continue
            val x = slot.x + d.offset + d.grabX - scroll.value
            val speed = when {
                x < edge -> -step * ((edge - x) / edge).coerceAtMost(1f)
                x > viewport - edge -> step * ((x - viewport + edge) / edge).coerceAtMost(1f)
                else -> 0f
            }
            if (speed != 0f) moveBy(d, scroll.dispatchRawDelta(speed))
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .background(TabBarColor)
            .onSizeChanged { viewport = it.width }
            .horizontalScroll(scroll)
            .padding(horizontal = 4.dp),
    ) {
        val d = drag?.takeIf { it.moved }
        val from = if (d != null) items.indexOfFirst { it.key == d.key } else -1
        val to by remember(d) { derivedStateOf { if (d != null) dropIndex(d) else -1 } }
        items.forEachIndexed { index, item ->
            key(item.key) {
                val lifted = drag?.key == item.key
                val shift = when {
                    d == null || from < 0 || to < 0 || lifted -> 0f
                    index in (from + 1)..to -> -(slots[d.key]?.width ?: 0f)
                    index in to until from -> slots[d.key]?.width ?: 0f
                    else -> 0f
                }
                val animatedShift by animateFloatAsState(shift, label = "posun")
                Box(
                    Modifier
                        .zIndex(if (lifted || settleKey == item.key) 1f else 0f)
                        .onPlaced { slots[item.key] = Slot(it.positionInParent().x, it.size.width.toFloat()) }
                        .semantics {
                            selected = item.key == selectedKey
                            onLongClick("Nabídka") { menuFor = item.key; true }
                        }
                        .clickable { currentOnClick(item.key) }
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { position ->
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    settleKey = null
                                    drag = TabDrag(item.key, position.x)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    drag?.let {
                                        it.travelled += amount.x
                                        if (it.moved) {
                                            moveBy(it, amount.x)
                                        } else if (abs(it.travelled) > touchSlop) {
                                            it.moved = true
                                            moveBy(it, it.travelled)
                                        }
                                    }
                                },
                                onDragEnd = {
                                    drag?.let {
                                        if (it.moved) {
                                            drop(it)
                                        } else {
                                            drag = null
                                            menuFor = item.key
                                        }
                                    }
                                },
                                onDragCancel = { drag = null },
                            )
                        }
                        .graphicsLayer {
                            translationX = when {
                                lifted -> drag?.offset ?: 0f
                                settleKey == item.key -> settleOffset
                                drag != null -> animatedShift
                                else -> 0f
                            }
                            val scale = if (lifted) 1.08f else 1f
                            scaleX = scale
                            scaleY = scale
                        }
                        .drawBehind { if (lifted) drawRect(BarColor) },
                ) {
                    TabLabel(item, selected = item.key == selectedKey, compact = compact)
                    if (menuFor == item.key) menu(item.key) { menuFor = null }
                }
            }
        }
    }
}

/** Zvětší nebo zmenší písmo, ikony i mezery uvnitř. Vyskakovací nabídky potřebují vlastní, měřítko nedědí. */
@Composable
fun MenuScale(percent: Int, content: @Composable () -> Unit) {
    val base = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(base.density * percent / 100f, base.fontScale), content = content)
}

@Composable
fun TabLabel(item: TabItem, selected: Boolean, compact: Boolean) {
    val color = if (selected) Color.White else Accent
    Column(
        Modifier
            .width(IntrinsicSize.Max)
            .padding(start = 14.dp, end = 14.dp, top = if (compact) 7.dp else 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.isFolder) {
                Icon(Icons.Filled.Folder, contentDescription = "Složka", tint = color, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                item.name,
                color = color,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 15.sp else 17.sp,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(if (compact) 5.dp else 8.dp))
        Box(Modifier.fillMaxWidth().height(3.dp).background(if (selected) Accent else Color.Transparent))
    }
}

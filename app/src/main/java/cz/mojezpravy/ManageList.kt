package cz.mojezpravy

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Šířka pruhu vpravo, kde se řádek chytá za úchyt. */
private val HANDLE = 64.dp

private class RowDrag(val key: String, val grab: Float, top: Float, val height: Int) {
    /** Horní hrana taženého řádku vůči seznamu. */
    var top by mutableFloatStateOf(top)
    var released by mutableStateOf(false)
}

/** Řádky na obrazovce. Tažená složka má svoje weby schované, jde se přesunout jen celá. */
private fun List<BarItem>.shownRows(dragged: String?): List<BarRow> = rows().filterNot {
    (it is SiteRow && it.folderId != null && folderKey(it.folderId) == dragged) || (it is EndRow && folderKey(it.folderId) == dragged)
}

/**
 * Weby a složky ve stejném pořadí jako v liště, řadí se tažením za úchyt vpravo.
 * Uloží se až po puštění. [header] vloží [headerCount] položek nad seznam.
 */
@Composable
fun ManageList(
    state: LazyListState,
    sources: List<Source>,
    bar: List<BarItem>,
    onBarChange: (List<BarItem>) -> Unit,
    onEnable: (Source, Boolean) -> Unit,
    onOpenDetail: (String) -> Unit,
    onRename: (FolderItem) -> Unit,
    onDelete: (FolderItem) -> Unit,
    headerCount: Int,
    modifier: Modifier = Modifier,
    header: LazyListScope.() -> Unit,
) {
    var drag by remember { mutableStateOf<RowDrag?>(null) }
    var draft by remember { mutableStateOf<List<BarItem>?>(null) }
    val currentBar by rememberUpdatedState(bar)
    val currentOnBarChange by rememberUpdatedState(onBarChange)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val byId = sources.associateBy { it.id }
    val shown = draft ?: bar
    val rows = shown.shownRows(drag?.key)

    LaunchedEffect(drag) {
        val d = drag ?: return@LaunchedEffect
        val margin = with(density) { 2.dp.toPx() }
        val edge = with(density) { 72.dp.toPx() }
        val step = with(density) { 0.7.dp.toPx() } // za milisekundu
        val heights = HashMap<Any, Int>()
        var home: Float
        var last = withFrameNanos { it }
        while (true) {
            val frame = withFrameNanos { it }
            val elapsed = ((frame - last) / 1_000_000f).coerceAtMost(50f)
            last = frame
            val now = draft ?: return@LaunchedEffect
            val info = state.layoutInfo
            info.visibleItemsInfo.forEach { heights[it.key] = it.size }
            fun height(key: String) = heights[key] ?: d.height
            val order = now.shownRows(d.key).map { it.key }
            // Místo taženého řádku se dopočítá i tehdy, když je zrovna mimo obrazovku
            val known = info.visibleItemsInfo.firstOrNull { it.key in order } ?: continue
            val from = order.indexOf(known.key)
            val at = order.indexOf(d.key)
            val between = order.subList(minOf(from, at), maxOf(from, at)).sumOf(::height)
            home = known.offset + if (at >= from) between.toFloat() else -between.toFloat()

            fun crossed(down: Boolean): List<String>? = now.neighborRows(d.key, down)?.map { it.key }?.takeIf { keys ->
                val half = keys.sumOf(::height) / 2f + margin
                if (down) d.top > home + half else d.top < home - half
            }
            val down = crossed(true)
            val passed = down ?: crossed(false)
            if (passed != null) {
                val moved = now.moved(d.key, down != null)
                val sign = if (down != null) 1 else -1
                // Seznam se drží prvního viditelného řádku. Když se přesouvá právě ten, musí se místo nastavit ručně
                val first = info.visibleItemsInfo.first()
                val shift = when (first.key) {
                    d.key -> sign * passed.sumOf(::height)
                    in passed -> -sign * d.height
                    else -> 0
                }
                val index = moved.shownRows(d.key).indexOfFirst { it.key == first.key }
                draft = moved
                if (index >= 0) state.requestScrollToItem(headerCount + index, -(first.offset + shift))
                continue
            }
            if (d.released) break
            val middle = d.top + d.height / 2f
            val bottom = info.viewportEndOffset.toFloat()
            val speed = when {
                middle < edge -> -step * ((edge - middle) / edge).coerceAtMost(1f)
                middle > bottom - edge -> step * ((middle - bottom + edge) / edge).coerceAtMost(1f)
                else -> 0f
            }
            if (speed != 0f) state.dispatchRawDelta(speed * elapsed)
        }
        draft?.let { if (it != currentBar) currentOnBarChange(it) }
        animate(d.top, home, animationSpec = tween(150)) { value, _ -> d.top = value }
        draft = null
        drag = null
    }

    Box(
        modifier.clipToBounds().pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (drag != null || down.position.x < size.width - HANDLE.toPx()) return@awaitEachGesture
                val y = down.position.y
                val row = state.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }
                val key = row?.key as? String ?: return@awaitEachGesture
                if (!isDraggable(key)) return@awaitEachGesture
                down.consume()
                scope.launch { state.stopScroll() }
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                val d = RowDrag(key, y - row.offset, row.offset.toFloat(), row.size)
                draft = currentBar
                drag = d
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    d.top = (change.position.y - d.grab).coerceIn(-d.height / 2f, size.height - d.height / 2f)
                }
                d.released = true
            }
        },
    ) {
        val target = drag?.let { d -> (rows.firstOrNull { it.key == d.key } as? SiteRow)?.folderId }

        @Composable
        fun RowContent(row: BarRow, lifted: Boolean) {
            val actions = Modifier.semantics {
                customActions = listOf(true to "Posunout dolů", false to "Posunout nahoru")
                    .filter { bar.neighborRows(row.key, it.first) != null }
                    .map { (down, label) -> CustomAccessibilityAction(label) { onBarChange(bar.moved(row.key, down)); true } }
            }
            val elevation = if (lifted) 8.dp else 0.dp
            when (row) {
                is SiteRow -> byId[row.siteId]?.let { s ->
                    SiteLine(s, row.folderId != null, elevation, actions, { onEnable(s, it) }, { onOpenDetail(s.id) })
                }
                is FolderRow -> FolderLine(row.folder, sources, elevation, row.folder.id == target, actions, { onRename(row.folder) }, { onDelete(row.folder) })
                is EndRow -> HorizontalDivider(Modifier.padding(start = 40.dp, end = 16.dp, top = 5.dp, bottom = 6.dp))
            }
        }

        LazyColumn(Modifier.fillMaxSize(), state = state) {
            header()
            rows.forEach { row ->
                item(key = row.key) {
                    val lifted = row.key == drag?.key
                    Box(if (lifted) Modifier.graphicsLayer { alpha = 0f } else Modifier.animateItem()) { RowContent(row, false) }
                }
            }
            item(key = "bottom") { Spacer(Modifier.height(112.dp)) }
        }
        // Tažený řádek je nakreslený nad seznamem, aby se držel prstu i při posouvání
        drag?.let { d ->
            rows.firstOrNull { it.key == d.key }?.let { row ->
                Box(Modifier.graphicsLayer { translationY = d.top }) { RowContent(row, true) }
            }
        }
    }
}

@Composable
private fun Handle() {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.DragHandle, contentDescription = "Přesunout tažením")
    }
}

@Composable
private fun SiteLine(
    s: Source,
    inFolder: Boolean,
    elevation: Dp,
    modifier: Modifier,
    onEnable: (Boolean) -> Unit,
    onOpen: () -> Unit,
) {
    ListItem(
        modifier = modifier.clickable(onClick = onOpen).padding(start = if (inFolder) 24.dp else 0.dp),
        shadowElevation = elevation,
        tonalElevation = elevation,
        leadingContent = { Checkbox(checked = s.enabled, onCheckedChange = onEnable) },
        headlineContent = { Text(s.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            val info = buildList {
                if (!s.enabled) add("skrytý")
                add(s.group)
                add(hostOf(s.url))
                if (!s.rememberLogin) add("bez pamatování")
                if (!s.blockAds) add("bez blokování")
            }
            Text(info.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = { Handle() },
    )
}

@Composable
private fun FolderLine(
    f: FolderItem,
    sources: List<Source>,
    elevation: Dp,
    highlighted: Boolean,
    modifier: Modifier,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    ListItem(
        modifier = modifier,
        shadowElevation = elevation,
        tonalElevation = elevation,
        colors = if (highlighted) ListItemDefaults.colors(containerColor = Accent.copy(alpha = 0.18f)) else ListItemDefaults.colors(),
        leadingContent = {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Folder, contentDescription = "Složka") }
        },
        headlineContent = { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            val visible = f.sites.count { id -> sources.any { it.id == id && it.enabled } }
            Text(
                when {
                    f.sites.isEmpty() -> "Prázdná, přetáhněte sem web"
                    visible == 0 -> "Všechny weby jsou skryté"
                    else -> "Weby v liště: $visible"
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Row {
                IconButton(onClick = onRename) { Icon(Icons.Filled.Edit, contentDescription = "Přejmenovat složku") }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Smazat složku") }
                Handle()
            }
        },
    )
}

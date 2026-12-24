@file:OptIn(ExperimentalMaterial3Api::class)

package cz.mojezpravy

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun ReaderScreen(
    /** Zapnuté weby v pořadí lišty. */
    sources: List<Source>,
    bar: List<BarItem>,
    onBarChange: (List<BarItem>) -> Unit,
    selectedId: String?,
    onSelect: (String) -> Unit,
    cache: WebViewCache,
    /** Velikost lišty, záložek a jejich nabídek v procentech. */
    menuScale: Int,
    /** Ztmavování webů je zapnuté, jde ho vypnout pro jeden web. */
    canDarken: Boolean,
    onUpdateSource: (Source) -> Unit,
    onForgetLogin: (Source) -> Unit,
    onRemoveSource: (Source) -> Unit,
    onHideSource: (Source) -> Unit,
    onEditSource: (String) -> Unit,
    onAnonymous: (String) -> Unit,
    onExport: (Source) -> Unit,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val current = sources.firstOrNull { it.id == selectedId } ?: sources.firstOrNull()
    var menuOpen by remember { mutableStateOf(false) }

    var barVisible by remember { mutableStateOf(true) }
    val openFolder = current?.let { bar.folderOf(it.id) }
    // Řádek otevřené složky jde klepnutím na ni schovat, při odchodu ze složky se to zapomene
    var folderRowHidden by remember(openFolder?.id) { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Spacer(Modifier.fillMaxWidth().background(BarColor).windowInsetsTopHeight(WindowInsets.systemBars))
        SlidingHeader(
            barVisible = barVisible || current == null,
            hideFirstTabs = openFolder != null && !folderRowHidden,
            modifier = Modifier
                .weight(1f)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
            bar = {
                MenuScale(menuScale) {
                    TopAppBar(
                        windowInsets = WindowInsets(0),
                        title = {
                            // Vedle čtyř zvětšených ikon by se nadpis nad 120 % nevešel na řádek
                            MenuScale(if (menuScale > 120) 120 * 100 / menuScale else 100) {
                                Text("Zprávy", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        },
                        actions = {
                            IconButton(onClick = {
                                current?.let { s ->
                                    val wv = cache.get(context, s)
                                    shareUrl(context, wv.url ?: s.url, wv.title)
                                }
                            }) { Icon(Icons.Filled.Share, contentDescription = "Sdílet") }
                            IconButton(onClick = { current?.let { cache.get(context, it).refresh() } }) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Obnovit")
                            }
                            IconButton(onClick = {
                                current?.let { s -> onAnonymous(cache.get(context, s).url ?: s.url) }
                            }) { Icon(Icons.Filled.VisibilityOff, contentDescription = "Otevřít anonymně") }
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "Menu")
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    MenuScale(menuScale) {
                                        DropdownMenuItem(
                                            text = { Text("Exportovat do PDF") },
                                            enabled = current != null && cache.get(context, current).failure == null,
                                            onClick = {
                                                menuOpen = false
                                                current?.let { onExport(it) }
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Otevřít v prohlížeči") },
                                            enabled = current != null,
                                            onClick = {
                                                menuOpen = false
                                                current?.let { s ->
                                                    val wv = cache.get(context, s)
                                                    openInBrowser(context, wv.failure?.browserUrl ?: wv.url ?: s.url)
                                                }
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Přidat a upravit weby") },
                                            onClick = { menuOpen = false; onNavigate(Routes.MANAGE) },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Nastavení") },
                                            onClick = { menuOpen = false; onNavigate(Routes.SETTINGS) },
                                        )
                                    }
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = BarColor,
                            titleContentColor = Color.White,
                            actionIconContentColor = Color.White,
                        ),
                    )
                }
            },
            tabs = {
                MenuScale(menuScale) {
                    if (current != null) {
                        SourceTabs(
                            bar = bar,
                            sources = sources,
                            current = current,
                            menuScale = menuScale,
                            canDarken = canDarken,
                            rowHidden = folderRowHidden,
                            onRowHidden = { folderRowHidden = it },
                            onBarChange = onBarChange,
                            onSiteClick = { s ->
                                // Klepnutí na aktivní záložku = návrat na úvodní stránku webu
                                if (s.id == current.id) cache.get(context, s).open(s.url) else onSelect(s.id)
                            },
                            onUpdateSource = onUpdateSource,
                            onForgetLogin = onForgetLogin,
                            onRemoveSource = onRemoveSource,
                            onHideSource = onHideSource,
                            onEditSource = onEditSource,
                        )
                    }
                    val p = current?.let { cache.progress[it.id] } ?: 100
                    if (p < 100) {
                        LinearProgressIndicator(
                            progress = { p / 100f },
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = Accent,
                            trackColor = TabBarColor,
                        )
                    } else {
                        Spacer(Modifier.fillMaxWidth().height(2.dp).background(TabBarColor))
                    }
                }
            },
        ) {
            if (current == null) {
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Nemáte zapnutý žádný zpravodajský web.")
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { onNavigate(Routes.MANAGE) }) { Text("Přidat a upravit weby") }
                }
            } else {
                val webView = cache.get(context, current)
                BackHandler {
                    // Jen na pozadí, ukončením by se ztratila rozečtená stránka
                    if (!webView.back()) (context as? Activity)?.moveTaskToBack(true)
                }
                val index = sources.indexOf(current)
                val select by rememberUpdatedState(onSelect)
                fun neighbor(s: Source?) = s?.let { Neighbor(it.id, it.name) { cache.peek(it.id)?.page } }
                AndroidView(
                    factory = { SwipeHost(it, onSwitch = { id -> select(id) }, onRead = { down -> barVisible = !down }) },
                    update = { it.bind(webView.page, neighbor(sources.getOrNull(index - 1)), neighbor(sources.getOrNull(index + 1))) },
                    onRelease = { it.release() },
                    modifier = Modifier.fillMaxSize().clipToBounds(),
                )
            }
        }
    }
}

/** Záložky webů a složek, pod nimi případně weby otevřené složky. */
@Composable
private fun SourceTabs(
    bar: List<BarItem>,
    sources: List<Source>,
    current: Source,
    menuScale: Int,
    canDarken: Boolean,
    rowHidden: Boolean,
    onRowHidden: (Boolean) -> Unit,
    onSiteClick: (Source) -> Unit,
    onBarChange: (List<BarItem>) -> Unit,
    onUpdateSource: (Source) -> Unit,
    onForgetLogin: (Source) -> Unit,
    onRemoveSource: (Source) -> Unit,
    onHideSource: (Source) -> Unit,
    onEditSource: (String) -> Unit,
) {
    val sites = sources.associateBy { it.id }
    val openFolder = bar.folderOf(current.id)
    var moving by remember { mutableStateOf<Source?>(null) }
    var removing by remember { mutableStateOf<Source?>(null) }
    var resizing by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<FolderItem?>(null) }
    var deleting by remember { mutableStateOf<FolderItem?>(null) }

    fun siteOf(key: String) = sites[key.removePrefix("s:")]
    val siteMenu: @Composable (String, () -> Unit) -> Unit = { key, onClose ->
        siteOf(key)?.let {
            SiteMenu(it, menuScale, canDarken, onClose, onMove = { moving = it }, onFont = { resizing = it.id }, onUpdateSource, onForgetLogin, onHideSource, onEdit = { onEditSource(it.id) }, onRemove = { removing = it })
        }
    }

    TabStrip(
        items = bar.mapNotNull { item ->
            when (item) {
                is SiteItem -> sites[item.siteId]?.let { TabItem(item.key, it.name) }
                is FolderItem -> if (item.sites.any { it in sites }) TabItem(item.key, item.name, isFolder = true) else null
            }
        },
        selectedKey = openFolder?.key ?: siteKey(current.id),
        onClick = { key ->
            val folder = bar.folders.firstOrNull { it.key == key }
            when {
                folder == null -> siteOf(key)?.let(onSiteClick)
                folder.id == openFolder?.id -> onRowHidden(!rowHidden)
                else -> (sites[folder.lastSite] ?: folder.sites.firstNotNullOfOrNull { sites[it] })?.let(onSiteClick)
            }
        },
        onReorder = { onBarChange(bar.reorder(it)) },
        menu = { key, onClose ->
            val folder = bar.folders.firstOrNull { it.key == key }
            if (folder == null) siteMenu(key, onClose)
            else FolderMenu(folder, menuScale, onClose, onRename = { renaming = folder }, onDelete = { deleting = folder })
        },
    )
    if (openFolder != null && !rowHidden) {
        key(openFolder.id) {
            TabStrip(
                items = openFolder.sites.mapNotNull { id -> sites[id]?.let { TabItem(siteKey(id), it.name) } },
                selectedKey = siteKey(current.id),
                compact = true,
                onClick = { key -> siteOf(key)?.let(onSiteClick) },
                onReorder = { onBarChange(bar.reorderInFolder(openFolder.id, it)) },
                menu = siteMenu,
            )
        }
    }

    resizing?.let { sites[it] }?.let { FontSizeDialog(it, onUpdateSource, onDismiss = { resizing = null }) }
    moving?.let { MoveToFolderDialog(it, bar, onBarChange, onDismiss = { moving = null }) }
    removing?.let { s ->
        RemoveSiteDialog(
            s,
            onDismiss = { removing = null },
            onHide = { removing = null; onHideSource(s) },
            onRemove = { removing = null; onRemoveSource(s) },
        )
    }
    renaming?.let { f ->
        FolderNameDialog("Přejmenovat složku", f.name, "Uložit", onDismiss = { renaming = null }) {
            onBarChange(bar.renameFolder(f.id, it))
            renaming = null
        }
    }
    deleting?.let { f ->
        DeleteFolderDialog(f, onDismiss = { deleting = null }) {
            onBarChange(bar.deleteFolder(f.id))
            deleting = null
        }
    }
}

@Composable
private fun SiteMenu(
    s: Source,
    menuScale: Int,
    canDarken: Boolean,
    onClose: () -> Unit,
    onMove: () -> Unit,
    onFont: () -> Unit,
    onUpdateSource: (Source) -> Unit,
    onForgetLogin: (Source) -> Unit,
    onHide: (Source) -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    DropdownMenu(expanded = true, onDismissRequest = onClose) {
        MenuScale(menuScale) {
            MenuTitle(s.name)
            DropdownMenuItem(
                text = { Text("Pamatovat přihlášení") },
                trailingIcon = { if (s.rememberLogin) Icon(Icons.Filled.Check, contentDescription = "zapnuto") },
                onClick = { onClose(); onUpdateSource(s.copy(rememberLogin = !s.rememberLogin)) },
            )
            DropdownMenuItem(
                text = { Text("Blokovat reklamy") },
                trailingIcon = { if (s.blockAds) Icon(Icons.Filled.Check, contentDescription = "zapnuto") },
                onClick = { onClose(); onUpdateSource(s.copy(blockAds = !s.blockAds)) },
            )
            if (canDarken) {
                DropdownMenuItem(
                    text = { Text("Ztmavit web") },
                    trailingIcon = { if (s.darken) Icon(Icons.Filled.Check, contentDescription = "zapnuto") },
                    onClick = { onClose(); onUpdateSource(s.copy(darken = !s.darken)) },
                )
            }
            DropdownMenuItem(
                text = { Text("Velikost písma…") },
                trailingIcon = { if (s.fontPercent != 100) Text("${s.fontPercent} %") },
                onClick = { onClose(); onFont() },
            )
            DropdownMenuItem(
                text = { Text("Zapomenout přihlášení") },
                onClick = { onClose(); onForgetLogin(s) },
            )
            DropdownMenuItem(
                text = { Text("Přesunout do složky") },
                onClick = { onClose(); onMove() },
            )
            DropdownMenuItem(
                text = { Text("Skrýt z lišty") },
                onClick = { onClose(); onHide(s) },
            )
            DropdownMenuItem(
                text = { Text("Upravit web…") },
                onClick = { onClose(); onEdit() },
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Odebrat web…", color = Accent) },
                onClick = { onClose(); onRemove() },
            )
        }
    }
}

@Composable
private fun FolderMenu(folder: FolderItem, menuScale: Int, onClose: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    DropdownMenu(expanded = true, onDismissRequest = onClose) {
        MenuScale(menuScale) {
            MenuTitle(folder.name)
            DropdownMenuItem(text = { Text("Přejmenovat") }, onClick = { onClose(); onRename() })
            DropdownMenuItem(text = { Text("Smazat složku") }, onClick = { onClose(); onDelete() })
        }
    }
}

@Composable
private fun MenuTitle(text: String) {
    Text(text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
}

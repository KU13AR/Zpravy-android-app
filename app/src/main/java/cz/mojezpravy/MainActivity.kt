@file:OptIn(ExperimentalMaterial3Api::class)

package cz.mojezpravy

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch

// Barvy podle vzoru (tmavá lišta, červené záložky)
val BarColor = Color(0xFF2B343B)
val TabBarColor = Color(0xFF232B31)
val Accent = Color(0xFFF44336)
val AnonColor = Color(0xFF4A2C6B)

class MainActivity : ComponentActivity() {
    private lateinit var cache: WebViewCache

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = AppSettings(this)
        Appearance.apply(this, settings.darkMode)
        Profiles.cleanupTemporary(this) // dřív, než vznikne první WebView
        val store = SourceStore(this)
        cache = WebViewCache(settings)
        Thread {
            AdBlocker.load(applicationContext)
            AdBlocker.autoUpdate(applicationContext, settings)
        }.start()
        setContent { NewsApp(store, BarStore(this), settings, cache) }
    }

    override fun onPause() {
        super.onPause()
        cache.flushCookies()
    }
}

/** Obrazovky aplikace. Detail webu nese id webu za dvojtečkou. */
object Routes {
    const val READER = "reader"
    const val MANAGE = "manage"
    const val CZECH = "czech"
    const val CATALOG = "catalog"
    const val SETTINGS = "settings"
    fun detail(id: String) = "detail:$id"

    fun parent(route: String) = when {
        route == CZECH || route == CATALOG -> MANAGE
        else -> READER
    }
}

@Composable
fun NewsApp(store: SourceStore, barStore: BarStore, settings: AppSettings, cache: WebViewCache) {
    val context = LocalContext.current
    AppTheme {
        var sources by remember { mutableStateOf(store.load()) }
        var route by rememberSaveable { mutableStateOf(Routes.READER) }
        var bar by remember { mutableStateOf(barStore.load(sources)) }
        // Počáteční hodnota platí jen pro nové spuštění, po návratu z pozadí zůstane otevřený web
        var selectedId by rememberSaveable {
            val first = if (settings.startWithFirst) bar.firstSite(sources.filter { it.enabled }.map { it.id }.toSet()) else null
            if (first != null) settings.lastTab = first
            mutableStateOf(first ?: settings.lastTab)
        }
        var anonUrl by rememberSaveable { mutableStateOf<String?>(null) }

        var exporting by remember { mutableStateOf<Source?>(null) }
        /** Web z katalogu otevřený v náhledu, ještě před přidáním. */
        var preview by remember { mutableStateOf<Source?>(null) }
        /** Odkud se otevřel detail webu, tam se z něj i vrací. */
        var detailFrom by rememberSaveable { mutableStateOf(Routes.MANAGE) }
        val manageList = rememberLazyListState()
        val scope = rememberCoroutineScope()
        val snackbar = remember { SnackbarHostState() }

        /** Hláška dole s tlačítkem. Nová nahradí předchozí. */
        fun notify(text: String, action: String, duration: SnackbarDuration = SnackbarDuration.Long, onAction: () -> Unit) {
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                if (snackbar.showSnackbar(text, action, duration = duration) == SnackbarResult.ActionPerformed) onAction()
            }
        }

        /** Uloží lištu srovnanou s weby a ve složce si zapamatuje právě otevřený web. */
        fun updateBar(changed: List<BarItem>) {
            val clean = changed.reconcile(sources)
            bar = selectedId?.let { clean.withLastSite(it) } ?: clean
            barStore.save(bar)
        }

        fun updateSources(list: List<Source>) {
            sources = list
            store.save(list)
            updateBar(bar)
            cache.retain(list.map { it.id }.toSet())
        }

        fun updateSource(s: Source) = updateSources(sources.map { if (it.id == s.id) s else it })

        fun select(id: String) {
            selectedId = id
            settings.lastTab = id
            updateBar(bar)
        }

        fun isAdded(s: Source) = sources.any { it.id == s.id || siteHost(it.url) == siteHost(s.url) }

        fun addSource(s: Source) {
            updateSources(sources + s)
            notify("Přidáno: ${s.name}", "Otevřít") {
                if (sources.any { it.id == s.id }) {
                    preview = null
                    route = Routes.READER
                    select(s.id)
                }
            }
        }

        fun hideSource(s: Source) {
            updateSource(s.copy(enabled = false))
            notify("Web skryt: ${s.name}", "Vrátit") {
                sources.firstOrNull { it.id == s.id }?.let { updateSource(it.copy(enabled = true)) }
            }
        }

        fun openDetail(id: String) {
            detailFrom = route
            route = Routes.detail(id)
        }

        fun removeSource(s: Source) {
            cache.forgetLogin(context, s)
            updateSources(sources.filterNot { it.id == s.id })
        }

        fun openAnonymous(url: String) {
            if (Profiles.supported) anonUrl = url
            else Toast.makeText(context, "Anonymní režim vyžaduje novější Android System WebView", Toast.LENGTH_LONG).show()
        }

        fun openPreview(s: Source) {
            if (Profiles.supported) preview = s
            else Toast.makeText(context, "Náhled vyžaduje novější Android System WebView", Toast.LENGTH_LONG).show()
        }

        fun newSource(name: String, url: String, group: String) = Source(
            id = "custom_" + System.currentTimeMillis(),
            name = name, url = url, group = group,
            enabled = true, custom = true,
            rememberLogin = settings.rememberNewSites,
        )

        LaunchedEffect(Unit) {
            if (!settings.tabHintSeen) {
                notify("Tip: podržením záložky otevřete její nabídku, podržením a tažením ji přesunete.", "Rozumím", SnackbarDuration.Indefinite) {
                    settings.tabHintSeen = true
                }
            }
        }

        if (route != Routes.READER) BackHandler { route = Routes.parent(route) }

        Box(Modifier.fillMaxSize()) {
        when {
            route == Routes.READER -> ReaderScreen(
                sources = bar.siteOrder(sources),
                bar = bar,
                onBarChange = ::updateBar,
                selectedId = selectedId,
                onSelect = ::select,
                cache = cache,
                menuScale = settings.menuScale,
                canDarken = Appearance.dark && settings.darkenSites,
                onUpdateSource = ::updateSource,
                onForgetLogin = { s ->
                    cache.forgetLogin(context, s)
                    Toast.makeText(context, "Přihlášení na ${s.name} smazáno", Toast.LENGTH_SHORT).show()
                },
                onRemoveSource = {
                    removeSource(it)
                    Toast.makeText(context, "${it.name} odebráno", Toast.LENGTH_SHORT).show()
                },
                onAnonymous = ::openAnonymous,
                onExport = { exporting = it },
                onHideSource = ::hideSource,
                onEditSource = ::openDetail,
                onNavigate = {
                    if (it == Routes.MANAGE) manageList.requestScrollToItem(0)
                    route = it
                },
            )

            route == Routes.MANAGE -> ManageScreen(
                sources = sources,
                bar = bar,
                onBarChange = ::updateBar,
                listState = manageList,
                onEnable = { s, on -> updateSource(s.copy(enabled = on)) },
                onOpenDetail = ::openDetail,
                onCzech = { route = Routes.CZECH },
                onCatalog = { route = Routes.CATALOG },
                onAddManual = { name, url, group -> addSource(newSource(name, url, group)) },
                onPreviewManual = { name, url, group -> openPreview(newSource(name, url, group)) },
                previewing = preview != null,
                onBack = { route = Routes.READER },
            )

            // Obrazovka z předchozí verze, která už neexistuje
            route == "recommended" -> LaunchedEffect(Unit) { route = Routes.MANAGE }

            route.startsWith("detail:") -> {
                val s = sources.firstOrNull { it.id == route.removePrefix("detail:") }
                if (s == null) {
                    LaunchedEffect(route) { route = detailFrom }
                } else {
                    DetailScreen(
                        source = s,
                        bar = bar,
                        onBarChange = ::updateBar,
                        canDarken = Appearance.dark && settings.darkenSites,
                        onUpdate = ::updateSource,
                        onSave = { updateSource(it); route = detailFrom },
                        onForgetLogin = {
                            cache.forgetLogin(context, s)
                            Toast.makeText(context, "Přihlášení na ${s.name} smazáno", Toast.LENGTH_SHORT).show()
                        },
                        onRemove = {
                            route = detailFrom
                            removeSource(s)
                        },
                        onBack = { route = detailFrom },
                    )
                }
            }

            route == Routes.CZECH -> CzechMediaScreen(
                existingHosts = sources.map { siteHost(it.url) }.toSet(),
                onAdd = { addSource(newSource(it.name, it.url, CzechMedia.groupOf(it.category))) },
                onPreview = { openPreview(newSource(it.name, it.url, CzechMedia.groupOf(it.category))) },
                onBack = { route = Routes.MANAGE },
            )

            route == Routes.CATALOG -> CatalogScreen(
                existingHosts = sources.map { siteHost(it.url) }.toSet(),
                onAdd = { e, group -> addSource(newSource(e.name, e.website, group)) },
                onPreview = { e, group -> openPreview(newSource(e.name, e.website, group)) },
                onBack = { route = Routes.MANAGE },
            )

            route == Routes.SETTINGS -> SettingsScreen(
                settings = settings,
                onTextZoom = { cache.applyTextZoom() },
                onDarkenSites = { cache.refreshAppearance() },
                onDark = {
                    Appearance.apply(context as MainActivity, it)
                    cache.refreshAppearance()
                },
                onBack = { route = Routes.READER },
            )
        }

        exporting?.let { s ->
            ExportOverlay(s, cache.get(context, s), settings.adBlock, onClose = { exporting = null })
        }

        // Anonymní okno je nad vším ostatním (a jeho tlačítko Zpět má přednost).
        anonUrl?.let { url ->
            AnonymousOverlay(url = url, settings = settings, onClose = { anonUrl = null })
        }
        preview?.let { s ->
            key(s.id) {
                AnonymousOverlay(url = s.url, settings = settings, onClose = { preview = null }, title = "Náhled", barColor = BarColor) {
                    // Ručně jde přidat i jinou část webu, který už v seznamu je
                    val added = if (route == Routes.MANAGE) sources.any { it.id == s.id || samePage(it.url, s.url) } else isAdded(s)
                    TextButton(enabled = !added, onClick = { addSource(s) }) {
                        Text(if (added) "Přidáno" else "Přidat", color = Color.White.copy(alpha = if (added) 0.6f else 1f))
                    }
                }
            }
        }

        // Ve správě webů je dole tlačítko, hláška je nad ním
        val raise = if (route == Routes.MANAGE && preview == null) 80.dp else 0.dp
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = raise))
        }
    }
}

/** Anonymní okno (i náhled webu před přidáním): dočasný profil bez přihlášení a historie, po zavření se smaže. */
@Composable
fun AnonymousOverlay(
    url: String,
    settings: AppSettings,
    onClose: () -> Unit,
    title: String = "Anonymní režim",
    barColor: Color = AnonColor,
    extraActions: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val profile = remember { Profiles.newAnonymous() }
    val webView = remember {
        createWebView(
            context = context,
            profileName = profile,
            blockAds = { settings.adBlock },
            textZoom = settings.textZoom,
            acceptThirdPartyCookies = false,
            onProgress = {},
        ).apply {
            allowDarkening(settings.darkenSites)
            open(url)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            webView.page.detach()
            webView.page.removeAllViews()
            webView.destroy()
            Profiles.delete(context, profile)
        }
    }
    BackHandler { if (!webView.back()) onClose() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Zavřít") }
                },
                actions = {
                    extraActions()
                    IconButton(onClick = { shareUrl(context, webView.url ?: url, webView.title) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Sdílet")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = barColor,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        },
    ) { padding ->
        AndroidView(
            factory = {
                webView.page.detach()
                webView.page
            },
            modifier = Modifier.padding(padding).fillMaxSize(),
        )
    }
}

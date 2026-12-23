@file:OptIn(ExperimentalMaterial3Api::class)

package cz.mojezpravy

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

// Barvy podle vzoru (tmavá lišta, červené záložky)
val BarColor = Color(0xFF2B343B)
val TabBarColor = Color(0xFF232B31)
val Accent = Color(0xFFF44336)
val AnonColor = Color(0xFF4A2C6B)

class MainActivity : ComponentActivity() {
    private lateinit var cache: WebViewCache

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        Profiles.cleanupTemporary(this) // dřív, než vznikne první WebView
        val store = SourceStore(this)
        val settings = AppSettings(this)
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
    const val RECOMMENDED = "recommended"
    const val CATALOG = "catalog"
    const val SETTINGS = "settings"
    fun detail(id: String) = "detail:$id"

    fun parent(route: String) = when {
        route.startsWith("detail:") || route == RECOMMENDED || route == CATALOG -> MANAGE
        else -> READER
    }
}

@Composable
fun NewsApp(store: SourceStore, barStore: BarStore, settings: AppSettings, cache: WebViewCache) {
    val context = LocalContext.current
    MaterialTheme(colorScheme = lightColorScheme(primary = Accent)) {
        var sources by remember { mutableStateOf(store.load()) }
        var route by rememberSaveable { mutableStateOf(Routes.READER) }
        var selectedId by rememberSaveable { mutableStateOf(settings.lastTab) }
        var bar by remember { mutableStateOf(barStore.load(sources)) }
        var anonUrl by rememberSaveable { mutableStateOf<String?>(null) }

        var exporting by remember { mutableStateOf<Source?>(null) }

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

        fun addSource(s: Source) {
            updateSources(sources + s)
            Toast.makeText(context, "Přidáno: ${s.name}", Toast.LENGTH_SHORT).show()
        }

        fun removeSource(s: Source) {
            cache.forgetLogin(context, s)
            updateSources(sources.filterNot { it.id == s.id })
        }

        fun openAnonymous(url: String) {
            if (Profiles.supported) anonUrl = url
            else Toast.makeText(context, "Anonymní režim vyžaduje novější Android System WebView", Toast.LENGTH_LONG).show()
        }

        fun newSource(name: String, url: String, group: String) = Source(
            id = "custom_" + System.currentTimeMillis(),
            name = name, url = url, group = group,
            enabled = true, custom = true,
            rememberLogin = settings.rememberNewSites,
        )

        if (route != Routes.READER) BackHandler { route = Routes.parent(route) }

        Box(Modifier.fillMaxSize()) {
        when {
            route == Routes.READER -> ReaderScreen(
                sources = bar.siteOrder(sources),
                bar = bar,
                onBarChange = ::updateBar,
                selectedId = selectedId,
                onSelect = { selectedId = it; settings.lastTab = it; updateBar(bar) },
                cache = cache,
                menuScale = settings.menuScale,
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
                onNavigate = { route = it },
            )

            route == Routes.MANAGE -> ManageScreen(
                sources = sources,
                bar = bar,
                onBarChange = ::updateBar,
                onChange = ::updateSources,
                onOpenDetail = { route = Routes.detail(it) },
                onRecommended = { route = Routes.RECOMMENDED },
                onCatalog = { route = Routes.CATALOG },
                onAddManual = { name, url, group -> addSource(newSource(name, url, group)) },
                onBack = { route = Routes.READER },
            )

            route.startsWith("detail:") -> {
                val s = sources.firstOrNull { it.id == route.removePrefix("detail:") }
                if (s == null) {
                    LaunchedEffect(route) { route = Routes.MANAGE }
                } else {
                    DetailScreen(
                        source = s,
                        bar = bar,
                        onBarChange = ::updateBar,
                        onSave = { updateSource(it); route = Routes.MANAGE },
                        onForgetLogin = {
                            cache.forgetLogin(context, s)
                            Toast.makeText(context, "Přihlášení na ${s.name} smazáno", Toast.LENGTH_SHORT).show()
                        },
                        onRemove = {
                            removeSource(s)
                            route = Routes.MANAGE
                        },
                        onBack = { route = Routes.MANAGE },
                    )
                }
            }

            route == Routes.RECOMMENDED -> RecommendedScreen(
                existingIds = sources.map { it.id }.toSet(),
                onAdd = { addSource(it.copy(enabled = true, rememberLogin = settings.rememberNewSites)) },
                onPreview = ::openAnonymous,
                onBack = { route = Routes.MANAGE },
            )

            route == Routes.CATALOG -> CatalogScreen(
                existingHosts = sources.map { hostOf(it.url) }.toSet(),
                onAdd = { e, group -> addSource(newSource(e.name, e.website, group)) },
                onPreview = ::openAnonymous,
                onBack = { route = Routes.MANAGE },
            )

            route == Routes.SETTINGS -> SettingsScreen(
                settings = settings,
                onTextZoom = { cache.applyTextZoom(it) },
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
        }
    }
}

/** Anonymní okno: dočasný profil bez přihlášení a historie, po zavření se smaže. */
@Composable
fun AnonymousOverlay(url: String, settings: AppSettings, onClose: () -> Unit) {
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
        ).apply { open(url) }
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
                title = { Text("Anonymní režim") },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Zavřít") }
                },
                actions = {
                    IconButton(onClick = { shareUrl(context, webView.url ?: url, webView.title) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Sdílet")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AnonColor,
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

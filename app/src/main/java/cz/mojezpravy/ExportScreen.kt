@file:OptIn(ExperimentalMaterial3Api::class)

package cz.mojezpravy

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/** Náhled exportu do PDF nad otevřenou stránkou, s volbou článek / celá stránka a obrázků. */
@Composable
fun ExportOverlay(source: Source, web: SiteWebView, adBlock: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    var export by remember { mutableStateOf<PageExport?>(null) }
    var failed by remember { mutableStateOf(false) }
    var asArticle by remember { mutableStateOf(true) }
    var images by remember { mutableStateOf(true) }
    var ready by remember { mutableStateOf(false) }
    val preview = remember { createExportView(context, source, adBlock && source.blockAds) { ready = true } }

    LaunchedEffect(Unit) {
        PageExport.from(web) {
            export = it
            failed = it == null
            asArticle = it?.isArticle == true
        }
        delay(10_000) // stránka neodpovídá
        if (export == null) failed = true
    }
    LaunchedEffect(export, asArticle, images) {
        val e = export ?: return@LaunchedEffect
        ready = false
        preview.loadDataWithBaseURL(e.url, e.html(asArticle, images), "text/html", "utf-8", null)
        delay(12_000) // jeden zaseknutý obrázek nesmí export zablokovat
        ready = true
    }
    DisposableEffect(Unit) { onDispose { preview.destroy() } }
    BackHandler(onBack = onClose)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Export do PDF") },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Zavřít") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BarColor,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
        bottomBar = {
            Surface(shadowElevation = 8.dp) {
                Button(
                    onClick = {
                        val e = export
                        if (e == null) exportPdf(context, web, web.title)
                        else exportPdf(context, preview, e.article?.title?.takeIf { asArticle } ?: web.title)
                    },
                    enabled = failed || (export != null && ready),
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 10.dp),
                ) {
                    Text(if (failed && export == null) "Vytisknout stránku bez úprav" else "Uložit jako PDF")
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            val e = export
            if (e != null) {
                Column(Modifier.padding(16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Choice("Článek", "Celá stránka", asArticle, firstEnabled = e.article != null) { asArticle = it }
                    Choice("S obrázky", "Bez obrázků", images) { images = it }
                    if (e.article == null) {
                        Text("Na téhle stránce není souvislý článek.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (e != null) AndroidView(factory = { preview }, modifier = Modifier.fillMaxSize().clipToBounds())
                when {
                    e == null && failed -> Text("Stránku se nepodařilo připravit.", Modifier.padding(24.dp))
                    e == null || !ready -> CircularProgressIndicator()
                }
            }
        }
    }
}

@Composable
private fun Choice(first: String, second: String, isFirst: Boolean, firstEnabled: Boolean = true, onChange: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        SegmentedButton(isFirst, { onChange(true) }, SegmentedButtonDefaults.itemShape(0, 2), enabled = firstEnabled) { Text(first) }
        SegmentedButton(!isFirst, { onChange(false) }, SegmentedButtonDefaults.itemShape(1, 2)) { Text(second) }
    }
}

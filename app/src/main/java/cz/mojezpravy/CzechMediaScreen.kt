@file:OptIn(ExperimentalMaterial3Api::class)

package cz.mojezpravy

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val ALL_CATEGORIES = ""

/** České weby z Mapy médií: výběr kategorie, hledání, náhled a přidání. */
@Composable
fun CzechMediaScreen(
    existingHosts: Set<String>,
    onAdd: (CzechSite) -> Unit,
    onPreview: (CzechSite) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val data = rememberDataset(CzechMedia)
    var category by remember { mutableStateOf(ALL_CATEGORIES) }
    var query by remember { mutableStateOf("") }

    val all = data.entries.orEmpty()
    val options = remember(all) {
        (listOf(ALL_CATEGORIES) + CzechMedia.categories(all)).map {
            val count = CzechMedia.find(all, it.ifEmpty { null }, "").size
            it to "${it.ifEmpty { "Všechny kategorie" }} ($count)"
        }
    }
    val results = remember(all, category, query) { CzechMedia.find(all, category.ifEmpty { null }, query) }
    // Nadpisy jen v seznamu všech kategorií, ve výsledcích hledání rozhoduje shoda
    val sections = remember(results, category, query) {
        if (category == ALL_CATEGORIES && query.isBlank()) results.groupBy { it.category } else mapOf("" to results)
    }
    // Po změně výběru zase od začátku
    val listState = remember(category, query) { LazyListState() }

    Scaffold(
        topBar = {
            SimpleTopBar("České weby", onBack) {
                IconButton(onClick = { data.reload(forceDownload = true) }, enabled = !data.loading) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Aktualizovat seznam")
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (data.entries == null) {
                DatasetPlaceholder(data, "Načítám české weby…")
                return@Column
            }
            FilterDropdown(
                label = if (query.isBlank()) options.firstOrNull { it.first == category }?.second ?: category else "Hledám ve všech kategoriích",
                options = options,
                onSelect = { category = it; query = "" },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Hledat název, adresu nebo téma") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            DatasetStatus(data)
            Text(
                "Zdroj: Mapa médií, Nadační fond nezávislé žurnalistiky (ODC-BY)",
                style = MaterialTheme.typography.bodySmall,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable { openInBrowser(context, CzechMedia.SOURCE_URL) }.padding(16.dp, 8.dp),
            )
            if (results.isEmpty()) {
                Text("Nic se nenašlo. Web můžete přidat i ručně podle adresy.", modifier = Modifier.padding(16.dp))
            }
            LazyColumn(Modifier.fillMaxSize(), state = listState) {
                sections.forEach { (title, sites) ->
                    if (title.isNotEmpty()) item(key = "g_$title") { GroupHeader(title) }
                    items(sites, key = { it.url }) { s ->
                        ListItem(
                            headlineContent = { Text(s.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Column {
                                    Text(hostOf(s.url), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(s.description, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                }
                            },
                            trailingContent = {
                                Row {
                                    TextButton(onClick = { onPreview(s) }) { Text("Náhled") }
                                    AddButton(siteHost(s.url) in existingHosts) { onAdd(s) }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

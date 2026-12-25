@file:OptIn(ExperimentalMaterial3Api::class)

package cz.mojezpravy

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.Collator

// Hodnoty výběru jazyka, které nejsou názvem jazyka
private const val ALL_LANGUAGES = ""
private const val NO_LANGUAGE = "?"

private fun languageLabel(value: String) = when (value) {
    ALL_LANGUAGES -> "Všechny jazyky"
    NO_LANGUAGE -> "Neuvedený jazyk"
    else -> value
}

@Composable
fun CatalogScreen(
    existingHosts: Set<String>,
    onAdd: (CatalogEntry, String) -> Unit,
    onPreview: (CatalogEntry, String) -> Unit,
    onBack: () -> Unit,
) {
    val data = rememberDataset(Catalog)
    var country by remember { mutableStateOf(Catalog.ALL_COUNTRIES) }
    var language by remember { mutableStateOf(ALL_LANGUAGES) }
    var query by remember { mutableStateOf("") }

    val all = data.entries.orEmpty()
    val countries = remember(all) { Catalog.countries(all) }
    val inCountry = remember(all, country) { Catalog.inCountry(all, country) }
    val languages = remember(inCountry) {
        val counts = inCountry.flatMap { it.languages }.groupingBy { it }.eachCount()
        val missing = inCountry.count { it.languages.isEmpty() }
        buildList {
            add(ALL_LANGUAGES to languageLabel(ALL_LANGUAGES))
            counts.keys.sortedWith(Collator.getInstance(czech)).forEach { add(it to "$it (${counts[it]})") }
            if (missing > 0) add(NO_LANGUAGE to "${languageLabel(NO_LANGUAGE)} ($missing)")
        }
    }
    val results = remember(inCountry, language, query) {
        inCountry.asSequence()
            .filter {
                when (language) {
                    ALL_LANGUAGES -> true
                    NO_LANGUAGE -> it.languages.isEmpty()
                    else -> language in it.languages
                }
            }
            .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) || it.website.contains(query, ignoreCase = true) }
            .toList()
    }
    val countryName = Catalog.countryName(country)

    Scaffold(
        topBar = {
            SimpleTopBar("Weby ze světa", onBack) {
                IconButton(onClick = { data.reload(forceDownload = true) }, enabled = !data.loading) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Aktualizovat katalog")
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when {
                data.entries == null -> DatasetPlaceholder(data, "Stahuji katalog z Wikidat…")

                else -> {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterDropdown(
                            label = "$countryName (${inCountry.size})",
                            options = listOf(Catalog.ALL_COUNTRIES to Catalog.countryName(Catalog.ALL_COUNTRIES)) + countries.map { it.code to "${it.name} (${it.count})" },
                            onSelect = { country = it; language = ALL_LANGUAGES },
                            modifier = Modifier.weight(1f),
                            searchLabel = "Hledat zemi",
                        )
                        FilterDropdown(
                            label = languageLabel(language),
                            options = languages,
                            onSelect = { language = it },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        placeholder = { Text("Hledat podle názvu nebo adresy") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                    DatasetStatus(data)
                    Text(
                        "Zdroj: Wikidata přes datahub.io (CC0). Seřazeno podle známosti média. Před přidáním si web zkontrolujte v náhledu.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp, 8.dp),
                    )
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(results) { e ->
                            val code = if (country == Catalog.ALL_COUNTRIES) e.countryCodes.firstOrNull() else country
                            val group = if (code.isNullOrEmpty()) "Vlastní" else Catalog.countryName(code)
                            ListItem(
                                headlineContent = { Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = {
                                    Text(
                                        listOf(hostOf(e.website), e.languages.joinToString(", "), e.type).filter { it.isNotBlank() }.joinToString(" · "),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                trailingContent = {
                                    Row {
                                        TextButton(onClick = { onPreview(e, group) }) { Text("Náhled") }
                                        AddButton(siteHost(e.website) in existingHosts) { onAdd(e, group) }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Nad seznamem: průběh aktualizace, nebo že se nepovedla a platí dříve stažený seznam. */
@Composable
fun DatasetStatus(data: DatasetState<*>) {
    if (data.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = Accent)
    if (data.error != null) {
        Text(
            "Aktualizace se nepovedla, zobrazuje se dříve stažený seznam.",
            style = MaterialTheme.typography.bodySmall,
            color = Accent,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
    }
}

/** Místo seznamu, dokud se nestáhne: průběh, nebo chyba s novým pokusem. */
@Composable
fun DatasetPlaceholder(data: DatasetState<*>, loadingText: String) {
    val error = data.error
    if (error == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Accent)
                Spacer(Modifier.height(12.dp))
                Text(loadingText)
            }
        }
    } else {
        Column(Modifier.padding(16.dp)) {
            Text(error)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { data.reload(forceDownload = true) }) { Text("Zkusit znovu") }
        }
    }
}

@Composable
fun FilterDropdown(
    label: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Popisek hledání. Když je zadaný, výběr se otevře jako okno s hledáním (pro dlouhé seznamy). */
    searchLabel: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        if (open && searchLabel != null) {
            SearchDialog(searchLabel, options, onSelect = { open = false; onSelect(it) }, onDismiss = { open = false })
        }
        DropdownMenu(expanded = open && searchLabel == null, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 420.dp)) {
            options.forEach { (value, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { open = false; onSelect(value) })
            }
        }
    }
}

@Composable
private fun SearchDialog(
    label: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val shown = remember(query, options) {
        val q = query.trim().searchable()
        if (q.isEmpty()) options else options.filter { it.second.searchable().contains(q) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    placeholder = { Text(label) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.fillMaxWidth().height(380.dp).padding(top = 8.dp)) {
                    items(shown, key = { it.first }) { (value, text) ->
                        Text(
                            text,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable { onSelect(value) }.padding(vertical = 12.dp, horizontal = 4.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zrušit") } },
    )
}

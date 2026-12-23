@file:OptIn(ExperimentalMaterial3Api::class)

package cz.mojezpravy

import android.util.Patterns
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun SimpleTopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zpět") }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = BarColor,
            titleContentColor = Color.White,
            navigationIconContentColor = Color.White,
            actionIconContentColor = Color.White,
        ),
    )
}

@Composable
fun GroupHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = Accent,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

// ---------------------------------------------------------------- Spravovat weby

@Composable
fun ManageScreen(
    sources: List<Source>,
    bar: List<BarItem>,
    onBarChange: (List<BarItem>) -> Unit,
    onChange: (List<Source>) -> Unit,
    onOpenDetail: (String) -> Unit,
    onRecommended: () -> Unit,
    onCatalog: () -> Unit,
    onAddManual: (name: String, url: String, group: String) -> Unit,
    onBack: () -> Unit,
) {
    var showChoice by remember { mutableStateOf(false) }
    var showManual by remember { mutableStateOf(false) }
    var creatingFolder by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<FolderItem?>(null) }
    var deleting by remember { mutableStateOf<FolderItem?>(null) }
    val ordered = sources.groupedOrder()
    val groups = ordered.map { it.group }.distinct()

    Scaffold(
        topBar = { SimpleTopBar("Spravovat weby", onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showChoice = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Přidat web") },
                containerColor = Accent,
                contentColor = Color.White,
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item(key = "hint") {
                Text(
                    "Zaškrtnuté weby se zobrazují v záložkách. Klepnutím otevřete detail webu. Pořadí záložek změníte v liště: podržte záložku a táhněte.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp),
                )
            }
            item(key = "folders") { GroupHeader("Složky v liště") }
            bar.folders.forEach { f ->
                item(key = f.key) {
                    ListItem(
                        leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
                        headlineContent = { Text(f.name) },
                        supportingContent = {
                            val names = f.sites.mapNotNull { id -> sources.firstOrNull { it.id == id }?.name }
                            Text(
                                if (names.isEmpty()) "Prázdná, v liště se neukazuje. Weby přidáte v jejich detailu." else names.joinToString(", "),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { renaming = f }) { Icon(Icons.Filled.Edit, contentDescription = "Přejmenovat složku") }
                                IconButton(onClick = { deleting = f }) { Icon(Icons.Filled.Delete, contentDescription = "Smazat složku") }
                            }
                        },
                    )
                }
            }
            item(key = "new_folder") {
                ListItem(
                    modifier = Modifier.clickable { creatingFolder = true },
                    leadingContent = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                    headlineContent = { Text("Nová složka") },
                )
            }
            groups.forEach { group ->
                item(key = "g_$group") { GroupHeader(group) }
                ordered.filter { it.group == group }.forEach { s ->
                    item(key = s.id) {
                        ListItem(
                            modifier = Modifier.clickable { onOpenDetail(s.id) },
                            headlineContent = { Text(s.name) },
                            supportingContent = {
                                val flags = buildList {
                                    if (!s.rememberLogin) add("bez pamatování")
                                    if (!s.blockAds) add("bez blokování")
                                }
                                Text(
                                    (listOf(hostOf(s.url)) + flags).joinToString(" · "),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingContent = {
                                Checkbox(
                                    checked = s.enabled,
                                    onCheckedChange = { v -> onChange(ordered.map { if (it.id == s.id) it.copy(enabled = v) else it }) },
                                )
                            },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = { onChange(ordered.moveWithinGroup(s.id, -1)) }) {
                                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Nahoru")
                                    }
                                    IconButton(onClick = { onChange(ordered.moveWithinGroup(s.id, 1)) }) {
                                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Dolů")
                                    }
                                }
                            },
                        )
                    }
                }
            }
            item(key = "bottom") { Spacer(Modifier.height(96.dp)) }
        }
    }

    if (creatingFolder) {
        FolderNameDialog("Nová složka", confirm = "Vytvořit", onDismiss = { creatingFolder = false }) {
            onBarChange(bar.createFolder(it))
            creatingFolder = false
        }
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

    if (showChoice) {
        AlertDialog(
            onDismissRequest = { showChoice = false },
            title = { Text("Přidat web") },
            text = {
                Column {
                    ListItem(
                        modifier = Modifier.clickable { showChoice = false; onRecommended() },
                        leadingContent = { Icon(Icons.Filled.Star, contentDescription = null) },
                        headlineContent = { Text("Doporučené") },
                        supportingContent = { Text("Ověřené české a světové weby") },
                    )
                    ListItem(
                        modifier = Modifier.clickable { showChoice = false; onCatalog() },
                        leadingContent = { Icon(Icons.Filled.Language, contentDescription = null) },
                        headlineContent = { Text("Katalog") },
                        supportingContent = { Text("Tisíce médií z Wikidat, filtr podle země a jazyka") },
                    )
                    ListItem(
                        modifier = Modifier.clickable { showChoice = false; showManual = true },
                        leadingContent = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        headlineContent = { Text("Zadat ručně") },
                        supportingContent = { Text("Název a adresa webu") },
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showChoice = false }) { Text("Zrušit") } },
        )
    }

    if (showManual) {
        ManualAddDialog(
            groups = groups,
            onDismiss = { showManual = false },
            onAdd = { n, u, g -> onAddManual(n, u, g); showManual = false },
        )
    }
}

/** Doplní https:// a ověří, že jde o webovou adresu. Vrací null, když adresa není platná. */
fun normalizeUrl(input: String): String? {
    val t = input.trim()
    if (t.isEmpty()) return null
    val u = if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
    return if (Patterns.WEB_URL.matcher(u).matches()) u else null
}

@Composable
fun ManualAddDialog(groups: List<String>, onDismiss: () -> Unit, onAdd: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("Vlastní") }
    val clean = normalizeUrl(url)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Zadat web ručně") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Název") }, singleLine = true)
                OutlinedTextField(
                    url, { url = it },
                    label = { Text("Adresa, např. denikn.cz") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(group, { group = it }, label = { Text("Kategorie") }, singleLine = true)
                if (groups.isNotEmpty()) {
                    Text("Kategorie: " + groups.joinToString(", "), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && clean != null,
                onClick = { onAdd(name.trim(), clean!!, group.trim().ifBlank { "Vlastní" }) },
            ) { Text("Přidat") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zrušit") } },
    )
}

// ---------------------------------------------------------------- Detail webu

@Composable
fun DetailScreen(
    source: Source,
    bar: List<BarItem>,
    onBarChange: (List<BarItem>) -> Unit,
    onSave: (Source) -> Unit,
    onForgetLogin: () -> Unit,
    onRemove: () -> Unit,
    onBack: () -> Unit,
) {
    var name by remember(source.id) { mutableStateOf(source.name) }
    var url by remember(source.id) { mutableStateOf(source.url) }
    var group by remember(source.id) { mutableStateOf(source.group) }
    var rememberLogin by remember(source.id) { mutableStateOf(source.rememberLogin) }
    var blockAds by remember(source.id) { mutableStateOf(source.blockAds) }
    var moving by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    val clean = normalizeUrl(url)
    val valid = name.isNotBlank() && clean != null

    Scaffold(
        topBar = {
            SimpleTopBar(source.name, onBack) {
                TextButton(
                    enabled = valid,
                    onClick = {
                        onSave(
                            source.copy(
                                name = name.trim(), url = clean!!, group = group.trim().ifBlank { "Vlastní" },
                                rememberLogin = rememberLogin, blockAds = blockAds,
                            ),
                        )
                    },
                ) { Text("Uložit", color = Color.White) }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(name, { name = it }, label = { Text("Název") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                url, { url = it },
                label = { Text("Úvodní stránka (i jazyková verze, např. dw.com/de)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(group, { group = it }, label = { Text("Kategorie") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Pamatovat přihlášení") },
                supportingContent = { Text("Přihlášení, jazyk a volby webu zůstanou uložené. Vypnuto = web se otevírá jako anonymní a data se smažou při dalším spuštění.") },
                trailingContent = { Switch(checked = rememberLogin, onCheckedChange = { rememberLogin = it }) },
            )
            ListItem(
                headlineContent = { Text("Blokovat reklamy") },
                supportingContent = { Text("Vypněte u webu s předplatným nebo když se něco nenačítá.") },
                trailingContent = { Switch(checked = blockAds, onCheckedChange = { blockAds = it }) },
            )
            ListItem(
                modifier = Modifier.clickable { moving = true },
                headlineContent = { Text("Složka: ${bar.folderOf(source.id)?.name ?: "žádná"}") },
                supportingContent = { Text("Klepnutím změníte. Platí hned, bez uložení.") },
                trailingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
            )
            HorizontalDivider()
            OutlinedButton(onClick = onForgetLogin, modifier = Modifier.fillMaxWidth()) {
                Text("Zapomenout přihlášení")
            }
            if (!Profiles.supported) {
                Text(
                    "Toto WebView nepodporuje oddělené profily, smazání přihlášení se proto týká všech webů.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            OutlinedButton(onClick = { confirmRemove = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Odebrat web", color = Accent)
            }
        }
    }

    if (moving) MoveToFolderDialog(source, bar, onBarChange, onDismiss = { moving = false })

    if (confirmRemove) {
        RemoveSiteDialog(source, onDismiss = { confirmRemove = false }, onRemove = { confirmRemove = false; onRemove() })
    }
}

/** Potvrzení odebrání webu. S [onHide] nabídne i pouhé skrytí z lišty, které přihlášení zachová. */
@Composable
fun RemoveSiteDialog(source: Source, onDismiss: () -> Unit, onHide: (() -> Unit)? = null, onRemove: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Odebrat ${source.name}?") },
        text = {
            Text(
                "Web zmizí z vašeho seznamu a smaže se i jeho přihlášení." +
                    if (onHide != null) " Pokud ho jen nechcete vidět v liště, stačí ho skrýt." else "",
            )
        },
        confirmButton = { TextButton(onClick = onRemove) { Text("Odebrat") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Zrušit") }
                if (onHide != null) TextButton(onClick = onHide) { Text("Jen skrýt") }
            }
        },
    )
}

// ---------------------------------------------------------------- Doporučené

@Composable
fun RecommendedScreen(
    existingIds: Set<String>,
    onAdd: (Source) -> Unit,
    onPreview: (String) -> Unit,
    onBack: () -> Unit,
) {
    val available = Recommended.all.filter { it.id !in existingIds }
    val groups = available.map { it.group }.distinct()
    Scaffold(topBar = { SimpleTopBar("Doporučené weby", onBack) }) { padding ->
        if (available.isEmpty()) {
            Text("Všechny doporučené weby už máte.", Modifier.padding(padding).padding(16.dp))
        } else {
            LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                groups.forEach { g ->
                    item(key = "g_$g") { GroupHeader(g) }
                    available.filter { it.group == g }.forEach { s ->
                        item(key = s.id) {
                            ListItem(
                                headlineContent = { Text(s.name) },
                                supportingContent = { Text(hostOf(s.url)) },
                                trailingContent = {
                                    Row {
                                        TextButton(onClick = { onPreview(s.url) }) { Text("Náhled") }
                                        TextButton(onClick = { onAdd(s) }) { Text("Přidat") }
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

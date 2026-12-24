@file:OptIn(ExperimentalMaterial3Api::class)

package cz.mojezpravy

import android.util.Patterns
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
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
    listState: LazyListState,
    onEnable: (Source, Boolean) -> Unit,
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
    val groups = sources.map { it.group }.distinct()

    Scaffold(
        topBar = { SimpleTopBar("Přidat a upravit weby", onBack) },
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
        ManageList(
            state = listState,
            sources = sources,
            bar = bar,
            onBarChange = onBarChange,
            onEnable = onEnable,
            onOpenDetail = onOpenDetail,
            onRename = { renaming = it },
            onDelete = { deleting = it },
            headerCount = 2,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            item(key = "hint") {
                Text(
                    "Zaškrtnuté weby jsou v záložkách, ve stejném pořadí jako tady. Tažením za ≡ je přesunete, i do složky. Klepnutím web upravíte.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp),
                )
            }
            item(key = "new_folder") {
                ListItem(
                    modifier = Modifier.clickable { creatingFolder = true },
                    leadingContent = {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) }
                    },
                    headlineContent = { Text("Nová složka") },
                )
            }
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
                        colors = dialogItemColors(),
                        modifier = Modifier.clickable { showChoice = false; onRecommended() },
                        leadingContent = { Icon(Icons.Filled.Star, contentDescription = null) },
                        headlineContent = { Text("Doporučené") },
                        supportingContent = { Text("Ověřené české a světové weby") },
                    )
                    ListItem(
                        colors = dialogItemColors(),
                        modifier = Modifier.clickable { showChoice = false; onCatalog() },
                        leadingContent = { Icon(Icons.Filled.Language, contentDescription = null) },
                        headlineContent = { Text("Katalog") },
                        supportingContent = { Text("Tisíce médií z Wikidat, filtr podle země a jazyka") },
                    )
                    ListItem(
                        colors = dialogItemColors(),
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
    /** Ztmavování webů je zapnuté, jde ho tu vypnout pro tenhle web. */
    canDarken: Boolean,
    /** Přepínače platí hned, bez uložení. */
    onUpdate: (Source) -> Unit,
    onSave: (Source) -> Unit,
    onForgetLogin: () -> Unit,
    onRemove: () -> Unit,
    onBack: () -> Unit,
) {
    var name by remember(source.id) { mutableStateOf(source.name) }
    var url by remember(source.id) { mutableStateOf(source.url) }
    var group by remember(source.id) { mutableStateOf(source.group) }
    var moving by remember { mutableStateOf(false) }
    var resizing by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    // Obsluha tlačítek se pamatuje mezi překresleními, proto čte všechno až při použití
    val current by rememberUpdatedState(source)
    val valid by remember(source.id) { derivedStateOf { name.isNotBlank() && normalizeUrl(url) != null } }
    val changed by remember(source.id) { derivedStateOf { name != current.name || url != current.url || group != current.group } }
    var confirmLeave by remember { mutableStateOf(false) }

    fun save() {
        val address = normalizeUrl(url) ?: return
        onSave(current.copy(name = name.trim(), url = address, group = group.trim().ifBlank { "Vlastní" }))
    }
    fun leave() {
        if (changed) confirmLeave = true else onBack()
    }
    BackHandler { leave() }

    Scaffold(
        topBar = {
            SimpleTopBar(source.name, ::leave) {
                val enabled = valid && changed
                TextButton(enabled = enabled, onClick = ::save) {
                    Text("Uložit", color = Color.White.copy(alpha = if (enabled) 1f else 0.4f))
                }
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
                trailingContent = { Switch(checked = source.rememberLogin, onCheckedChange = { onUpdate(source.copy(rememberLogin = it)) }) },
            )
            ListItem(
                headlineContent = { Text("Blokovat reklamy") },
                supportingContent = { Text("Vypněte u webu s předplatným nebo když se něco nenačítá.") },
                trailingContent = { Switch(checked = source.blockAds, onCheckedChange = { onUpdate(source.copy(blockAds = it)) }) },
            )
            if (canDarken) {
                ListItem(
                    headlineContent = { Text("Ztmavit web") },
                    supportingContent = { Text("Vypněte, když web v tmavém režimu vypadá špatně.") },
                    trailingContent = { Switch(checked = source.darken, onCheckedChange = { onUpdate(source.copy(darken = it)) }) },
                )
            }
            ListItem(
                modifier = Modifier.clickable { resizing = true },
                headlineContent = { Text("Velikost písma: ${source.fontPercent} %") },
                supportingContent = { Text("Jen pro tento web, 100 % je stejně jako v nastavení. Klepnutím změníte.") },
            )
            ListItem(
                modifier = Modifier.clickable { moving = true },
                headlineContent = { Text("Složka: ${bar.folderOf(source.id)?.name ?: "žádná"}") },
                supportingContent = { Text("Klepnutím změníte.") },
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

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Uložit změny?") },
            text = { Text(if (valid) "Změnili jste údaje webu." else "Změny nejdou uložit, název nebo adresa nejsou v pořádku.") },
            confirmButton = { TextButton(enabled = valid, onClick = { confirmLeave = false; save() }) { Text("Uložit") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmLeave = false }) { Text("Zrušit") }
                    TextButton(onClick = { confirmLeave = false; onBack() }) { Text("Zahodit") }
                }
            },
        )
    }

    if (resizing) FontSizeDialog(source, onUpdate, onDismiss = { resizing = false })

    if (moving) MoveToFolderDialog(source, bar, onBarChange, onDismiss = { moving = false })

    if (confirmRemove) {
        RemoveSiteDialog(source, onDismiss = { confirmRemove = false }, onRemove = { confirmRemove = false; onRemove() })
    }
}

/** Řádek v okně nemá vlastní pozadí. */
@Composable
fun dialogItemColors() = ListItemDefaults.colors(containerColor = Color.Transparent)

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
    isAdded: (Source) -> Boolean,
    onAdd: (Source) -> Unit,
    onPreview: (Source) -> Unit,
    onBack: () -> Unit,
) {
    val groups = Recommended.all.map { it.group }.distinct()
    Scaffold(topBar = { SimpleTopBar("Doporučené weby", onBack) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            groups.forEach { g ->
                item(key = "g_$g") { GroupHeader(g) }
                Recommended.all.filter { it.group == g }.forEach { s ->
                    item(key = s.id) {
                        ListItem(
                            headlineContent = { Text(s.name) },
                            supportingContent = { Text(hostOf(s.url)) },
                            trailingContent = {
                                Row {
                                    TextButton(onClick = { onPreview(s) }) { Text("Náhled") }
                                    AddButton(isAdded(s)) { onAdd(s) }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Stejné tlačítko v doporučených, katalogu i náhledu. */
@Composable
fun AddButton(added: Boolean, onAdd: () -> Unit) {
    TextButton(enabled = !added, onClick = onAdd) { Text(if (added) "Přidáno" else "Přidat") }
}

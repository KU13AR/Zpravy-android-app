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
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    onCzech: () -> Unit,
    onCatalog: () -> Unit,
    onAddManual: (name: String, url: String, group: String) -> Unit,
    onPreviewManual: (name: String, url: String, group: String) -> Unit,
    /** Nad obrazovkou je náhled webu, okno ručního zadání se zatím schová. */
    previewing: Boolean,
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
                        modifier = Modifier.clickable { showChoice = false; onCzech() },
                        leadingContent = { Icon(Icons.AutoMirrored.Filled.Article, contentDescription = null) },
                        headlineContent = { Text("České weby") },
                        supportingContent = { Text("Stovky webů podle kategorií, s popisem") },
                    )
                    ListItem(
                        colors = dialogItemColors(),
                        modifier = Modifier.clickable { showChoice = false; onCatalog() },
                        leadingContent = { Icon(Icons.Filled.Language, contentDescription = null) },
                        headlineContent = { Text("Weby ze světa") },
                        supportingContent = { Text("Tisíce médií z Wikidat, filtr podle země a jazyka") },
                    )
                    ListItem(
                        colors = dialogItemColors(),
                        modifier = Modifier.clickable { showChoice = false; showManual = true },
                        leadingContent = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        headlineContent = { Text("Zadat ručně") },
                        supportingContent = { Text("Stačí adresa webu") },
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showChoice = false }) { Text("Zrušit") } },
        )
    }

    if (showManual) {
        val form = remember { ManualForm() }
        // Přidáno přímo z náhledu
        val count = remember { sources.size }
        LaunchedEffect(sources.size) { if (sources.size > count) showManual = false }
        if (!previewing) {
            ManualAddDialog(
                form = form,
                sources = sources,
                groups = groups,
                onDismiss = { showManual = false },
                onAdd = { n, u, g -> onAddManual(n, u, g); showManual = false },
                onPreview = onPreviewManual,
            )
        }
    }
}

/** Doplní https:// a ověří, že jde o webovou adresu. Vrací null, když adresa není platná. */
fun normalizeUrl(input: String): String? {
    val t = input.trim()
    if (t.isEmpty()) return null
    val u = if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
    return if (Patterns.WEB_URL.matcher(u).matches()) u else null
}

/** Rozepsané údaje ručního zadání, přežijí otevření náhledu. */
class ManualForm {
    var url by mutableStateOf("")
    var name by mutableStateOf("")
    var group by mutableStateOf("Vlastní")
}

@Composable
fun ManualAddDialog(
    form: ManualForm,
    sources: List<Source>,
    groups: List<String>,
    onDismiss: () -> Unit,
    onAdd: (name: String, url: String, group: String) -> Unit,
    onPreview: (name: String, url: String, group: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var searching by remember { mutableStateOf(false) }
    val address = normalizeUrl(form.url)
    val existing = address?.let { url -> sources.firstOrNull { samePage(it.url, url) } }

    /** Prázdný název se zjistí na webu. */
    fun finish(action: (String, String, String) -> Unit) {
        val url = address ?: return
        scope.launch {
            searching = true
            val name = form.name.trim().ifEmpty { withContext(Dispatchers.IO) { findSiteName(url) } }
            searching = false
            action(name, url, form.group.trim().ifBlank { "Vlastní" })
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Zadat web ručně") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    form.url, { form.url = it },
                    label = { Text("Adresa, např. denikn.cz") },
                    singleLine = true,
                    enabled = !searching,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (existing != null) {
                    Text("Tento web už v seznamu máte: ${existing.name}", style = MaterialTheme.typography.bodySmall, color = Accent)
                }
                OutlinedTextField(
                    form.name, { form.name = it },
                    label = { Text("Název (nepovinný)") },
                    singleLine = true,
                    enabled = !searching,
                )
                OutlinedTextField(form.group, { form.group = it }, label = { Text("Kategorie") }, singleLine = true, enabled = !searching)
                if (groups.isNotEmpty()) {
                    Text("Kategorie: " + groups.joinToString(", "), style = MaterialTheme.typography.bodySmall)
                }
                if (searching) {
                    Text("Zjišťuji název webu…", style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = Accent)
                }
            }
        },
        confirmButton = {
            val enabled = address != null && !searching
            Row {
                TextButton(enabled = enabled, onClick = { finish(onPreview) }) { Text("Náhled") }
                TextButton(enabled = enabled && existing == null, onClick = { finish(onAdd) }) { Text("Přidat") }
            }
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

/** Stejné tlačítko v katalozích i náhledu. */
@Composable
fun AddButton(added: Boolean, onAdd: () -> Unit) {
    TextButton(enabled = !added, onClick = onAdd) { Text(if (added) "Přidáno" else "Přidat") }
}

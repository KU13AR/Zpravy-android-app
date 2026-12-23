package cz.mojezpravy

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
fun FolderNameDialog(title: String, initial: String = "", confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, label = { Text("Název složky") }, singleLine = true) },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name.trim()) }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zrušit") } },
    )
}

@Composable
fun DeleteFolderDialog(folder: FolderItem, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Smazat složku ${folder.name}?") },
        text = { Text("Weby ze složky se nesmažou, vrátí se do lišty.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Smazat složku") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zrušit") } },
    )
}

/** Výběr složky pro web, včetně založení nové. */
@Composable
fun MoveToFolderDialog(site: Source, bar: List<BarItem>, onBarChange: (List<BarItem>) -> Unit, onDismiss: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    val current = bar.folderOf(site.id)

    if (creating) {
        FolderNameDialog("Nová složka", confirm = "Vytvořit", onDismiss = onDismiss) {
            onBarChange(bar.createFolder(it, site.id))
            onDismiss()
        }
        return
    }

    @Composable
    fun Choice(icon: ImageVector, text: String, checked: Boolean = false, onClick: () -> Unit) {
        ListItem(
            colors = dialogItemColors(),
            modifier = Modifier.clickable(onClick = onClick),
            leadingContent = { Icon(icon, contentDescription = null) },
            headlineContent = { Text(text) },
            trailingContent = { if (checked) Icon(Icons.Filled.Check, contentDescription = "vybráno") },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${site.name}: složka") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                bar.folders.forEach { f ->
                    Choice(Icons.Filled.Folder, f.name, checked = f.id == current?.id) {
                        onBarChange(bar.moveToFolder(site.id, f.id))
                        onDismiss()
                    }
                }
                if (current != null) {
                    Choice(Icons.Filled.FolderOff, "Vyndat ze složky") {
                        onBarChange(bar.moveToFolder(site.id, null))
                        onDismiss()
                    }
                }
                Choice(Icons.Filled.CreateNewFolder, "Nová složka…") { creating = true }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zrušit") } },
    )
}

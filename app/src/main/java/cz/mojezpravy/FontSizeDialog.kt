package cz.mojezpravy

import android.view.Gravity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider

/**
 * Velikost písma jednoho webu. Mění se hned a okno je dole bez ztmavení, aby byla vidět stránka za ním.
 */
@Composable
fun FontSizeDialog(source: Source, onUpdate: (Source) -> Unit, onDismiss: () -> Unit) {
    fun change(by: Int) = onUpdate(source.copy(fontPercent = (source.fontPercent + by).coerceIn(FONT_RANGE)))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                window?.setGravity(Gravity.BOTTOM)
                window?.setDimAmount(0f)
            }
            Text("Písmo na webu ${source.name}")
        },
        text = {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(
                        enabled = source.fontPercent > FONT_RANGE.first,
                        onClick = { change(-FONT_STEP) },
                        modifier = Modifier.semantics { contentDescription = "Zmenšit písmo" },
                    ) { Text("A−") }
                    Text(
                        "${source.fontPercent} %",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        enabled = source.fontPercent < FONT_RANGE.last,
                        onClick = { change(FONT_STEP) },
                        modifier = Modifier.semantics { contentDescription = "Zvětšit písmo" },
                    ) { Text("A+") }
                }
                Spacer(Modifier.height(12.dp))
                Text("100 % je stejně jako v nastavení aplikace.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Hotovo") } },
        dismissButton = {
            TextButton(enabled = source.fontPercent != 100, onClick = { onUpdate(source.copy(fontPercent = 100)) }) { Text("Výchozí") }
        },
    )
}

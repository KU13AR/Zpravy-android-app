@file:OptIn(ExperimentalMaterial3Api::class)

package cz.mojezpravy

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(settings: AppSettings, onTextZoom: () -> Unit, onDark: (Boolean) -> Unit, onDarkenSites: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    var adBlock by remember { mutableStateOf(settings.adBlock) }
    var startWithFirst by remember { mutableStateOf(settings.startWithFirst) }
    var rememberNew by remember { mutableStateOf(settings.rememberNewSites) }
    var zoom by remember { mutableStateOf(settings.textZoom.toFloat()) }
    var menuScale by remember { mutableStateOf(settings.menuScale.toFloat()) }
    var darkenSites by remember { mutableStateOf(settings.darkenSites) }
    var adAuto by remember { mutableStateOf(settings.adAutoUpdate) }
    var updatingAds by remember { mutableStateOf(false) }
    var updatingCatalog by remember { mutableStateOf(false) }

    Scaffold(topBar = { SimpleTopBar("Nastavení", onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            GroupHeader("Po spuštění otevřít")
            Column(Modifier.selectableGroup()) {
                listOf(false to "Poslední otevřený web", true to "První záložku zleva").forEach { (first, label) ->
                    ListItem(
                        modifier = Modifier.selectable(selected = startWithFirst == first, role = Role.RadioButton) {
                            startWithFirst = first
                            settings.startWithFirst = first
                        },
                        headlineContent = { Text(label) },
                        leadingContent = { RadioButton(selected = startWithFirst == first, onClick = null) },
                    )
                }
            }

            GroupHeader("Blokování reklam")
            ListItem(
                headlineContent = { Text("Blokovat reklamy") },
                supportingContent = { Text("Platí pro všechny weby, které nemají blokování vypnuté v detailu.") },
                trailingContent = {
                    Switch(checked = adBlock, onCheckedChange = { adBlock = it; settings.adBlock = it })
                },
            )
            ListItem(
                modifier = Modifier.clickable(enabled = !updatingAds) {
                    updatingAds = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { AdBlocker.downloadUpdate(context) }
                            Toast.makeText(context, "Seznam aktualizován", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, "Aktualizace selhala: ${e.message}", Toast.LENGTH_LONG).show()
                        } finally {
                            updatingAds = false
                        }
                    }
                },
                headlineContent = { Text(if (updatingAds) "Aktualizuji…" else "Aktualizovat seznam reklam") },
                supportingContent = {
                    val updated = AdBlocker.updatedAt
                    val date = if (updated == 0L) "zatím nikdy" else DateFormat.getDateInstance(DateFormat.LONG, czech).format(Date(updated))
                    Text("Poslední aktualizace: $date. Blokovaných domén: ${AdBlocker.count}. Zdroj: StevenBlack/hosts na GitHubu.")
                },
            )
            ListItem(
                headlineContent = { Text("Aktualizovat automaticky") },
                supportingContent = { Text("Jednou týdně, jen přes Wi-Fi.") },
                trailingContent = {
                    Switch(checked = adAuto, onCheckedChange = {
                        adAuto = it
                        settings.adAutoUpdate = it
                        AdBlocker.autoUpdate(context.applicationContext, settings)
                    })
                },
            )

            GroupHeader("Přihlášení")
            ListItem(
                headlineContent = { Text("Nové weby: pamatovat přihlášení") },
                supportingContent = { Text("Vypnuto = nově přidané weby se otevírají anonymně. U každého webu jde změnit v detailu.") },
                trailingContent = {
                    Switch(checked = rememberNew, onCheckedChange = { rememberNew = it; settings.rememberNewSites = it })
                },
            )
            ListItem(
                headlineContent = { Text("Oddělené profily webů") },
                supportingContent = {
                    Text(
                        if (Profiles.supported) "Podporováno: každý web má vlastní přihlášení, anonymní režim je k dispozici."
                        else "Nepodporováno: aktualizujte Android System WebView v Obchodě Play.",
                    )
                },
            )

            GroupHeader("Vzhled")
            ListItem(
                headlineContent = { Text("Tmavý režim") },
                supportingContent = { Text("Ztmaví aplikaci a weby, které mají vlastní tmavou verzi.") },
                trailingContent = {
                    Switch(checked = Appearance.dark, onCheckedChange = { settings.darkMode = it; onDark(it) })
                },
            )
            if (Appearance.dark) {
                ListItem(
                    headlineContent = { Text("Ztmavit i ostatní weby") },
                    supportingContent = {
                        Text(
                            if (canDarkenSites) "Barvy se upraví automaticky. Když některý web vypadá špatně, vypněte to v jeho nabídce na záložce."
                            else "Nepodporováno: aktualizujte Android System WebView v Obchodě Play.",
                        )
                    },
                    trailingContent = {
                        Switch(checked = darkenSites && canDarkenSites, enabled = canDarkenSites, onCheckedChange = {
                            darkenSites = it
                            settings.darkenSites = it
                            onDarkenSites()
                        })
                    },
                )
            }
            ListItem(
                headlineContent = { Text("Velikost písma na webech: ${zoom.roundToInt()} %") },
                supportingContent = {
                    Slider(
                        value = zoom,
                        onValueChange = { zoom = it },
                        onValueChangeFinished = {
                            val z = zoom.roundToInt()
                            settings.textZoom = z
                            onTextZoom()
                        },
                        valueRange = 80f..150f,
                        steps = 6,
                    )
                },
            )
            ListItem(
                headlineContent = { Text("Velikost hlavního menu: ${menuScale.roundToInt()} %") },
                supportingContent = {
                    Column {
                        Text("Horní lišta, záložky, složky a jejich nabídky.")
                        Slider(
                            value = menuScale,
                            onValueChange = { menuScale = it },
                            onValueChangeFinished = { settings.menuScale = menuScale.roundToInt() },
                            valueRange = 80f..150f,
                            steps = 6,
                        )
                        MenuScale(menuScale.roundToInt()) {
                            Row(Modifier.fillMaxWidth().clipToBounds().background(TabBarColor).padding(horizontal = 4.dp)) {
                                TabLabel(TabItem("1", "Zprávy"), selected = true, compact = false)
                                TabLabel(TabItem("2", "Složka", isFolder = true), selected = false, compact = false)
                                TabLabel(TabItem("3", "Sport"), selected = false, compact = false)
                            }
                        }
                    }
                },
            )

            GroupHeader("Katalog")
            ListItem(
                modifier = Modifier.clickable(enabled = !updatingCatalog) {
                    updatingCatalog = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { CzechMedia.download(context); Catalog.download(context) }
                            Toast.makeText(context, "Katalogy aktualizovány", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, "Aktualizace selhala: ${e.message}", Toast.LENGTH_LONG).show()
                        } finally {
                            updatingCatalog = false
                        }
                    }
                },
                headlineContent = { Text(if (updatingCatalog) "Aktualizuji…" else "Aktualizovat katalogy webů") },
                supportingContent = { Text("České weby z Mapy médií NFNŽ, weby ze světa z Wikidat (datahub.io). Samy se obnovují jednou měsíčně.") },
            )

            GroupHeader("O aplikaci")
            ListItem(
                headlineContent = { Text("Zprávy $version") },
                supportingContent = {
                    Text("Vytvořil Kuba · vibe coded with Claude\nOsobní čtečka zpravodajských webů s blokováním reklam.")
                },
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

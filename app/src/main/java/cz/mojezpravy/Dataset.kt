package cz.mojezpravy

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Seznam webů stažený do telefonu. Stáhne se při prvním otevření, pak funguje i bez připojení. */
abstract class Dataset<T>(private val url: String, private val fileName: String) {
    abstract fun parse(text: String): List<T>

    /** Naposledy načtený seznam, zpracování velkého souboru chvíli trvá. */
    @Volatile
    var loaded: List<T>? = null
        private set

    private fun file(context: Context) = File(context.filesDir, fileName)

    fun hasCache(context: Context) = file(context).exists()

    fun isOld(context: Context) =
        System.currentTimeMillis() - file(context).lastModified() > TimeUnit.DAYS.toMillis(30)

    /** Stáhne seznam. Volat mimo hlavní vlákno. */
    fun download(context: Context) {
        var fresh = emptyList<T>()
        downloadTo(url, file(context), check = {
            fresh = parse(it.readText())
            if (fresh.isEmpty()) throw IOException("Katalog je prázdný")
        })
        loaded = fresh
    }

    /** Načte seznam z telefonu. Volat mimo hlavní vlákno. */
    fun load(context: Context): List<T> = loaded ?: parse(file(context).readText()).also { loaded = it }
}

/** Stav načítání seznamu pro obrazovku. */
class DatasetState<T>(private val dataset: Dataset<T>, private val context: Context, private val scope: CoroutineScope) {
    var entries by mutableStateOf(dataset.loaded)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun reload(forceDownload: Boolean) {
        scope.launch {
            loading = true
            error = null
            try {
                entries = withContext(Dispatchers.IO) {
                    if (forceDownload || !dataset.hasCache(context)) dataset.download(context)
                    dataset.load(context)
                }
                // Starší seznam se zatím ukáže a na pozadí se stáhne nový
                if (!forceDownload && dataset.isOld(context)) {
                    val fresh = withContext(Dispatchers.IO) {
                        runCatching { dataset.download(context); dataset.load(context) }.getOrNull()
                    }
                    if (fresh != null) entries = fresh
                }
            } catch (e: Exception) {
                error = "Seznam se nepodařilo stáhnout. Zkontrolujte připojení k internetu a zkuste to znovu."
            } finally {
                loading = false
            }
        }
    }
}

@Composable
fun <T> rememberDataset(dataset: Dataset<T>): DatasetState<T> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { DatasetState(dataset, context, scope) }
    LaunchedEffect(Unit) { state.reload(forceDownload = false) }
    return state
}

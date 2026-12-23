package cz.mojezpravy

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lišta záložek: vlastní pořadí webů a volitelných složek, nezávislé na kategoriích.
 * Vypnuté weby v liště nejsou, jen ve složce si drží své místo.
 */
sealed interface BarItem {
    val key: String
}

data class SiteItem(val siteId: String) : BarItem {
    override val key get() = siteKey(siteId)
}

data class FolderItem(
    val id: String,
    val name: String,
    val sites: List<String>,
    /** Web naposledy otevřený v této složce. */
    val lastSite: String? = null,
) : BarItem {
    override val key get() = "f:$id"
}

fun siteKey(siteId: String) = "s:$siteId"

val List<BarItem>.folders: List<FolderItem> get() = filterIsInstance<FolderItem>()

fun List<BarItem>.folderOf(siteId: String): FolderItem? = folders.firstOrNull { siteId in it.sites }

/** Srovná lištu se seznamem webů: odebere zrušené a vypnuté, nově zapnuté přidá na konec. */
fun List<BarItem>.reconcile(sources: List<Source>): List<BarItem> {
    val known = sources.map { it.id }.toSet()
    val enabled = sources.filter { it.enabled }.map { it.id }.toSet()
    val placed = HashSet<String>()
    val kept = mapNotNull { item ->
        when (item) {
            is SiteItem -> item.takeIf { it.siteId in enabled && placed.add(it.siteId) }
            is FolderItem -> item.copy(sites = item.sites.filter { it in known && placed.add(it) })
        }
    }
    return kept + sources.groupedOrder().filter { it.enabled && it.id !in placed }.map { SiteItem(it.id) }
}

/** Zapnuté weby v pořadí lišty včetně webů uvnitř složek. */
fun List<BarItem>.siteOrder(sources: List<Source>): List<Source> {
    val byId = sources.filter { it.enabled }.associateBy { it.id }
    return flatMap { if (it is FolderItem) it.sites else listOf((it as SiteItem).siteId) }.mapNotNull { byId[it] }
}

private fun List<BarItem>.updateFolder(id: String, change: (FolderItem) -> FolderItem) =
    map { if (it is FolderItem && it.id == id) change(it) else it }

fun List<BarItem>.renameFolder(id: String, name: String) = updateFolder(id) { it.copy(name = name) }

/** Smaže složku, její weby zůstanou v liště na jejím místě. */
fun List<BarItem>.deleteFolder(id: String) =
    flatMap { if (it is FolderItem && it.id == id) it.sites.map(::SiteItem) else listOf(it) }

fun List<BarItem>.withLastSite(siteId: String): List<BarItem> =
    folderOf(siteId)?.let { f -> updateFolder(f.id) { it.copy(lastSite = siteId) } } ?: this

/** Přesune web na konec složky. folderId = null ho vyndá a zařadí hned za jeho dosavadní složku. */
fun List<BarItem>.moveToFolder(siteId: String, folderId: String?): List<BarItem> {
    val from = folderOf(siteId)
    if (from?.id == folderId) return this
    return flatMap { item ->
        when (item) {
            is SiteItem -> if (item.siteId == siteId) emptyList() else listOf(item)
            is FolderItem -> when (item.id) {
                folderId -> listOf(item.copy(sites = item.sites + siteId))
                from?.id -> listOfNotNull(
                    item.copy(sites = item.sites - siteId),
                    if (folderId == null) SiteItem(siteId) else null,
                )
                else -> listOf(item)
            }
        }
    }
}

/** Nová složka na konci lišty, nebo na místě webu, pro který vzniká. */
fun List<BarItem>.createFolder(name: String, siteId: String? = null): List<BarItem> {
    val folder = FolderItem("folder_" + System.currentTimeMillis(), name, emptyList())
    if (siteId == null) return this + folder
    val at = indexOfFirst { it is SiteItem && it.siteId == siteId }
    val after = indexOfFirst { it is FolderItem && siteId in it.sites }
    val position = if (at >= 0) at else if (after >= 0) after + 1 else size
    return toMutableList().apply { add(position, folder) }.moveToFolder(siteId, folder.id)
}

/** Přerovná viditelné položky podle klíčů, neviditelné (prázdné složky) zůstanou na místě. */
fun List<BarItem>.reorder(keys: List<String>): List<BarItem> = reorderBy(keys) { it.key }

fun List<BarItem>.reorderInFolder(id: String, keys: List<String>) =
    updateFolder(id) { it.copy(sites = it.sites.reorderBy(keys, ::siteKey)) }

private fun <T> List<T>.reorderBy(keys: List<String>, keyOf: (T) -> String): List<T> {
    val byKey = associateBy(keyOf)
    val next = keys.mapNotNull { byKey[it] }.iterator()
    val moved = keys.toSet()
    return map { if (keyOf(it) in moved) next.next() else it }
}

/** Uložená lišta. Bez uložených dat vznikne z dosavadního pořadí záložek. */
class BarStore(context: Context) {
    private val prefs = context.getSharedPreferences("zpravy", Context.MODE_PRIVATE)

    fun load(sources: List<Source>): List<BarItem> = read().reconcile(sources)

    private fun read(): List<BarItem> {
        val raw = prefs.getString("bar_v1", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                if (o.has("site")) {
                    SiteItem(o.getString("site"))
                } else {
                    val sites = o.getJSONArray("sites")
                    FolderItem(
                        id = o.getString("folder"),
                        name = o.getString("name"),
                        sites = (0 until sites.length()).map(sites::getString),
                        lastSite = o.optString("last").ifEmpty { null },
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(bar: List<BarItem>) {
        val arr = JSONArray()
        bar.forEach { item ->
            arr.put(
                when (item) {
                    is SiteItem -> JSONObject().put("site", item.siteId)
                    is FolderItem -> JSONObject()
                        .put("folder", item.id)
                        .put("name", item.name)
                        .put("sites", JSONArray(item.sites))
                        .put("last", item.lastSite.orEmpty())
                },
            )
        }
        prefs.edit().putString("bar_v1", arr.toString()).apply()
    }
}

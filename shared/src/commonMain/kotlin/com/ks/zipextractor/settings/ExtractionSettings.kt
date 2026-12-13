package com.ks.zipextractor.settings

import com.ks.zipextractor.archive.DefaultConflictMode

/** Extraction preferences persisted in Class C storage (zero credentials). */
data class ExtractionPreferences(
    val smartExtract: Boolean = true,
    val preserveModificationTime: Boolean = true,
    val defaultConflictMode: DefaultConflictMode = DefaultConflictMode.PROMPT,
)

private const val KEY_SMART = "extract.smart"
private const val KEY_MTIME = "extract.preserveMtime"
private const val KEY_CONFLICT = "extract.defaultConflict"

fun SettingsStore.extractionPreferences(): ExtractionPreferences = ExtractionPreferences(
    smartExtract = getString(KEY_SMART) != "false",
    preserveModificationTime = getString(KEY_MTIME) != "false",
    defaultConflictMode = DefaultConflictMode.parse(getString(KEY_CONFLICT)),
)

fun SettingsStore.setSmartExtract(enabled: Boolean) = putString(KEY_SMART, enabled.toString())
fun SettingsStore.setPreserveMtime(enabled: Boolean) = putString(KEY_MTIME, enabled.toString())
fun SettingsStore.setDefaultConflictMode(mode: DefaultConflictMode) = putString(KEY_CONFLICT, mode.saved)

/** Recent archive paths stored per OS user in Class C storage (up to 10 entries; never passwords). */
object RecentArchives {
    private const val COUNT_KEY = "recent.count"
    private const val ITEM_PREFIX = "recent."
    private const val MAX_ITEMS = 10

    fun list(store: SettingsStore): List<String> {
        val count = store.getString(COUNT_KEY)?.toIntOrNull()?.coerceIn(0, MAX_ITEMS) ?: 0
        return (0 until count).mapNotNull { i -> store.getString("$ITEM_PREFIX$i")?.takeIf { it.isNotBlank() } }
    }

    fun record(store: SettingsStore, path: String) {
        val clean = path.trim()
        if (clean.isEmpty()) return
        val updated = (listOf(clean) + list(store).filterNot { it == clean }).take(MAX_ITEMS)
        save(store, updated)
    }

    fun remove(store: SettingsStore, path: String) {
        save(store, list(store).filterNot { it == path })
    }

    fun clear(store: SettingsStore) {
        save(store, emptyList())
    }

    private fun save(store: SettingsStore, items: List<String>) {
        store.putString(COUNT_KEY, items.size.toString())
        for (i in 0 until MAX_ITEMS) {
            store.putString("$ITEM_PREFIX$i", items.getOrNull(i))
        }
    }
}

package com.ks.zipextractor.settings

/**
 * Class C app settings as plain strings (`java.util.prefs` on desktop).
 * Passwords are NEVER persisted here or anywhere on disk.
 */
interface SettingsStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
}

/** In-memory settings store for unit and UI tests. */
class MemorySettingsStore : SettingsStore {
    private val values = mutableMapOf<String, String>()
    override fun getString(key: String): String? = values[key]
    override fun putString(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
    fun snapshot(): Map<String, String> = values.toMap()
}

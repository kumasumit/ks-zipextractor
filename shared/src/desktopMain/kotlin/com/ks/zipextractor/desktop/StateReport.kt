package com.ks.zipextractor.desktop

import java.io.File

/**
 * DEV-only test hook (`ZIPEXTRACTOR_STATE_FILE`): writes current UI state as one JSON line so
 * automated real-device verification scripts can inspect state reliably. Never active in PROD.
 */
object StateReport {
    fun target(isDev: Boolean, env: (String) -> String? = System::getenv): File? =
        if (isDev) env("ZIPEXTRACTOR_STATE_FILE")?.takeIf { it.isNotBlank() }?.let(::File) else null

    fun json(
        activeTab: String?,
        tabCount: Int,
        settingsOpen: Boolean,
        createOpen: Boolean,
        widthPx: Int,
        heightPx: Int,
    ): String = "{" +
        "\"activeTab\":" + (activeTab?.let(::quote) ?: "null") +
        ",\"tabCount\":" + tabCount +
        ",\"settingsOpen\":" + settingsOpen +
        ",\"createOpen\":" + createOpen +
        ",\"widthPx\":" + widthPx +
        ",\"heightPx\":" + heightPx +
        "}"

    private fun quote(s: String): String {
        val out = StringBuilder("\"")
        for (c in s) when {
            c == '"' -> out.append("\\\"")
            c == '\\' -> out.append("\\\\")
            c < ' ' -> out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> out.append(c)
        }
        return out.append('"').toString()
    }

    fun write(file: File, json: String) {
        runCatching {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json)
            if (!tmp.renameTo(file)) file.writeText(json)
        }
    }
}

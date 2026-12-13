package com.ks.zipextractor.ui

import androidx.compose.runtime.Composable
import com.ks.zipextractor.settings.LightOnlyTheme
import com.ks.zipextractor.settings.ThemeSetting

/** Host callbacks provided by desktop (macOS/Windows) or test fakes. */
interface PlatformHost {
    val isDev: Boolean get() = false
    val titleBarInsetDp: Int get() = 0
    val theme: ThemeSetting get() = LightOnlyTheme

    fun pickArchiveToOpen(onPicked: (String?) -> Unit)
    fun pickExtractDestination(suggestedDir: String?, onPicked: (String?) -> Unit)
    fun pickCreateInputsFiles(onPicked: (List<String>) -> Unit)
    fun pickCreateInputFolder(onPicked: (String?) -> Unit)
    fun pickCreateOutputFile(suggestedPath: String, formatExtension: String, onPicked: (String?) -> Unit)
    fun openFolderInSystem(path: String)
    fun shortenPath(path: String): String = path
}

@Composable
expect fun ProvideLanguage(language: String, content: @Composable () -> Unit)

expect fun formatEpochMillis(epochMs: Long, language: String): String

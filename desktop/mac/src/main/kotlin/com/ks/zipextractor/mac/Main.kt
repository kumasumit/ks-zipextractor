package com.ks.zipextractor.mac

import com.ks.zipextractor.desktop.DesktopConfig
import com.ks.zipextractor.desktop.DesktopVariant
import com.ks.zipextractor.desktop.ExternalOpen
import com.ks.zipextractor.desktop.commandLineFiles
import com.ks.zipextractor.desktop.runDesktopApp
import java.awt.Desktop
import java.util.Locale
import java.util.concurrent.TimeUnit

/** macOS entry point: system menu bar and Finder "Open With" wired before window creation. */
fun main(args: Array<String>) {
    System.setProperty("apple.laf.useScreenMenuBar", "true")
    System.setProperty("apple.awt.application.name", DesktopVariant.appName)

    if (Desktop.isDesktopSupported()) {
        val desktop = Desktop.getDesktop()
        if (desktop.isSupported(Desktop.Action.APP_OPEN_FILE)) {
            desktop.setOpenFileHandler { event -> ExternalOpen.open(event.files) }
        }
    }

    runDesktopApp(
        DesktopConfig(
            systemLanguages = preferredLanguages(),
            initialFiles = commandLineFiles(args),
            systemAppMenu = true,
            useMetaShortcuts = true,
            nativeFolderDialog = true,
        ),
    )
}

private fun preferredLanguages(): List<String> {
    val fromSystem = runCatching {
        val process = ProcessBuilder("defaults", "read", "-g", "AppleLanguages").redirectErrorStream(true).start()
        val text = process.inputStream.bufferedReader().readText()
        process.waitFor(2, TimeUnit.SECONDS)
        Regex("\"?([A-Za-z]{2,3}(?:-[A-Za-z0-9]+)*)\"?").findAll(text.substringAfter('(').substringBefore(')'))
            .map { it.groupValues[1] }.toList()
    }.getOrDefault(emptyList())
    return fromSystem.ifEmpty { listOf(Locale.getDefault().toLanguageTag()) }
}

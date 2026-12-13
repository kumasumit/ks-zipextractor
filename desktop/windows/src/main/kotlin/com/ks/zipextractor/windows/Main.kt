package com.ks.zipextractor.windows

import com.ks.zipextractor.desktop.DesktopConfig
import com.ks.zipextractor.desktop.commandLineFiles
import com.ks.zipextractor.desktop.runDesktopApp
import java.util.Locale
import javax.swing.UIManager

/** Windows entry point: forwards second-instance file args to the running window via [SingleInstance]. */
fun main(args: Array<String>) {
    val files = commandLineFiles(args)
    if (!SingleInstance.claim(files)) return
    runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
    runDesktopApp(
        DesktopConfig(
            systemLanguages = listOf(Locale.getDefault().toLanguageTag()),
            initialFiles = files,
            integration = WindowsIntegration(),
            folderPicker = FileDialogs::pickFolder,
            multiFilePicker = FileDialogs::pickFiles,
            saveFilePicker = FileDialogs::pickSaveFile,
            ownMenuBar = true,
        ),
    )
}

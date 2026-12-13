package com.ks.zipextractor.desktop

import com.ks.zipextractor.settings.SettingsStore
import java.awt.Component
import java.awt.Container
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.io.File
import java.util.prefs.Preferences

fun shortLocation(file: File): String {
    val parent = file.absoluteFile.parent ?: return ""
    val home = System.getProperty("user.home")
    return if (parent.startsWith(home)) "~" + parent.removePrefix(home) else parent
}

/** Class C preferences in `java.util.prefs` (plist on macOS, Registry on Windows). */
class PrefsSettingsStore(
    private val prefs: Preferences = Preferences.userRoot().node(DesktopVariant.prefsNode),
) : SettingsStore {
    override fun getString(key: String): String? = prefs.get(key, null)

    override fun putString(key: String, value: String?) {
        if (value == null) prefs.remove(key) else prefs.put(key, value.take(Preferences.MAX_VALUE_LENGTH))
        runCatching { prefs.flush() }
    }
}

/**
 * Wires OS `java.awt.dnd.DropTarget` onto the AWT window and its child layers so Finder and
 * Explorer drags of archives, files, and folders always reach the app.
 */
fun installFileDropTarget(
    root: Component,
    onHoverChanged: (Boolean) -> Unit,
    onFilesDropped: (List<File>) -> Unit,
) {
    val listener = object : DropTargetAdapter() {
        private fun accepts(flavors: Array<DataFlavor>): Boolean =
            flavors.any { it.isFlavorJavaFileListType }

        override fun dragEnter(dtde: DropTargetDragEvent) {
            if (accepts(dtde.currentDataFlavors)) {
                dtde.acceptDrag(DnDConstants.ACTION_COPY)
                onHoverChanged(true)
            } else {
                dtde.rejectDrag()
            }
        }

        override fun dragOver(dtde: DropTargetDragEvent) {
            if (accepts(dtde.currentDataFlavors)) {
                dtde.acceptDrag(DnDConstants.ACTION_COPY)
            } else {
                dtde.rejectDrag()
            }
        }

        override fun dragExit(dte: DropTargetEvent) {
            onHoverChanged(false)
        }

        override fun drop(dtde: DropTargetDropEvent) {
            onHoverChanged(false)
            if (!accepts(dtde.currentDataFlavors)) {
                dtde.rejectDrop()
                return
            }
            dtde.acceptDrop(DnDConstants.ACTION_COPY)
            val files = runCatching {
                @Suppress("UNCHECKED_CAST")
                dtde.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>
            }.getOrNull().orEmpty()
            dtde.dropComplete(files.isNotEmpty())
            if (files.isNotEmpty()) {
                javax.swing.SwingUtilities.invokeLater { onFilesDropped(files) }
            }
        }
    }

    fun attach(c: Component) {
        c.dropTarget = DropTarget(c, DnDConstants.ACTION_COPY, listener, true)
        if (c is Container) {
            for (child in c.components) attach(child)
        }
    }

    attach(root)
}

package com.ks.zipextractor.windows

import com.ks.zipextractor.desktop.DesktopIntegration
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import java.io.File

/** Windows integrations through JNA: live DWM dark/light title bar and Recent Docs jump list. */
class WindowsIntegration : DesktopIntegration {
    override fun applyTheme(window: java.awt.Window, dark: Boolean) {
        runCatching {
            val hwnd = Native.getWindowPointer(window) ?: return@runCatching
            val on = Memory(4).apply { setInt(0, if (dark) 1 else 0) }
            // DWMWA_USE_IMMERSIVE_DARK_MODE = 20 (19 on earlier Windows 10 builds).
            if (Dwm.INSTANCE.DwmSetWindowAttribute(hwnd, 20, on, 4) != 0) {
                Dwm.INSTANCE.DwmSetWindowAttribute(hwnd, 19, on, 4)
            }
        }
    }

    override fun onFileOpened(file: File) {
        if (!file.isFile) return
        runCatching { Shell32.INSTANCE.SHAddToRecentDocs(SHARD_PATHW, WString(file.absolutePath)) }
    }

    @Suppress("FunctionName")
    private interface Shell32 : Library {
        fun SHAddToRecentDocs(flags: Int, path: WString)
        companion object { val INSTANCE: Shell32 by lazy { Native.load("shell32", Shell32::class.java) } }
    }

    @Suppress("FunctionName")
    private interface Dwm : Library {
        fun DwmSetWindowAttribute(hwnd: Pointer, attribute: Int, value: Pointer, size: Int): Int
        companion object { val INSTANCE: Dwm by lazy { Native.load("dwmapi", Dwm::class.java) } }
    }

    private companion object {
        const val SHARD_PATHW = 3
    }
}

package com.ks.zipextractor.desktop

import java.io.File

/**
 * PROD vs DEV variant separation (`-PksVariant=dev` passes `-Dzipextractor.variant=dev`).
 * DEV uses separate `java.util.prefs` node, app name, icons, and cache folders.
 */
object DesktopVariant {
    val isDev: Boolean = System.getProperty("zipextractor.variant") == "dev"

    val appName: String = if (isDev) "KS ZipExtractor DEV" else "KS ZipExtractor"

    /** Class C `java.util.prefs` node: PROD `com/ks/zipextractor` vs DEV `com/ks/zipextractor-dev`. */
    val prefsNode: String = if (isDev) "com/ks/zipextractor-dev" else "com/ks/zipextractor"

    private val home: String get() = System.getProperty("user.home")
    private val windows: Boolean get() = System.getProperty("os.name").startsWith("Windows")

    fun supportDir(): File =
        File(if (windows) System.getenv("APPDATA") ?: home else "$home/Library/Application Support", appName)

    fun cacheDir(): File =
        if (windows) File(System.getenv("LOCALAPPDATA") ?: home, appName)
        else File(home, "Library/Caches/com.ks.zipextractor" + if (isDev) ".dev" else "")
}

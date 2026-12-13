package com.ks.zipextractor.settings

/**
 * Theme mode interface exposed to `commonMain` UI; backed by `com.ks:utility-theme` (`ThemePreference`)
 * on desktop.
 */
interface ThemeSetting {
    val choices: List<String>
    val selected: String
    fun select(id: String)
    fun isDark(systemIsDark: Boolean): Boolean
}

/** Fixed light/dark test helper. */
object LightOnlyTheme : ThemeSetting {
    override val choices: List<String> = emptyList()
    override val selected: String = "light"
    override fun select(id: String) {}
    override fun isDark(systemIsDark: Boolean) = false
}

const val THEME_KEY = "theme"

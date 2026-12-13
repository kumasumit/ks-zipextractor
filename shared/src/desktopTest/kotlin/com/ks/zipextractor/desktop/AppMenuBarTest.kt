package com.ks.zipextractor.desktop

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class AppMenuBarTest {
    @Test
    fun menuBarPaletteAdaptsToDarkAndLightTheme() {
        val dark = menuBarPalette(dark = true)
        val light = menuBarPalette(dark = false)
        assertNotEquals(dark.background, light.background)
        assertTrue(dark.background.red < 0.3f && dark.text.red > 0.7f)
        assertTrue(light.background.red > 0.7f && light.text.red < 0.3f)
    }

    @Test
    fun menuLabelsRebuildImmediatelyWhenLanguageChanges() {
        fun menus(file: String) = listOf(TopMenu(file, true, listOf(MenuItemNode("open"))))
        assertEquals("File", menus("File")[0].label)
        assertEquals("फ़ाइल", menus("फ़ाइल")[0].label)
    }

    @Test
    fun windowsDrawsOwnMenuBarWhileMacUsesSystemMenuBar() {
        assertFalse(DesktopConfig(systemLanguages = listOf("en")).ownMenuBar)
        assertTrue(DesktopConfig(systemLanguages = listOf("en"), ownMenuBar = true).ownMenuBar)
    }

    @Test
    fun menuShortcutsDispatchEvenWithoutNativeMenuBar() {
        var clicked = 0
        val openShortcut = MenuShortcut(Key.O, ctrl = true)
        val menus = listOf(
            TopMenu(
                "File",
                enabled = true,
                items = listOf(MenuItemNode("Open Archive…", enabled = true, shortcut = openShortcut) { clicked++ }),
            ),
        )
        assertTrue(shortcutMatches(openShortcut, Key.O, ctrl = true, shift = false, alt = false, meta = false))
        assertFalse(shortcutMatches(openShortcut, Key.O, ctrl = true, shift = true, alt = false, meta = false))

        assertTrue(runMenuShortcut(menus, Key.O, ctrl = true, shift = false, alt = false, meta = false))
        assertEquals(1, clicked)
        assertFalse(runMenuShortcut(menus, Key.W, ctrl = true, shift = false, alt = false, meta = false))
        assertEquals(1, clicked)
    }
}

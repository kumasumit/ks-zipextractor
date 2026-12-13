package com.ks.zipextractor.desktop

import com.ks.zipextractor.settings.MemorySettingsStore
import com.ks.zipextractor.ui.MIN_WINDOW_HEIGHT_DP
import com.ks.zipextractor.ui.MIN_WINDOW_WIDTH_DP
import com.ks.zipextractor.ui.WidthClass
import com.ks.zipextractor.ui.widthClassOf
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WindowMemoryTest {
    @Test
    fun widthClassesMatchResponsiveDesktopBreakpoints() {
        assertEquals(480, MIN_WINDOW_WIDTH_DP)
        assertEquals(360, MIN_WINDOW_HEIGHT_DP)
        assertEquals(WidthClass.Compact, widthClassOf(480f))
        assertEquals(WidthClass.Compact, widthClassOf(599f))
        assertEquals(WidthClass.Medium, widthClassOf(600f))
        assertEquals(WidthClass.Medium, widthClassOf(840f))
        assertEquals(WidthClass.Expanded, widthClassOf(841f))
        assertEquals(WidthClass.Expanded, widthClassOf(1920f))
    }

    @Test
    fun boundsRoundTripAndClampOnDisconnectedMonitor() {
        val store = MemorySettingsStore()
        val saved = WindowBounds(1900, 120, 1080, 720, maximized = false)
        saveBounds(store, saved)
        assertEquals(saved, loadBounds(store))

        // Monitor 2 unplugged -> clamp back onto primary 1280x800 screen
        val clamped = clampToScreens(saved, listOf(ScreenArea(0, 0, 1280, 800)))!!
        assertTrue(clamped.x >= 0 && clamped.x + clamped.width <= 1280)
        assertTrue(clamped.y >= 0 && clamped.y + clamped.height <= 800)

        // Window larger than tiny screen shrinks down to screen size while honoring minimum when room permits
        val tiny = clampToScreens(WindowBounds(0, 0, 200, 100), listOf(ScreenArea(0, 0, 1024, 768)))!!
        assertEquals(480, tiny.width)
        assertEquals(360, tiny.height)
    }

    @Test
    fun stateReportOnlyEnabledInDevBuilds() {
        val env: (String) -> String? = { if (it == "ZIPEXTRACTOR_STATE_FILE") "/tmp/state.json" else null }
        assertNull(StateReport.target(isDev = false, env = env))
        assertEquals(File("/tmp/state.json"), StateReport.target(isDev = true, env = env))

        val line = StateReport.json("my\"zip.zip", 2, settingsOpen = true, createOpen = false, widthPx = 1080, heightPx = 720)
        assertTrue(line.contains("\"activeTab\":\"my\\\"zip.zip\""))
        assertTrue(line.contains("\"tabCount\":2"))
        assertTrue(line.contains("\"settingsOpen\":true"))
    }
}

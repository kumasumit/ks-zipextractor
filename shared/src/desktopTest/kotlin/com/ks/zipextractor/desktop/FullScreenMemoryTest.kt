package com.ks.zipextractor.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FullScreenMemoryTest {
    private class FakeAccess(
        bounds: java.awt.Rectangle,
        override var maximized: Boolean = false,
    ) : WindowAccess {
        private val queue = ArrayDeque<() -> Unit>()
        private var resizesThisEvent = 0
        var nudges = 0

        override var bounds: java.awt.Rectangle = bounds
            set(value) {
                resize()
                field = value
            }

        private fun resize() {
            resizesThisEvent++
            check(resizesThisEvent <= 1) { "Reentry into ignoringRedrawRequests: second resize inside the same event" }
        }

        override fun post(block: () -> Unit) {
            queue.addLast(block)
        }

        override fun nudgeUp() {
            resize()
            nudges++
        }

        override fun nudgeDown() {
            resize()
        }

        fun pump() {
            while (queue.isNotEmpty()) {
                resizesThisEvent = 0
                queue.removeFirst()()
            }
        }

        fun endEvent() {
            resizesThisEvent = 0
        }
    }

    @Test
    fun leavingFullScreenRestoresPreviousBoundsAndPlacement() {
        val state = WindowState(size = DpSize(820.dp, 540.dp), position = WindowPosition(160.dp, 90.dp))
        val memory = FullScreenMemory()
        memory.enter(state)
        assertEquals(WindowPlacement.Fullscreen, state.placement)

        state.size = DpSize(500.dp, 320.dp)
        state.position = WindowPosition(0.dp, 0.dp)
        memory.leave(state)

        assertEquals(WindowPlacement.Floating, state.placement)
        assertEquals(DpSize(820.dp, 540.dp), state.size)
        assertEquals(WindowPosition(160.dp, 90.dp), state.position)
    }

    @Test
    fun maximizedWindowRemainsMaximizedAfterFullScreen() = runTest {
        val state = WindowState(placement = WindowPlacement.Maximized, size = DpSize(960.dp, 640.dp))
        val memory = FullScreenMemory()
        val access = FakeAccess(java.awt.Rectangle(0, 0, 1536, 864), maximized = true)
        memory.enter(state, access)
        memory.leave(state)
        access.maximized = false
        memory.settle(state, access) { }
        access.pump()

        assertEquals(WindowPlacement.Maximized, state.placement)
        assertTrue(access.maximized)
    }

    @Test
    fun frameRestoresWithoutReentryAtAllWindowsScales() = runTest {
        for (scale in listOf(1.25f, 1.5f, 1.75f, 2f)) {
            val state = WindowState(size = DpSize(1080.dp, 720.dp), position = WindowPosition(48.dp, 48.dp))
            val before = java.awt.Rectangle(48, 48, 1080, 720)
            val access = FakeAccess(before)
            val memory = FullScreenMemory()
            memory.enter(state, access)
            access.bounds = java.awt.Rectangle(
                (48 / scale).toInt(),
                (48 / scale).toInt(),
                (1080 / scale).toInt(),
                (720 / scale).toInt(),
            )
            memory.leave(state)
            access.endEvent()
            memory.settle(state, access) { }
            access.pump()
            assertEquals(before, access.bounds, "scale $scale")
            assertEquals(1, access.nudges, "scale $scale")
        }
    }

    @Test
    fun minimumWindowSizeHonors480By360DpAcrossScales() {
        assertEquals(DpSize(600.dp, 450.dp), atLeastMinimum(DpSize(480.dp, 360.dp), 1.25f))
        assertEquals(DpSize(720.dp, 540.dp), atLeastMinimum(DpSize(480.dp, 360.dp), 1.5f))
        assertEquals(DpSize(840.dp, 630.dp), atLeastMinimum(DpSize(600.dp, 450.dp), 1.75f))
        assertEquals(DpSize(960.dp, 720.dp), atLeastMinimum(DpSize(480.dp, 360.dp), 2f))
        assertEquals(600 to 450, minimumPixels(1.25f))
    }

    // issue: ZE-005
    @Test
    fun macWindowsUsePointsSoRetinaNeverDoublesTheMinimum() {
        assertEquals(1f, windowUnitScale("Mac OS X", 2f))
        assertEquals(DpSize(480.dp, 360.dp), atLeastMinimum(DpSize(300.dp, 200.dp), windowUnitScale("Mac OS X", 2f)))
        assertEquals(1.25f, windowUnitScale("Windows 11", 1.25f))
        assertEquals(1f, windowUnitScale("Windows 11", 0.5f))
    }
}

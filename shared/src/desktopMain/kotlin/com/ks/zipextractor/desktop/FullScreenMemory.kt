package com.ks.zipextractor.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.ks.zipextractor.ui.MIN_WINDOW_HEIGHT_DP
import com.ks.zipextractor.ui.MIN_WINDOW_WIDTH_DP

/**
 * Remembers window placement, size, position, and native bounds before entering full screen
 * and restores them cleanly (including maximized windows and two-step SwingUtilities.invokeLater nudge
 * to avoid `Reentry into ignoringRedrawRequests` crashes).
 */
internal class FullScreenMemory {
    private var placement: WindowPlacement? = null
    private var size = DpSize.Unspecified
    private var position: WindowPosition = WindowPosition.PlatformDefault
    private var frame: java.awt.Rectangle? = null
    private var normal: java.awt.Rectangle? = null

    fun noteNormal(access: WindowAccess) {
        normal = access.bounds
    }

    fun enter(state: WindowState, access: WindowAccess? = null) {
        if (state.placement != WindowPlacement.Fullscreen) {
            placement = state.placement
            size = state.size
            position = state.position
            frame = access?.bounds
        }
        state.placement = WindowPlacement.Fullscreen
    }

    fun leave(state: WindowState) {
        if (size.isSpecified && placement != WindowPlacement.Maximized) state.size = size
        if (position.isSpecified && placement != WindowPlacement.Maximized) state.position = position
        state.placement = WindowPlacement.Floating
    }

    suspend fun settle(
        state: WindowState,
        access: WindowAccess,
        pause: suspend () -> Unit = { kotlinx.coroutines.delay(150) },
    ) {
        val wasMaximized = placement == WindowPlacement.Maximized
        val target = if (wasMaximized) normal else frame
        placement = null
        pause()
        if (target != null && access.bounds != target) access.bounds = target
        if (wasMaximized) {
            state.placement = WindowPlacement.Maximized
            pause()
            if (!access.maximized) access.maximized = true
        } else if (target != null) {
            access.post { access.nudgeUp(); access.post { access.nudgeDown() } }
        }
    }
}

internal interface WindowAccess {
    var bounds: java.awt.Rectangle
    var maximized: Boolean
    fun post(block: () -> Unit)
    fun nudgeUp()
    fun nudgeDown()
}

internal class FrameAccess(private val frame: java.awt.Frame) : WindowAccess {
    override var bounds: java.awt.Rectangle
        get() = frame.bounds
        set(value) { frame.bounds = value }

    override var maximized: Boolean
        get() = frame.extendedState and java.awt.Frame.MAXIMIZED_BOTH == java.awt.Frame.MAXIMIZED_BOTH
        set(value) {
            frame.extendedState = if (value) {
                frame.extendedState or java.awt.Frame.MAXIMIZED_BOTH
            } else {
                frame.extendedState and java.awt.Frame.MAXIMIZED_BOTH.inv()
            }
        }

    override fun post(block: () -> Unit) = javax.swing.SwingUtilities.invokeLater(block)

    private var nudged: java.awt.Rectangle? = null

    override fun nudgeUp() {
        val b = frame.bounds
        nudged = b
        frame.setSize(b.width + 1, b.height)
    }

    override fun nudgeDown() {
        nudged?.let { frame.setSize(it.width, it.height) }
        nudged = null
    }
}

internal fun minimumPixels(scale: Float) =
    kotlin.math.round(MIN_WINDOW_WIDTH_DP * scale).toInt() to kotlin.math.round(MIN_WINDOW_HEIGHT_DP * scale).toInt()

internal fun atLeastMinimum(size: DpSize, scale: Float): DpSize {
    val (w, h) = minimumPixels(scale)
    return DpSize(size.width.coerceAtLeast(w.dp), size.height.coerceAtLeast(h.dp))
}

internal fun screenScale(frame: java.awt.Window): Float = windowUnitScale(
    System.getProperty("os.name").orEmpty(),
    runCatching { frame.graphicsConfiguration.defaultTransform.scaleX.toFloat() }.getOrDefault(1f),
)

/**
 * How many window units one dp is. On Windows the window unit can be one physical pixel, so the
 * display scale applies; macOS sizes windows in points (Retina reports scale 2), so it never does.
 */
// issue: ZE-005
internal fun windowUnitScale(osName: String, transformScale: Float): Float =
    if (osName.startsWith("Mac")) 1f else transformScale.takeIf { it >= 1f } ?: 1f

internal fun windowShortcutHandler(ownMenuBar: Boolean, menus: () -> List<TopMenu>): (KeyEvent) -> Boolean =
    { event -> ownMenuBar && handleMenuShortcut(menus(), event) }

internal fun windowShortcut(ownMenuBar: Boolean, menus: List<TopMenu>, key: Key): Boolean =
    ownMenuBar && runMenuShortcut(menus, key, ctrl = false, shift = false, alt = false, meta = false)

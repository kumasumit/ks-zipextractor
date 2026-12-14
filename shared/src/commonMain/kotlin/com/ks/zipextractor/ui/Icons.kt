package com.ks.zipextractor.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Custom clean-room vector icons on a 24x24 grid. */
object ZipIcons {
    private fun icon(name: String, filled: PathBuilder.() -> Unit = {}, stroked: PathBuilder.() -> Unit = {}) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White), pathBuilder = filled)
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = stroked,
            )
        }.build()

    val Archive = icon("archive", stroked = {
        moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 9f); lineTo(4f, 9f); close()
        moveTo(5.5f, 9f); lineTo(5.5f, 19.5f); lineTo(18.5f, 19.5f); lineTo(18.5f, 9f)
        moveTo(12f, 9f); lineTo(12f, 16f)
        moveTo(10f, 13.5f); lineTo(14f, 13.5f)
    })

    val Folder = icon("folder", stroked = {
        moveTo(3.5f, 6f); lineTo(9.5f, 6f); lineTo(11.5f, 8f); lineTo(20.5f, 8f)
        lineTo(20.5f, 18.5f); lineTo(3.5f, 18.5f); close()
    })

    val FileDoc = icon("file", stroked = {
        moveTo(6f, 3.5f); lineTo(14f, 3.5f); lineTo(18f, 7.5f); lineTo(18f, 20.5f); lineTo(6f, 20.5f); close()
        moveTo(14f, 3.5f); lineTo(14f, 7.5f); lineTo(18f, 7.5f)
    })

    val Extract = icon("extract", stroked = {
        moveTo(12f, 4f); lineTo(12f, 15f)
        moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f)
        moveTo(4.5f, 17.5f); lineTo(4.5f, 20f); lineTo(19.5f, 20f); lineTo(19.5f, 17.5f)
    })

    val Plus = icon("plus", stroked = {
        moveTo(12f, 5f); lineTo(12f, 19f)
        moveTo(5f, 12f); lineTo(19f, 12f)
    })

    val ShieldCheck = icon("shieldcheck", stroked = {
        moveTo(12f, 3.5f); lineTo(19f, 6.5f); lineTo(19f, 12f)
        curveTo(19f, 16.5f, 15.8f, 19.5f, 12f, 21f)
        curveTo(8.2f, 19.5f, 5f, 16.5f, 5f, 12f)
        lineTo(5f, 6.5f); close()
        moveTo(9f, 12f); lineTo(11.2f, 14.2f); lineTo(15.5f, 9.8f)
    })

    val Lock = icon("lock", stroked = {
        moveTo(6.5f, 11f); lineTo(17.5f, 11f); lineTo(17.5f, 20f); lineTo(6.5f, 20f); close()
        moveTo(8.5f, 11f); lineTo(8.5f, 8f)
        curveTo(8.5f, 5.5f, 15.5f, 5.5f, 15.5f, 8f)
        lineTo(15.5f, 11f)
    })

    val Settings = icon("settings", stroked = {
        moveTo(4f, 7f); lineTo(20f, 7f); moveTo(4f, 12f); lineTo(20f, 12f); moveTo(4f, 17f); lineTo(20f, 17f)
    }, filled = {
        addCircle(15f, 7f, 2.3f); addCircle(8f, 12f, 2.3f); addCircle(13f, 17f, 2.3f)
    })

    val Close = icon("close", stroked = {
        moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f)
    })

    val Search = icon("search", stroked = {
        addCircle(10.5f, 10.5f, 6f)
        moveTo(15f, 15f); lineTo(20f, 20f)
    })

    val ArrowUp = icon("arrowup", stroked = {
        moveTo(12f, 19f); lineTo(12f, 5f)
        moveTo(6.5f, 10.5f); lineTo(12f, 5f); lineTo(17.5f, 10.5f)
    })

    val ChevronRight = icon("chevronright", stroked = {
        moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
    })

    val ChevronDown = icon("chevrondown", stroked = {
        moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
    })

    val Check = icon("check", stroked = {
        moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f)
    })

    val Sidebar = icon("sidebar", stroked = {
        moveTo(3.5f, 5f); lineTo(20.5f, 5f); lineTo(20.5f, 19f); lineTo(3.5f, 19f); close()
        moveTo(9.5f, 5f); lineTo(9.5f, 19f)
    })

    val Eye = icon("eye", stroked = {
        moveTo(2.5f, 12f); curveTo(5.5f, 6.5f, 18.5f, 6.5f, 21.5f, 12f)
        curveTo(18.5f, 17.5f, 5.5f, 17.5f, 2.5f, 12f); close()
        addCircle(12f, 12f, 2.5f)
    })

    val EyeOff = icon("eyeoff", stroked = {
        moveTo(2.5f, 12f); curveTo(5.5f, 7f, 18.5f, 7f, 21.5f, 12f)
        moveTo(4f, 4f); lineTo(20f, 20f)
    })

    val Warning = icon("warning", stroked = {
        moveTo(12f, 4f); lineTo(21f, 19.5f); lineTo(3f, 19.5f); close()
        moveTo(12f, 10f); lineTo(12f, 14f)
        moveTo(12f, 17f); lineTo(12f, 17.2f)
    })

    val Home = icon("home", stroked = {
        moveTo(4f, 10.5f); lineTo(12f, 4f); lineTo(20f, 10.5f)
        moveTo(6f, 9.5f); lineTo(6f, 19.5f); lineTo(18f, 19.5f); lineTo(18f, 9.5f)
    })

    private fun PathBuilder.addCircle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = cx + r, y1 = cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = cx - r, y1 = cy)
        close()
    }
}

package com.webview.builder.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

//========== ICONS ==========
// The same stroke icons (24px grid) as the desktop app (tool/web/app.js).

object AppIcons {
    val Folder = strokes("M4 20h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.7-.9l-.8-1.2A2 2 0 0 0 7.9 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z")
    val Key = strokes(circle(7.5f, 15.5f, 4.5f), "m10.7 12.3 9.3-9.3M17 6l3 3M14.5 8.5l2 2")
    val Sliders = strokes("M4 6h10M4 12h4M14 12h6M4 18h12", circle(17f, 6f, 2f), circle(11f, 12f, 2f), circle(19f, 18f, 2f))
    val Plus = strokes("M12 5v14M5 12h14")
    val Search = strokes(circle(11f, 11f, 7f), "m20 20-3.5-3.5")
    val Alert = strokes("M12 3 2 20h20L12 3Z", "M12 10v4M12 17h.01")
    val Info = strokes(circle(12f, 12f, 9f), "M12 11v5M12 8h.01")
    val Edit = strokes("M4 20h4L19 9l-4-4L4 16v4Z")
    val Trash = strokes("M3 6h18M8 6V4h8v2M6 6l1 15h10l1-15M10 11v6M14 11v6")
    val Image = strokes("M7 3h10a4 4 0 0 1 4 4v10a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4V7a4 4 0 0 1 4-4Z", circle(9f, 9f, 2f), "m21 15-5-5L5 21")
    val Share = strokes(circle(18f, 5f, 3f), circle(6f, 12f, 3f), circle(18f, 19f, 3f), "m8.6 13.5 6.8 4M15.4 6.5l-6.8 4")
    val Back = strokes("m15 18-6-6 6-6")
    val Down = strokes("m6 9 6 6 6-6")

    // Thick versions for badges and step marks.
    val CheckBold = strokes("M20 6 9 17l-5-5", width = 4.5f)
    val CrossBold = strokes("M18 6 6 18M6 6l12 12", width = 4.5f)
    val EditBold = strokes("M4 20h4L19 9l-4-4L4 16v4Z", width = 3.5f)

    private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    private fun strokes(vararg paths: String, width: Float = 2f): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            for (path in paths) addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
}

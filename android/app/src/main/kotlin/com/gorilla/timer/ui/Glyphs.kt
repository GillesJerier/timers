package com.gorilla.timer.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The design system's line icons: 24dp grid, 1.6 stroke, round caps and joins.
 * Drawn white; Icon() tints them with the current content colour.
 */
object Glyphs {
    private fun line(name: String, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        )
        for (p in paths) {
            builder.addPath(
                pathData = addPathNodes(p),
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }

    val ChevronDown = line("ChevronDown", "M6 9l6 6 6-6")
    val ChevronLeft = line("ChevronLeft", "M15 6l-6 6 6 6")
    val ChevronRight = line("ChevronRight", "M9 6l6 6-6 6")
    val Search = line("Search", "M17 11a6 6 0 1 1-12 0a6 6 0 1 1 12 0z", "M15.5 15.5L20 20")
    val Check = line("Check", "M5 12.5l4.5 4.5L19 7.5")
    val Document = line("Document", "M7 3h7l4 4v14H7z", "M14 3v4h4M10 12h5M10 16h5")
    val Import = line("Import", "M12 4v11M7.5 11l4.5 4.5L16.5 11M5 20h14")
    val Close = line("Close", "M6 6l12 12M18 6L6 18")
    val Skip = line("Skip", "M6 6l8 6-8 6z", "M18 6v12")
    val Flag = line("Flag", "M5 21V4h11l-2 4 2 4H5")
    val Minus = line("Minus", "M5 12h14")
    val Plus = line("Plus", "M12 5v14M5 12h14")
    val Pause = line("Pause", "M9 6v12M15 6v12")
    val Play = line("Play", "M8 5l11 7-11 7z")
    val Replay = line("Replay", "M4 12a8 8 0 1 0 2.3-5.7", "M4 4v4h4")

    /** GET READY: a stopwatch. */
    val Stopwatch = line(
        "Stopwatch",
        "M4.5 13.5a7.5 7.5 0 1 0 15 0a7.5 7.5 0 1 0 -15 0",
        "M12 13.5V9.5M9.5 2.5h5M18 6.5l1.5-1.5",
    )

    /** WORK: a kettlebell, like the one in the app icon. */
    val Kettlebell = line(
        "Kettlebell",
        "M8.7 10.3C8.2 9.6 8 8.9 8 8a4 4 0 0 1 8 0c0 .9-.2 1.6-.7 2.3",
        "M8.2 20.5A6.5 6.5 0 1 1 15.8 20.5Z",
    )

    /** REST: wind, a breath. */
    val Wind = line("Wind", "M3 9h11a3 3 0 1 0-3-3", "M3 15h14a3 3 0 1 1-3 3", "M3 12h7")
}

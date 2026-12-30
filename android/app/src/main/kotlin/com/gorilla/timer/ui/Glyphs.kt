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

    val Bookmark = line("Bookmark", "M7 4h10v16l-5-4-5 4z")
    val History = line("History", "M4 12a8 8 0 1 0 2.3-5.7", "M4 4v4h4", "M12 8v4.5l3 2")
    val Sliders = line("Sliders", "M4 7h9M17 7h3M4 17h3M11 17h9", "M13 5v4M7 15v4")
    val Chart = line("Chart", "M4 19h16", "M5 15l4-4 3 3 6-7")
    val Trash = line("Trash", "M5 7h14M10 7V4h4v3", "M7 7l1 13h8l1-13")
    val ArrowUp = line("ArrowUp", "M12 19V5M6 11l6-6 6 6")
    val ArrowDown = line("ArrowDown", "M12 5v14M6 13l6 6 6-6")
    val Share = line("Share", "M12 15V4M8 8l4-4 4 4", "M5 13v6h14v-6")
    val Trophy = line("Trophy", "M7 4h10v5a5 5 0 0 1-10 0z", "M7 6H4v1a3 3 0 0 0 3 3M17 6h3v1a3 3 0 0 1-3 3M12 14v4M8 20h8")
}

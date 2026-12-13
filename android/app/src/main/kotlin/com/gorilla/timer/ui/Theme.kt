package com.gorilla.timer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.gorilla.timer.R
import com.gorilla.timer.core.SegmentKind

val GorillaOrange = Color(0xFFFF6F00)
val PrepColor = Color(0xFFF9A825)
val WorkColor = Color(0xFF2E7D32)
val RestColor = Color(0xFF1565C0)
val DoneColor = Color(0xFF37474F)
val PausedColor = Color(0xFF424242)

/** The digital clock font from the original web app. */
val DigitalFont = FontFamily(Font(R.font.digital_7))

fun phaseColor(kind: SegmentKind): Color = when (kind) {
    SegmentKind.PREPARE -> PrepColor
    SegmentKind.WORK -> WorkColor
    SegmentKind.REST -> RestColor
}

private val colors = darkColorScheme(
    primary = GorillaOrange,
    onPrimary = Color.Black,
    secondary = Color(0xFFFFB74D),
    onSecondary = Color.Black,
    primaryContainer = Color(0xFF4E2600),
    onPrimaryContainer = Color(0xFFFFDCC2),
    background = Color(0xFF121212),
    surface = Color(0xFF121212),
    surfaceVariant = Color(0xFF2A2A2A),
    surfaceContainer = Color(0xFF1E1E1E),
    surfaceContainerHigh = Color(0xFF262626),
)

@Composable
fun GorillaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}

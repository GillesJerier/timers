package com.gorilla.timer.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gorilla.timer.R
import com.gorilla.timer.core.SegmentKind

// Design system "Gorilla Timer": a black screen where the only light is the progress ring.

// Grounds and surfaces
val Ground = Color(0xFF000000)
val Surface1 = Color(0xFF0E0E0E)
val Surface2 = Color(0xFF1F1F1F)
val Surface3 = Color(0xFF3D3D3D)

// Lines
val LineFaint = Color(0xFF1C1C1C)
val RingTrack = Color(0xFF3C3C3C)
val LineStrong = Color(0xFF5E5E5E)

// Text
val Ink = Color(0xFFFFFFFF)
val InkMuted = Color(0xFF8A8A8A)

// Brand and phases
val GorillaOrange = Color(0xFFFF6F00)
val OnBrand = Color(0xFF000000)
val PhaseWork = Color(0xFFEA3214)
val GlowHead = Color(0xFFFFE28D)
val PhasePrepare = Color(0xFFFFC233)
val PhaseRest = Color(0xFF4A90FF)
val GlowRestHead = Color(0xFFCFE2FF)

/** The digital clock font from the original web app, kept for the summary. */
val DigitalFont = FontFamily(Font(R.font.digital_7))

val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
    Font(R.font.manrope_extrabold, FontWeight.Black),
)

/** Clock digits: Manrope Bold with tabular figures, so the digits don't jump. */
val ClockStyle = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.Bold,
    fontFeatureSettings = "tnum",
    letterSpacing = (-0.01).em,
    lineHeight = 1.em,
)

/** Small uppercase captions such as WORK or ROUND 3 / 8. */
val PhaseLabelStyle = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.Bold,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.14.em,
)

/** Labels of pill buttons and segments, uppercase. */
val ButtonLabelStyle = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.08.em,
)

/** Ring colours of a phase: tail, middle, bright head. */
data class RingColors(val tail: Color, val middle: Color, val head: Color, val label: Color)

fun ringColors(kind: SegmentKind, paused: Boolean): RingColors = when {
    paused -> RingColors(LineStrong, LineStrong, LineStrong, InkMuted)
    kind == SegmentKind.PREPARE -> RingColors(PhasePrepare, PhasePrepare, GlowHead, PhasePrepare)
    kind == SegmentKind.REST -> RingColors(PhaseRest, PhaseRest, GlowRestHead, PhaseRest)
    else -> RingColors(PhaseWork, GorillaOrange, GlowHead, PhaseWork)
}

fun phaseColor(kind: SegmentKind): Color = ringColors(kind, paused = false).label

private val colors = darkColorScheme(
    primary = GorillaOrange,
    onPrimary = OnBrand,
    secondary = GorillaOrange,
    onSecondary = OnBrand,
    primaryContainer = Color(0xFF4E2600),
    onPrimaryContainer = Color(0xFFFFDCC2),
    secondaryContainer = Surface3,
    onSecondaryContainer = Ink,
    background = Ground,
    onBackground = Ink,
    surface = Ground,
    onSurface = Ink,
    surfaceVariant = Surface2,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = Ground,
    surfaceContainerLow = Surface1,
    surfaceContainer = Surface1,
    surfaceContainerHigh = Surface1,
    surfaceContainerHighest = Surface2,
    outline = LineStrong,
    outlineVariant = LineFaint,
)

private val base = Typography()
private val typography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = Manrope),
    displayMedium = base.displayMedium.copy(fontFamily = Manrope),
    displaySmall = base.displaySmall.copy(fontFamily = Manrope),
    headlineLarge = base.headlineLarge.copy(fontFamily = Manrope),
    headlineMedium = base.headlineMedium.copy(fontFamily = Manrope),
    headlineSmall = base.headlineSmall.copy(fontFamily = Manrope),
    titleLarge = base.titleLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleMedium = base.titleMedium.copy(fontFamily = Manrope, fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontFamily = Manrope),
    bodyLarge = base.bodyLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = base.bodyMedium.copy(fontFamily = Manrope, fontWeight = FontWeight.Medium),
    bodySmall = base.bodySmall.copy(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = base.labelLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(fontFamily = Manrope),
    labelSmall = base.labelSmall.copy(fontFamily = Manrope),
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(44.dp),
)

@Composable
fun GorillaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes, content = content)
}

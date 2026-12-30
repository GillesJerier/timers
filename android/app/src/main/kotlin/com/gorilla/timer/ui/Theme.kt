package com.gorilla.timer.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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

// Design system "Gorilla Training v2": a calm teal night with one lime light.

// The screen gradient, and the glow behind the main card
val BgTop = Color(0xFF0F2226)
val BgMid = Color(0xFF163434)
val BgBottom = Color(0xFF04120F)
val BgGlow = Color(0xFF2F5F57)

// Glass: translucent fills on the gradient. The third is for what is pressed or selected.
val Glass1 = Color(0x0FC8FFEB)
val Glass2 = Color(0x1AC8FFEB)
val Glass3 = Color(0x29C8FFEB)
val GlassBorder = Color(0x1FD2FFF0)
val GlassEdge = Color(0x38FFFFFF)
val HeroGlow = Color(0x3396EBBE)

// Lines and tracks
val LineStrong = Color(0xFF5F857F)
val TickOff = Color(0x33C8FFEB)
val Track = Color(0x1FC8FFEB)
val ChartGrid = Color(0x14C8FFEB)

// Text. The muted one is too faint on the glow: the soft one is for the main card.
val Ink = Color(0xFFECFDF9)
val InkSoft = Color(0xFFD9EEEA)
val InkMuted = Color(0xFF9CC3BC)

// The accent, and the digits of the clock
val Lime = Color(0xFFC4F59A)
val OnLime = Color(0xFF07140B)
val Mint = Color(0xFFC9FBCD)

// Phases and states
val PhaseRest = Color(0xFF7CC9FF)
val PhasePrepare = Color(0xFFFFD37A)
val Record = Color(0xFFFFE6B5)
val Danger = Color(0xFFFF9A86)

val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
    Font(R.font.manrope_extrabold, FontWeight.Black),
)

/** The clock face: heavy and wide, like a sports watch. */
val ArchivoExpanded = FontFamily(
    Font(R.font.archivo_expanded_bold, FontWeight.Bold),
    Font(R.font.archivo_expanded_extrabold, FontWeight.ExtraBold),
)

/** The digits of the timer, with tabular figures so they don't jump. Always in [Mint]. */
val ClockStyle = TextStyle(
    fontFamily = ArchivoExpanded,
    fontWeight = FontWeight.ExtraBold,
    fontFeatureSettings = "tnum",
    letterSpacing = (-0.01).em,
    lineHeight = 1.em,
)

/** Values such as a load, the reps or a set time. */
val ValueStyle = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.SemiBold,
    fontFeatureSettings = "tnum",
    fontSize = 32.sp,
    lineHeight = 36.sp,
    letterSpacing = (-0.01).em,
)

val BigTitleStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp)

/** Centred title of the top bar. */
val BarTitleStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp)

/** Small uppercase captions such as TIME LEFT or REST. */
val LabelStyle = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.Bold,
    fontFeatureSettings = "tnum",
    fontSize = 11.sp,
    lineHeight = 14.sp,
    letterSpacing = 0.12.em,
)

/** Labels of pill buttons, sentence case. */
val ButtonLabelStyle = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.SemiBold,
    fontFeatureSettings = "tnum",
    fontSize = 16.sp,
    lineHeight = 20.sp,
)

/** Colours of a phase: the first lit tick and the pill's dot, then the bright end of the ticks. */
data class PhaseColors(val base: Color, val head: Color)

fun phaseColors(kind: SegmentKind, paused: Boolean): PhaseColors = when {
    paused -> PhaseColors(LineStrong, LineStrong)
    kind == SegmentKind.PREPARE -> PhaseColors(PhasePrepare, Color(0xFFFFEFC9))
    kind == SegmentKind.REST -> PhaseColors(PhaseRest, Color(0xFFCFE9FF))
    else -> PhaseColors(Lime, Mint)
}

/** Dialogs and menus float above everything: their ground is opaque. */
val DialogGround = BgMid
private val MenuGround = Color(0xFF1D403F)

private val colors = darkColorScheme(
    primary = Lime,
    onPrimary = OnLime,
    secondary = Lime,
    onSecondary = OnLime,
    primaryContainer = Color(0xFF2B4A3F),
    onPrimaryContainer = Mint,
    secondaryContainer = Color(0xFF2B4A47),
    onSecondaryContainer = Ink,
    background = BgMid,
    onBackground = Ink,
    surface = DialogGround,
    onSurface = Ink,
    surfaceVariant = MenuGround,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = BgBottom,
    surfaceContainerLow = BgTop,
    surfaceContainer = MenuGround,
    surfaceContainerHigh = DialogGround,
    surfaceContainerHighest = MenuGround,
    inverseSurface = Ink,
    inverseOnSurface = BgBottom,
    inversePrimary = BgGlow,
    outline = LineStrong,
    outlineVariant = GlassBorder,
    error = Danger,
    onError = BgBottom,
)

private val base = Typography()
private val typography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = Manrope),
    displayMedium = base.displayMedium.copy(fontFamily = Manrope),
    displaySmall = base.displaySmall.copy(fontFamily = Manrope),
    headlineLarge = base.headlineLarge.copy(fontFamily = Manrope),
    headlineMedium = base.headlineMedium.copy(fontFamily = Manrope),
    headlineSmall = base.headlineSmall.copy(fontFamily = Manrope),
    titleLarge = base.titleLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 22.sp),
    titleMedium = base.titleMedium.copy(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
    titleSmall = base.titleSmall.copy(fontFamily = Manrope),
    bodyLarge = base.bodyLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
    bodyMedium = base.bodyMedium.copy(fontFamily = Manrope, fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
    bodySmall = base.bodySmall.copy(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
    labelLarge = base.labelLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(fontFamily = Manrope),
    labelSmall = base.labelSmall.copy(fontFamily = Manrope),
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun GorillaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes) {
        CompositionLocalProvider(LocalContentColor provides Ink, content = content)
    }
}

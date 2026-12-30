package com.gorilla.timer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Radius of ordinary cards. */
val CardShape = RoundedCornerShape(20.dp)

/** Radius of the main card and of dialogs. */
val HeroShape = RoundedCornerShape(28.dp)

/**
 * The ground of every screen: a teal to black gradient and a soft light in its upper half.
 * [glow] is lower on screens full of small text, which must stay readable over it.
 */
fun Modifier.backdrop(glow: Float = 0.4f): Modifier = drawWithCache {
    val ground = Brush.verticalGradient(0f to BgTop, 0.45f to BgMid, 1f to BgBottom)
    val light = Brush.radialGradient(
        0f to BgGlow.copy(alpha = glow), 1f to BgGlow.copy(alpha = 0f),
        center = Offset(size.width / 2, size.height * 0.28f),
        radius = (size.minDimension * 0.74f).coerceAtLeast(1f),
    )
    onDrawBehind {
        drawRect(ground)
        drawRect(light)
    }
}

/** The hairline of a glass card, brighter along its top edge. */
private val GlassLine = Brush.verticalGradient(listOf(GlassEdge, GlassBorder), startY = 0f, endY = 48f)

/** A frosted card. The [hero] one holds what the screen is about, one per screen, with a light inside. */
fun Modifier.glass(shape: Shape = CardShape, hero: Boolean = false, fill: Color = if (hero) Glass2 else Glass1): Modifier =
    clip(shape)
        .background(fill)
        .then(
            if (!hero) Modifier else Modifier.drawWithCache {
                val light = Brush.radialGradient(
                    0f to HeroGlow, 1f to HeroGlow.copy(alpha = 0f),
                    center = Offset(size.width / 2, size.height * 0.45f),
                    radius = (size.maxDimension * 0.5f).coerceAtLeast(1f),
                )
                onDrawBehind { drawRect(light) }
            },
        )
        .border(1.dp, GlassLine, shape)

/** A glass card whose children are rows, split by hairlines. Rows bring their own padding. */
@Composable
fun GlassRows(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var lines by remember { mutableStateOf(emptyList<Int>()) }
    Layout(
        content = content,
        modifier = modifier.fillMaxWidth().glass().drawBehind {
            lines.forEach { y -> drawLine(GlassBorder, Offset(0f, y.toFloat()), Offset(size.width, y.toFloat()), 1.dp.toPx()) }
        },
    ) { measurables, constraints ->
        val rows = measurables.map { it.measure(Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)) }
        // What is folded away takes no room, and no line.
        val tops = rows.runningFold(0) { y, row -> y + row.height }
        lines = rows.indices.filter { rows[it].height > 0 && tops[it] > 0 }.map { tops[it] }
        layout(constraints.maxWidth, tops.last()) {
            rows.forEachIndexed { i, row -> row.place(0, tops[i]) }
        }
    }
}

/** A small card with one figure: an icon and a label above, the value and its unit below. */
@Composable
fun StatCard(icon: ImageVector, label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    Column(modifier.glass().padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = InkMuted, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // A value without a separate unit, such as "0:45", may be long.
            val style = if (value.length > 6) ValueStyle.copy(fontSize = 20.sp) else ValueStyle
            Text(value, style = style, color = Ink, maxLines = 2, modifier = Modifier.alignByBaseline())
            if (unit.isNotEmpty()) Text(unit, style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.alignByBaseline())
        }
    }
}

/** One segment per set or round: those done, the current one outlined, those to come. */
@Composable
fun SetTrack(total: Int, done: Int, modifier: Modifier = Modifier, color: Color = Lime, currentLit: Boolean = true) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(total) { i ->
            Box(
                Modifier.weight(1f).height(6.dp).clip(CircleShape).then(
                    when {
                        i < done -> Modifier.background(color)
                        i == done && currentLit -> Modifier.border(1.5.dp, Mint, CircleShape)
                        else -> Modifier.background(Track)
                    },
                ),
            )
        }
    }
}

/** A thin bar, filled up to [progress]. */
@Composable
fun ThinBar(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(6.dp).clip(CircleShape).drawBehind {
            drawRect(Track)
            drawRoundRect(
                Lime, size = size.copy(width = size.width * progress.coerceIn(0f, 1f)),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
            )
        },
    )
}

/** Says the phase in a word, with its colour as a dot. */
@Composable
fun PhasePill(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(CircleShape).background(BgBottom).border(1.dp, LineStrong, CircleShape).height(30.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.size(8.dp))
        Text(text.uppercase(), style = LabelStyle, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

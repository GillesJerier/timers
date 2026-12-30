package com.gorilla.timer.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sign

/** Degrees of rotation for one notch: 24 notches per full turn. */
private const val NOTCH_DEGREES = 15f

/** Marks drawn on the ring, every third one longer. */
private const val MARKS = 36

/** Share of the wheel's radius taken by the centre button. */
private const val HOLE = 0.42f

/**
 * An iPod-style click wheel. Turning a finger clockwise around the ring calls [onMore] once per
 * notch, anticlockwise calls [onLess], each with a haptic tick. A tap on the left or right side
 * of the ring steps once; a tap in the centre calls [onCenter].
 */
@Composable
fun ClickWheel(
    onLess: () -> Boolean,
    onMore: () -> Boolean,
    onCenter: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 220.dp,
    centerLabel: String = "OK",
) {
    val view = LocalView.current
    val less by rememberUpdatedState(onLess)
    val more by rememberUpdatedState(onMore)
    val confirm by rememberUpdatedState(onCenter)
    var spin by remember { mutableFloatStateOf(0f) } // turns the notch marks with the finger

    fun tick(changed: Boolean) {
        if (changed) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    Box(
        modifier
            .size(diameter)
            .semantics { contentDescription = "Click wheel: turn clockwise to increase, anticlockwise to decrease" }
            .pointerInput(Unit) {
                var last = 0f
                var acc = 0f
                var active = false
                detectDragGestures(
                    onDragStart = { p ->
                        active = onRing(p, size)
                        last = angleOf(p, size)
                        acc = 0f
                    },
                    onDrag = { change, _ ->
                        if (active) {
                            change.consume()
                            val a = angleOf(change.position, size)
                            var d = a - last
                            if (d > 180f) d -= 360f else if (d < -180f) d += 360f
                            last = a
                            acc += d
                            spin += d
                            while (abs(acc) >= NOTCH_DEGREES) {
                                val dir = sign(acc)
                                acc -= NOTCH_DEGREES * dir
                                tick(if (dir > 0) more() else less())
                            }
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures { p ->
                    when {
                        inHole(p, size) -> confirm()
                        !onRing(p, size) -> Unit
                        p.x < size.width / 2f -> tick(less())
                        else -> tick(more())
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(Glass1, radius = r)
            drawCircle(Glass1, radius = r)
            drawCircle(GlassBorder, radius = r - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
            // Notch marks on the ring, turning with the finger.
            rotate(spin) {
                val outer = r * 0.93f
                for (i in 0 until MARKS) {
                    rotate(i * 360f / MARKS) {
                        drawLine(
                            color = if (i == 0) Lime else TickOff,
                            start = Offset(center.x, center.y - outer),
                            end = Offset(center.x, center.y - outer + (if (i % 3 == 0) 12 else 7).dp.toPx()),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
            drawCircle(Lime, radius = r * HOLE)
        }
        val labelStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 26.sp)
        val band = diameter * ((1f - HOLE) / 2f)
        Box(Modifier.align(Alignment.CenterStart).size(band), contentAlignment = Alignment.Center) {
            Text("−", style = labelStyle, color = Ink)
        }
        Box(Modifier.align(Alignment.CenterEnd).size(band), contentAlignment = Alignment.Center) {
            Text("+", style = labelStyle, color = Ink)
        }
        Text(centerLabel, style = ButtonLabelStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = OnLime)
    }
}

private fun angleOf(p: Offset, size: IntSize): Float =
    Math.toDegrees(atan2((p.y - size.height / 2f).toDouble(), (p.x - size.width / 2f).toDouble())).toFloat()

private fun distance(p: Offset, size: IntSize): Float =
    hypot(p.x - size.width / 2f, p.y - size.height / 2f)

private fun inHole(p: Offset, size: IntSize): Boolean =
    distance(p, size) <= size.width / 2f * HOLE

private fun onRing(p: Offset, size: IntSize): Boolean {
    val d = distance(p, size)
    // A little slack outside the ring so the finger can wander while turning.
    return d > size.width / 2f * HOLE && d <= size.width / 2f * 1.15f
}

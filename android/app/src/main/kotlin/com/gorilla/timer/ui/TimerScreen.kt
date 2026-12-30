package com.gorilla.timer.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gorilla.timer.core.LoggedSet
import com.gorilla.timer.core.SegmentKind
import com.gorilla.timer.core.describe
import com.gorilla.timer.core.formatClock
import com.gorilla.timer.core.logsSet
import com.gorilla.timer.data.Settings
import com.gorilla.timer.data.TrainingLog
import com.gorilla.timer.timer.TimerController
import com.gorilla.timer.timer.TimerState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun TimerScreen(
    state: TimerState,
    settings: Settings,
    sets: List<LoggedSet>,
    log: TrainingLog,
    drafts: SetDrafts,
    onProgress: (String) -> Unit,
    onBack: () -> Unit,
    onDone: () -> Unit,
    onAgain: () -> Unit,
) {
    val snap = state.snapshot
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
    var confirmStop by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Ground)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        if (snap.finished) {
            Summary(state, sets, log, onDone = onDone, onAgain = onAgain)
        } else if (state.workout.logsSet(snap.segment)) {
            // Lifting: the values of the set matter, not the clock.
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
                TopRow(state.workout.name, onBack = onBack, onStop = { confirmStop = true })
                LogSet(state, state.workout.section!!, sets, log, drafts, onProgress, Modifier.weight(1f))
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val landscape = maxWidth > maxHeight
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    TopRow(state.workout.name, onBack = onBack, onStop = { confirmStop = true })
                    if (landscape) {
                        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                            RingArea(state, Modifier.weight(1.2f).fillMaxHeight())
                            Spacer(Modifier.width(24.dp))
                            Column(
                                Modifier.weight(1f).fillMaxHeight(),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                PartLine(state)
                                TotalLine(state)
                                Spacer(Modifier.height(16.dp))
                                Guide(state, Modifier.weight(1f, fill = false))
                                JustLogged(state, sets, log)
                                Controls(state)
                            }
                        }
                    } else {
                        PartLine(state)
                        RingArea(state, Modifier.weight(1f).fillMaxWidth())
                        TotalLine(state)
                        Spacer(Modifier.height(16.dp))
                        // Long lists scroll, so that the clock keeps at least half of the screen.
                        Guide(state, Modifier.heightIn(max = this@BoxWithConstraints.maxHeight * 0.4f))
                        JustLogged(state, sets, log)
                        Controls(state)
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("Stop the workout?") },
            text = { Text("\"Stop\" ends it now and saves it to your history. \"Discard\" throws it away.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmStop = false
                    TimerController.finishNow()
                }) { Text("Stop") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        confirmStop = false
                        onDone()
                    }) { Text("Discard") }
                    TextButton(onClick = { confirmStop = false }) { Text("Cancel") }
                }
            },
        )
    }
}

/** During the rest, the set logged just before, to check or correct. */
@Composable
private fun JustLogged(state: TimerState, sets: List<LoggedSet>, log: TrainingLog) {
    val seg = state.snapshot.segment
    if (seg.kind == SegmentKind.REST && state.workout.section != null) LoggedRow(state, sets, log, seg.round, seg.step)
}

@Composable
private fun TopRow(title: String, onBack: () -> Unit, onStop: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(Glyphs.ChevronDown, "Back (the timer keeps running)", onBack, outlined = false)
        Text(
            title,
            color = Ink,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        RoundIconButton(Glyphs.Close, "Stop", onStop, outlined = false)
    }
}

/** "Part 1/2 · Tabata 20 s / 10 s × 8", only for workouts made of several parts. */
@Composable
private fun PartLine(state: TimerState) {
    val seg = state.snapshot.segment
    if (state.workout.blocks.size > 1 && seg.blockIndex >= 0) {
        Text(
            "Part ${seg.blockIndex + 1}/${state.workout.blocks.size} · ${state.workout.blocks[seg.blockIndex].describe()}",
            color = InkMuted,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

@Composable
private fun TotalLine(state: TimerState) {
    val snap = state.snapshot
    val total = snap.totalDurationMs
    Text(
        if (total != null) "Total ${formatClock(snap.totalElapsedMs)} / ${formatClock(total)}"
        else "Total ${formatClock(snap.totalElapsedMs)}",
        color = InkMuted,
        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** The ring, as large as the space allows, with the phase, clock and rounds inside. */
@Composable
private fun RingArea(state: TimerState, modifier: Modifier) {
    val snap = state.snapshot
    val seg = snap.segment
    val colors = ringColors(seg.kind, snap.paused)
    val anim = tween<Color>(300)
    val tail by animateColorAsState(colors.tail, anim, label = "tail")
    val middle by animateColorAsState(colors.middle, anim, label = "middle")
    val head by animateColorAsState(colors.head, anim, label = "head")
    val label by animateColorAsState(colors.label, anim, label = "label")

    val phase = when {
        snap.paused -> "PAUSED · TAP TO RESUME"
        seg.kind == SegmentKind.PREPARE -> "GET READY"
        seg.isOpenSet && seg.totalRounds > 1 -> "${seg.label} ${seg.round} / ${seg.totalRounds}".uppercase()
        else -> seg.label.uppercase()
    }
    val icon = when {
        snap.paused -> Glyphs.Play
        else -> when (seg.kind) {
            SegmentKind.PREPARE -> Glyphs.Stopwatch
        SegmentKind.WORK -> Glyphs.Kettlebell
            SegmentKind.REST -> Glyphs.Wind
        }
    }
    val clock = formatClock(snap.displayMs, roundUp = !seg.countsUp && snap.remainingInSegmentMs != null)
    val target = seg.targetRounds
    val roundText = if (target > 1) null else if (seg.totalRounds > 1) "ROUND ${seg.round} / ${seg.totalRounds}" else null
    val counted = if (seg.tracksRounds && seg.kind == SegmentKind.WORK) state.roundsInCurrentBlock else null
    val countedText = if (target > 1) "ROUND ${(state.roundsInCurrentBlock + 1).coerceAtMost(target)} / $target" else if (seg.openRounds) "ROUND ${seg.round}" else counted?.let { "$it ROUND${if (it == 1) "" else "S"}" }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val diameter: Dp = min(maxWidth.value, maxHeight.value).dp
        val haptics = LocalHapticFeedback.current
        Box(
            Modifier
                .size(diameter)
                .clip(CircleShape)
                // The whole ring is the pause button: one tap pauses, the next resumes.
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (snap.paused) "Resume" else "Pause",
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    TimerController.togglePause()
                }
                .semantics { contentDescription = listOfNotNull(phase, clock, roundText, countedText).joinToString(", ") },
            contentAlignment = Alignment.Center,
        ) {
            ProgressRing(snap.segmentProgress, tail, middle, head, Modifier.fillMaxSize())
            RingContent(
                diameter = diameter,
                icon = icon,
                clock = clock,
                phase = if (roundText != null && seg.totalRounds > 12 && !seg.isOpenSet) "$phase · ${seg.round}/${seg.totalRounds}" else phase,
                labelColor = label,
                dimmed = snap.paused,
                totalRounds = if (target > 1) target else seg.totalRounds,
                round = if (target > 1) state.roundsInCurrentBlock + 1 else seg.round,
                currentLit = seg.kind == SegmentKind.WORK,
                countedText = countedText,
            )
        }
    }
}

@Composable
private fun RingContent(
    diameter: Dp,
    icon: ImageVector,
    clock: String,
    phase: String,
    labelColor: Color,
    dimmed: Boolean,
    totalRounds: Int,
    round: Int,
    currentLit: Boolean,
    countedText: String?,
) {
    val density = LocalDensity.current
    // Inside the ring (24dp of ring and hairline on each side), the digits take ~86% of the width.
    // Manrope's tabular digits are about 0.56 em wide; the colon is narrower.
    val inner = diameter.value - 48f
    val byWidth = inner * 0.86f / (clock.length * 0.56f)
    val clockSize = with(density) { min(byWidth, diameter.value * 0.3f).dp.toSp() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = Ink, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(10.dp))
        Text(
            clock,
            style = ClockStyle.copy(fontSize = clockSize),
            color = Ink,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.alpha(if (dimmed) 0.55f else 1f),
        )
        Spacer(Modifier.height(12.dp))
        if (totalRounds in 2..12) {
            // During WORK the current round is lit in ink; during REST it already counts as done.
            val done = (if (currentLit) round - 1 else round).coerceIn(0, totalRounds)
            RoundDots(total = totalRounds, done = done, color = labelColor, currentLit = currentLit)
            Spacer(Modifier.height(10.dp))
        }
        Text(phase, style = PhaseLabelStyle, color = labelColor, maxLines = 1)
        if (countedText != null) {
            // Rounds counted with the "+" button (AMRAP, For Time), or the current Death by round.
            Spacer(Modifier.height(8.dp))
            Text(countedText, style = PhaseLabelStyle.copy(fontSize = 18.sp), color = Ink, maxLines = 1)
        }
    }
}

/**
 * The ring: a faint hairline outside, the grey track, and the lit arc from 12 o'clock with a
 * bright, glowing head. A segment with no end (For Time without cap) shows the track only.
 */
@Composable
fun ProgressRing(progress: Float?, tail: Color, middle: Color, head: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 10.dp.toPx()
        val gap = 14.dp.toPx()
        val c = center
        val outer = size.minDimension / 2f
        drawCircle(LineFaint, radius = outer - 0.5.dp.toPx(), center = c, style = Stroke(1.dp.toPx()))
        val r = outer - gap - stroke / 2f
        drawCircle(RingTrack, radius = r, center = c, style = Stroke(stroke))
        val p = progress?.coerceIn(0f, 0.999f) ?: return@Canvas
        if (p <= 0f) return@Canvas
        rotate(-90f, pivot = c) {
            val brush = Brush.sweepGradient(
                0f to RingTrack,
                (p * 0.35f) to tail,
                (p * 0.85f) to middle,
                p to head,
                1f to RingTrack,
                center = c,
            )
            drawArc(
                brush = brush,
                startAngle = 0f,
                sweepAngle = 360f * p,
                useCenter = false,
                topLeft = Offset(c.x - r, c.y - r),
                size = Size(2 * r, 2 * r),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            val a = 2.0 * PI * p
            val hx = c.x + r * cos(a).toFloat()
            val hy = c.y + r * sin(a).toFloat()
            val h = Offset(hx, hy)
            // A soft glow made of two translucent discs, then the bright head.
            drawCircle(head.copy(alpha = 0.18f), radius = stroke * 1.8f, center = h)
            drawCircle(middle.copy(alpha = 0.30f), radius = stroke * 1.1f, center = h)
            drawCircle(head, radius = stroke * 0.55f, center = h)
        }
    }
}

@Composable
private fun Controls(state: TimerState) {
    val snap = state.snapshot
    val seg = snap.segment
    val tracking = seg.tracksRounds && seg.kind == SegmentKind.WORK
    val haptics = LocalHapticFeedback.current
    if (SessionControls(state)) return
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        // Round counter on the left ("+" then undo), Skip / Finish on the right.
        if (tracking) {
            RoundCounterButton(enabled = !snap.paused) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                TimerController.addRound()
            }
            Spacer(Modifier.width(12.dp))
            RoundIconButton(
                Glyphs.Minus,
                "Undo round",
                onClick = { TimerController.removeRound() },
                enabled = state.roundsInCurrentBlock > 0,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        // Pause / resume is a tap on the ring itself; say so while the get-ready countdown runs.
        Text(
            if (seg.kind == SegmentKind.PREPARE && !snap.paused) "Tap the timer to pause" else "",
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 24.dp),
        )
        val isFinish = (seg.countsUp || seg.openRounds) && seg.kind == SegmentKind.WORK
        RoundIconButton(
            if (isFinish) Glyphs.Flag else Glyphs.Skip,
            if (isFinish) "Finish" else "Skip",
            onClick = { TimerController.endSegment() },
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/** The round counter: a big "+" in a ring, labelled underneath. The count shows inside the timer. */
@Composable
private fun RoundCounterButton(enabled: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .border(1.dp, LineStrong, CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Add a round", onClick = onClick)
                .alpha(if (enabled) 1f else 0.4f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Glyphs.Plus, contentDescription = "Round counter", tint = GorillaOrange, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text("Round counter", style = MaterialTheme.typography.bodySmall, color = Ink)
    }
}

@Composable
private fun Summary(state: TimerState, sets: List<LoggedSet>, log: TrainingLog, onDone: () -> Unit, onAgain: () -> Unit) {
    val snap = state.snapshot
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Text("DONE!", color = Ink, style = ClockStyle.copy(fontSize = 48.sp, fontWeight = FontWeight.ExtraBold))
        Spacer(Modifier.height(6.dp))
        Text(state.workout.name, color = InkMuted, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(28.dp))
        Text(formatClock(snap.totalElapsedMs), color = Ink, style = ClockStyle.copy(fontSize = 64.sp))
        Text("TOTAL TIME", style = PhaseLabelStyle, color = GorillaOrange, modifier = Modifier.padding(top = 8.dp))
        state.openRoundsDone.toSortedMap().forEach { (blockIndex, rounds) ->
            Spacer(Modifier.height(28.dp))
            Text("$rounds full round${if (rounds == 1) "" else "s"}", color = Ink, style = MaterialTheme.typography.titleLarge)
            Text(
                state.workout.blocks.getOrNull(blockIndex)?.describe() ?: "",
                color = InkMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        val logged = sets.filter { it.key.section == state.workout.section }.map { it.key.round to it.key.step }.distinct().sortedWith(compareBy({ it.first }, { it.second }))
        if (state.workout.blocks.size == 1 && logged.isNotEmpty()) {
            Spacer(Modifier.height(28.dp))
            logged.forEach { (round, step) -> LoggedRow(state, sets, log, round, step) }
        }
        state.setTimes.toSortedMap().forEach { (_, times) ->
            Spacer(Modifier.height(28.dp))
            times.forEachIndexed { i, t ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Set ${i + 1}", color = Ink, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(formatClock(t), color = Ink, style = ClockStyle.copy(fontSize = 20.sp))
                }
            }
        }
        state.roundSplits.toSortedMap().forEach { (blockIndex, splits) ->
            Spacer(Modifier.height(28.dp))
            val title = state.workout.blocks.getOrNull(blockIndex)?.describe() ?: ""
            Text(
                "${splits.size} round${if (splits.size == 1) "" else "s"}" + if (state.workout.blocks.size > 1) " · $title" else "",
                color = Ink,
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(8.dp))
            var previous = 0L
            splits.forEachIndexed { i, t ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Round ${i + 1}", color = Ink, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(formatClock(t), color = Ink, style = ClockStyle.copy(fontSize = 20.sp))
                    Text(
                        "  +${formatClock(t - previous)}",
                        color = InkMuted,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    )
                }
                previous = t
            }
        }
        Spacer(Modifier.height(36.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onAgain, modifier = Modifier.weight(1f).height(56.dp)) {
                Icon(Glyphs.Replay, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text("AGAIN", style = ButtonLabelStyle)
            }
            PillButton("Done", onClick = onDone, style = PillStyle.Brand, modifier = Modifier.weight(1f))
        }
    }
}

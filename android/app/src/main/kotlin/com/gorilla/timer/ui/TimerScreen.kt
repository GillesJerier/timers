package com.gorilla.timer.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.clickable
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
                                Guide(state, Modifier.weight(1f, fill = false).padding(bottom = 12.dp))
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
                        Guide(state, Modifier.heightIn(max = this@BoxWithConstraints.maxHeight * 0.4f).padding(bottom = 12.dp))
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
                    }) { Text("Discard", color = Danger) }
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
    val section = state.workout.section ?: return
    if (seg.kind != SegmentKind.REST || sets.none { it.key.section == section && it.key.round == seg.round && it.key.step == seg.step }) return
    GlassRows(Modifier.padding(bottom = 12.dp)) { LoggedRow(state, sets, log, seg.round, seg.step) }
}

@Composable
private fun TopRow(title: String, onBack: () -> Unit, onStop: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(Glyphs.ChevronDown, "Back (the timer keeps running)", onBack)
        Text(
            title,
            color = Ink,
            style = BarTitleStyle,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        RoundIconButton(Glyphs.Close, "Stop", onStop)
    }
}

/** "Part 1/2 · Tabata 20 s / 10 s × 8", only for workouts made of several parts. */
@Composable
private fun PartLine(state: TimerState) {
    val seg = state.snapshot.segment
    if (state.workout.blocks.size > 1 && seg.blockIndex >= 0) {
        Text(
            "Part ${seg.blockIndex + 1}/${state.workout.blocks.size} · ${state.workout.blocks[seg.blockIndex].describe()}",
            color = InkSoft,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

/** Where the whole timer is: its time, and a bar when its end is known. */
@Composable
private fun TotalLine(state: TimerState) {
    val snap = state.snapshot
    val total = snap.totalDurationMs
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(
                formatClock(snap.totalElapsedMs), color = Ink,
                style = ValueStyle.copy(fontSize = 22.sp, lineHeight = 28.sp), modifier = Modifier.alignByBaseline(),
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (total != null) "Total ${formatClock(total)}" else "Total",
                color = InkMuted, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), modifier = Modifier.alignByBaseline(),
            )
        }
        if (total != null) ThinBar(if (total > 0) snap.totalElapsedMs.toFloat() / total else 0f, Modifier.padding(top = 8.dp))
    }
}

/** Share of the gauge's height above its open bottom, where the pill sits. */
private const val ARC = 0.88f

/** The main card: the gauge, as large as the space allows, the phase under it, then the rounds. */
@Composable
private fun RingArea(state: TimerState, modifier: Modifier) {
    val snap = state.snapshot
    val seg = snap.segment
    val colors = phaseColors(seg.kind, snap.paused)
    val anim = tween<Color>(300)
    val base by animateColorAsState(colors.base, anim, label = "base")
    val head by animateColorAsState(colors.head, anim, label = "head")

    val clock = formatClock(snap.displayMs, roundUp = !seg.countsUp && snap.remainingInSegmentMs != null)
    val target = seg.targetRounds
    val rounds = if (target > 1) target else seg.totalRounds
    val round = if (target > 1) (state.roundsInCurrentBlock + 1).coerceAtMost(target) else seg.round
    val phase = when {
        snap.paused -> "Paused · tap to resume"
        seg.kind == SegmentKind.PREPARE -> "Get ready"
        rounds > 1 && target <= 1 -> "${seg.label} · $round / $rounds"
        else -> seg.label
    }
    // Rounds counted by hand (AMRAP, For Time, conditioning), or the current one of a Death by.
    val counted = when {
        target > 1 -> "Round $round / $target"
        seg.openRounds -> "Round ${seg.round}"
        seg.tracksRounds && seg.kind == SegmentKind.WORK -> state.roundsInCurrentBlock.let { "$it round${if (it == 1) "" else "s"}" }
        else -> null
    }
    val length = seg.durationMs?.let { "of ${formatClock(it)}" }
    val above = if (seg.countsUp || snap.remainingInSegmentMs == null) "Time" else "Time left"

    BoxWithConstraints(modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        val track = rounds in 2..12
        val besides = 30.dp + 32.dp + if (track) 18.dp else 0.dp
        val diameter = min((maxWidth - 32.dp).value, (maxHeight - besides).value / ARC).coerceAtLeast(96f).dp
        val haptics = LocalHapticFeedback.current
        Column(Modifier.fillMaxWidth().glass(HeroShape, hero = true).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(width = diameter, height = diameter * ARC)
                    // The whole gauge is a pause button: one tap pauses, the next resumes.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = if (snap.paused) "Resume" else "Pause",
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        TimerController.togglePause()
                    }
                    .semantics { contentDescription = listOfNotNull(phase, clock, counted).joinToString(", ") },
                contentAlignment = Alignment.TopCenter,
            ) {
                TickGauge(snap.segmentProgress, base, head, Modifier.fillMaxSize(), glowing = !snap.paused)
                Column(
                    Modifier.offset(y = diameter * 0.5f).layout { measurable, constraints ->
                        // Centred on the middle of the gauge, whatever its lines.
                        val p = measurable.measure(constraints)
                        layout(p.width, 0) { p.place(0, -p.height / 2) }
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(above.uppercase(), style = LabelStyle, color = InkSoft, maxLines = 1)
                    Text(
                        clock,
                        style = ClockStyle.copy(fontSize = clockSize(clock, diameter)),
                        color = Mint,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(vertical = diameter * 0.03f).alpha(if (snap.paused) 0.5f else 1f),
                    )
                    if (counted != null) {
                        Text(counted, style = ValueStyle.copy(fontSize = 20.sp, lineHeight = 24.sp), color = Ink, maxLines = 1)
                    } else {
                        Text(length.orEmpty().uppercase(), style = LabelStyle, color = InkSoft, maxLines = 1)
                    }
                }
            }
            PhasePill(phase, base)
            if (track) {
                // During the work the current round is outlined; during the rest it already counts as done.
                val working = seg.kind == SegmentKind.WORK
                val done = if (target > 1) state.roundsInCurrentBlock else if (seg.kind == SegmentKind.REST) round else round - 1
                SetTrack(rounds, done.coerceIn(0, rounds), Modifier.padding(top = 12.dp).widthIn(max = 260.dp), currentLit = working)
            }
        }
    }
}

/** The digits fill the inside of the gauge: tabular ones are 0.7 em wide, the colon 0.34. */
@Composable
private fun clockSize(clock: String, diameter: Dp): TextUnit {
    val width = clock.sumOf { if (it.isDigit()) 0.7 else 0.34 }.toFloat()
    return with(LocalDensity.current) { min(diameter.value * 0.74f / width, diameter.value * 0.26f).dp.toSp() }
}

private const val TICKS = 60

/**
 * The timer: ticks on three quarters of a circle that light up as the phase runs, from its colour
 * to a brighter head. A phase with no end (For Time without cap) lights none.
 */
@Composable
fun TickGauge(progress: Float?, base: Color, head: Color, modifier: Modifier = Modifier, glowing: Boolean = true) {
    Canvas(modifier) {
        // Drawn for a gauge of 240, the circle being cut below its opening.
        val unit = size.width / 240f
        val c = Offset(size.width / 2, size.width / 2)
        fun tick(i: Int, inner: Float, outer: Float, color: Color, width: Float) {
            val a = Math.toRadians(135.0 + 270.0 * i / TICKS)
            val dx = cos(a).toFloat()
            val dy = sin(a).toFloat()
            drawLine(color, Offset(c.x + dx * inner * unit, c.y + dy * inner * unit), Offset(c.x + dx * outer * unit, c.y + dy * outer * unit), width * unit, StrokeCap.Round)
        }
        val lit = progress?.let { (it.coerceIn(0f, 1f) * TICKS).toInt() } ?: -1
        for (i in 0..TICKS) {
            val outer = if (i % 5 == 0) 116f else 112f
            when {
                i > lit -> tick(i, 100f, outer, TickOff, 2f)
                i < lit -> tick(i, 100f, outer, lerp(base, head, i.toFloat() / lit), 2.2f)
                else -> {
                    if (glowing) {
                        tick(i, 96f, 119f, base.copy(alpha = 0.18f), 13f)
                        tick(i, 96f, 119f, base.copy(alpha = 0.30f), 8f)
                    }
                    tick(i, 96f, 119f, head, 3.2f)
                }
            }
        }
    }
}

/** Pauses and resumes, like a tap on the gauge. Lime, unless the lime button is the one beside it. */
@Composable
internal fun PauseButton(state: TimerState, primary: Boolean) {
    val haptics = LocalHapticFeedback.current
    val paused = state.snapshot.paused
    RoundButton(
        if (paused) Glyphs.Play else Glyphs.Pause, if (paused) "Resume" else "Pause",
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            TimerController.togglePause()
        },
        primary = primary, glowing = primary && !paused,
    )
}

@Composable
private fun Controls(state: TimerState) {
    val snap = state.snapshot
    val seg = snap.segment
    val tracking = seg.tracksRounds && seg.kind == SegmentKind.WORK
    val haptics = LocalHapticFeedback.current
    if (SessionControls(state)) return
    val isFinish = (seg.countsUp || seg.openRounds) && seg.kind == SegmentKind.WORK
    val icon = if (isFinish) Glyphs.Flag else Glyphs.Skip
    val label = if (isFinish) "Finish" else "Skip"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (tracking) {
            // The round counter is the button hit out of breath: the largest one, on the left.
            RoundCounterButton(enabled = !snap.paused, Modifier.weight(1f)) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                TimerController.addRound()
            }
            RoundIconButton(
                Glyphs.Minus,
                "Undo round",
                onClick = { TimerController.removeRound() },
                enabled = state.roundsInCurrentBlock > 0,
                style = IconStyle.Outlined,
            )
            PauseButton(state, primary = false)
            RoundIconButton(icon, label, onClick = { TimerController.endSegment() }, style = IconStyle.Outlined)
        } else {
            PauseButton(state, primary = true)
            PillButton(label, onClick = { TimerController.endSegment() }, icon = icon, modifier = Modifier.weight(1f))
        }
    }
}

/** The round counter: one more round at each tap. The count shows inside the gauge. */
@Composable
private fun RoundCounterButton(enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    PillButton(onClick = onClick, modifier = modifier, style = PillStyle.Primary, enabled = enabled, height = 72.dp, contentPadding = PaddingValues(horizontal = 12.dp)) {
        Icon(Glyphs.Plus, contentDescription = null, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(6.dp))
        Text("Round", style = ButtonLabelStyle.copy(fontSize = 18.sp), maxLines = 1)
    }
}

@Composable
private fun Summary(state: TimerState, sets: List<LoggedSet>, log: TrainingLog, onDone: () -> Unit, onAgain: () -> Unit) {
    val snap = state.snapshot
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.padding(top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Done!", color = Ink, style = BigTitleStyle.copy(fontSize = 34.sp, lineHeight = 40.sp))
            Text(state.workout.name, color = InkSoft, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        TotalCard(snap.totalElapsedMs)
        state.openRoundsDone.toSortedMap().forEach { (blockIndex, rounds) ->
            Column(Modifier.fillMaxWidth().glass().padding(16.dp)) {
                Text("$rounds full round${if (rounds == 1) "" else "s"}", color = Ink, style = MaterialTheme.typography.titleLarge)
                Text(
                    state.workout.blocks.getOrNull(blockIndex)?.describe() ?: "",
                    color = InkMuted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        val logged = sets.filter { it.key.section == state.workout.section }.map { it.key.round to it.key.step }.distinct().sortedWith(compareBy({ it.first }, { it.second }))
        if (state.workout.blocks.size == 1 && logged.isNotEmpty()) {
            GlassRows { logged.forEach { (round, step) -> LoggedRow(state, sets, log, round, step) } }
        }
        state.setTimes.toSortedMap().forEach { (_, times) ->
            GlassRows {
                times.forEachIndexed { i, t ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Set ${i + 1}", color = Ink, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(formatClock(t), color = Ink, style = ValueStyle.copy(fontSize = 20.sp, lineHeight = 24.sp))
                    }
                }
            }
        }
        state.roundSplits.toSortedMap().forEach { (blockIndex, splits) ->
            val title = state.workout.blocks.getOrNull(blockIndex)?.describe() ?: ""
            Text(
                "${splits.size} round${if (splits.size == 1) "" else "s"}" + if (state.workout.blocks.size > 1) " · $title" else "",
                color = Ink,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
            if (splits.isNotEmpty()) GlassRows {
                splits.forEachIndexed { i, t ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Round ${i + 1}", color = Ink, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(formatClock(t), color = Ink, style = ValueStyle.copy(fontSize = 20.sp, lineHeight = 24.sp))
                        Text(
                            "  +${formatClock(t - if (i == 0) 0L else splits[i - 1])}",
                            color = InkMuted,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            PillButton("Again", onClick = onAgain, icon = Glyphs.Replay, modifier = Modifier.weight(1f))
            PillButton("Done", onClick = onDone, style = PillStyle.Primary, modifier = Modifier.weight(1f))
        }
    }
}

/** The time of a finished timer or session, in the main card. */
@Composable
internal fun TotalCard(ms: Long) {
    Column(
        Modifier.fillMaxWidth().glass(HeroShape, hero = true).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("TOTAL TIME", style = LabelStyle, color = InkSoft)
        val clock = formatClock(ms)
        Text(clock, color = Mint, style = ClockStyle.copy(fontSize = if (clock.length > 5) 44.sp else 56.sp), maxLines = 1)
    }
}

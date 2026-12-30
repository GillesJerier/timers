package com.gorilla.timer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gorilla.timer.core.Block
import com.gorilla.timer.core.GuideLine
import com.gorilla.timer.core.SegmentKind
import com.gorilla.timer.core.formatClock
import com.gorilla.timer.core.guideFor
import com.gorilla.timer.timer.TimerController
import com.gorilla.timer.timer.TimerState

/** What to do now, or what comes after the rest. Nothing for a timer started by hand. */
@Composable
fun Guide(state: TimerState, modifier: Modifier = Modifier) {
    val seg = state.snapshot.segment
    val next = state.nextWork
    val working = seg.kind == SegmentKind.WORK
    val shown = if (working) seg else next ?: return
    val counted = if (working) state.roundsInCurrentBlock else 0
    val lines = state.workout.guideFor(shown, counted)
    if (lines.isEmpty()) return
    // While working, a line about what follows, when it comes without a rest and is different.
    val after = next?.takeIf { working && !seg.isOpenSet }?.let { state.workout.guideFor(it) }?.takeIf { it.isNotEmpty() && it != lines }
    val lastSet = state.setTimes[seg.blockIndex]?.takeIf { it.isNotEmpty() }

    Column(modifier.fillMaxWidth().glass().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        if (!working) {
            val round = if (shown.totalRounds > 1) " · ${shown.label} ${shown.round} / ${shown.totalRounds}" else ""
            Text("Next$round".uppercase(), style = LabelStyle, color = InkMuted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
        lines.forEach { GuideRow(it) }
        if (after != null) {
            Text(
                "Next: " + after.joinToString(", ") { listOf(it.amount, it.name).filter(String::isNotEmpty).joinToString(" ") },
                style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (lastSet != null) {
            Text(
                "Set ${lastSet.size} took ${formatClock(lastSet.last())}",
                style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun GuideRow(line: GuideLine) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (line.amount.isNotEmpty()) {
            Text(
                line.amount,
                style = ValueStyle.copy(fontSize = 26.sp, lineHeight = 30.sp), color = Ink, maxLines = 1,
                modifier = Modifier.widthIn(min = 52.dp),
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(line.name, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line.detail.isNotEmpty()) Text(line.detail, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
    }
}

internal const val DOUBLE_TAP_MS = 600L

/**
 * The buttons of a set, of the rest after it, and of a round known in advance: one big button for
 * what comes next. Returns false, drawing nothing, for the phases of the plain timers.
 */
@Composable
fun SessionControls(state: TimerState): Boolean {
    val seg = state.snapshot.segment
    val block = state.workout.blocks.getOrNull(seg.blockIndex)
    val haptics = LocalHapticFeedback.current
    // The next button takes the place of the one just tapped: a double tap must not count twice.
    val since = state.snapshot.elapsedInSegmentMs - if (seg.targetRounds > 1) state.roundSplits[seg.blockIndex]?.lastOrNull() ?: 0L else 0L
    fun tap(action: () -> Unit) {
        if (since < DOUBLE_TAP_MS && !state.snapshot.paused) return
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        action()
    }
    fun adjust(ms: Long) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        TimerController.adjustRest(ms)
    }
    when {
        seg.isOpenSet -> {
            val sets = block as? Block.Sets
            val rests = (sets?.restSeconds?.getOrNull(seg.step) ?: 0) > 0 && !(seg.round == seg.totalRounds && seg.step == sets?.restSeconds?.lastIndex)
            val last = state.nextWork == null
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PauseButton(state, primary = false)
                BigButton(
                    when {
                        last -> "Finish"
                        rests -> "${seg.label} done, rest".takeIf { sets?.restSeconds?.size == 1 } ?: "Done, rest"
                        else -> "Done"
                    },
                    Modifier.weight(1f),
                ) { tap { TimerController.endSegment() } }
            }
        }
        seg.kind == SegmentKind.REST && (block is Block.Sets || (block is Block.Rest && state.workout.section != null)) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PauseButton(state, primary = true)
                AdjustButton("−15") { adjust(-15_000) }
                PillButton(
                    "Skip rest", onClick = { tap { TimerController.endSegment() } }, icon = Glyphs.Skip,
                    modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp),
                )
                AdjustButton("+15") { adjust(15_000) }
            }
        seg.targetRounds > 1 && seg.kind == SegmentKind.WORK ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(Glyphs.Minus, "Undo round", { TimerController.removeRound() }, enabled = state.roundsInCurrentBlock > 0, style = IconStyle.Outlined)
                val last = state.roundsInCurrentBlock >= seg.targetRounds - 1
                BigButton(if (last) "Finish" else "Round done", Modifier.weight(1f)) { tap { TimerController.roundDone() } }
                PauseButton(state, primary = false)
            }
        else -> return false
    }
    return true
}

@Composable
private fun BigButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    PillButton(onClick = onClick, style = PillStyle.Primary, modifier = modifier.fillMaxWidth(), height = 64.dp) {
        Icon(Glyphs.Flag, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = ButtonLabelStyle, maxLines = 1)
    }
}

/** "−15" / "+15" seconds. */
@Composable
private fun AdjustButton(text: String, onClick: () -> Unit) {
    PillButton(onClick = onClick, modifier = Modifier.width(60.dp), contentPadding = PaddingValues(0.dp)) {
        Text(text, style = ButtonLabelStyle, maxLines = 1)
    }
}

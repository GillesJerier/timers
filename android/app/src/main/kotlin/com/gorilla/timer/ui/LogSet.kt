package com.gorilla.timer.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gorilla.timer.core.AmountUnit
import com.gorilla.timer.core.Block
import com.gorilla.timer.core.GuideLine
import com.gorilla.timer.core.LoadMeaning
import com.gorilla.timer.core.LoggedSet
import com.gorilla.timer.core.SectionRef
import com.gorilla.timer.core.Segment
import com.gorilla.timer.core.SetEntry
import com.gorilla.timer.core.SetKey
import com.gorilla.timer.core.formatClock
import com.gorilla.timer.core.guideFor
import com.gorilla.timer.core.kiloText
import com.gorilla.timer.core.lastSession
import com.gorilla.timer.core.loadMeaning
import com.gorilla.timer.core.prefill
import com.gorilla.timer.core.text
import com.gorilla.timer.data.TrainingLog
import com.gorilla.timer.timer.TimerController
import com.gorilla.timer.timer.TimerState

/** Values changed but not logged yet, kept while the user looks at another screen. */
typealias SetDrafts = SnapshotStateMap<SetKey, SetEntry>

/** The set under way: its values, already filled in, and one button to log it and start the rest. */
@Composable
fun LogSet(state: TimerState, section: SectionRef, sets: List<LoggedSet>, log: TrainingLog, drafts: SetDrafts, onProgress: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val seg = state.snapshot.segment
    val lines = state.workout.guideFor(seg)
    val block = state.workout.blocks[seg.blockIndex] as Block.Sets
    val rests = block.restSeconds[seg.step] > 0 && !(seg.round == seg.totalRounds && seg.step == block.restSeconds.lastIndex)
    // Time stands still while paused: the button must work all the same.
    val fresh = !state.snapshot.paused && state.snapshot.elapsedInSegmentMs < DOUBLE_TAP_MS

    fun next() {
        if (TimerController.state.value?.snapshot?.paused == true) TimerController.togglePause()
        TimerController.endSegment()
    }

    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (seg.totalRounds in 2..12) RoundDots(seg.totalRounds, seg.round - 1, GorillaOrange, Modifier.padding(top = 8.dp))
            Text("${seg.label} ${seg.round} / ${seg.totalRounds}".uppercase(), style = PhaseLabelStyle, color = Ink, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(16.dp))
            SetFields(section, seg.round, seg.step, lines, sets, drafts, onProgress)
            LoggedList(section, seg, sets)
            Spacer(Modifier.height(12.dp))
        }
        PillButton(
            when {
                rests -> "Log set, start rest"
                state.nextWork == null -> "Log set, finish"
                else -> "Log set"
            },
            onClick = {
                if (!fresh) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    log.saveStep(section, seg.round, seg.step, lines, sets, drafts) { context.notSaved() }
                    next()
                }
            },
            style = PillStyle.Brand, modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = { if (!fresh) next() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Go on without logging", color = InkMuted)
        }
    }
}

/** Saves every exercise of a step with the values shown. */
private fun TrainingLog.saveStep(section: SectionRef, round: Int, step: Int, lines: List<GuideLine>, sets: List<LoggedSet>, drafts: SetDrafts, onError: () -> Unit) {
    val now = System.currentTimeMillis()
    val done = lines.mapIndexedNotNull { move, line ->
        val target = line.target ?: return@mapIndexedNotNull null
        val key = SetKey(section, round, step, move)
        val before = sets.find { it.key == key }
        LoggedSet(key, line.name, drafts[key] ?: sets.prefill(key, line.name, target), target.unit, before?.loggedAtEpochMs ?: now)
    }
    save(done, onError)
    done.forEach { drafts.remove(it.key) }
}

private fun android.content.Context.notSaved() =
    Toast.makeText(this, "This set couldn't be saved. Is the storage full?", Toast.LENGTH_LONG).show()

@Composable
private fun SetFields(section: SectionRef, round: Int, step: Int, lines: List<GuideLine>, sets: List<LoggedSet>, drafts: SetDrafts, onProgress: ((String) -> Unit)? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        lines.forEachIndexed { move, line ->
            val target = line.target
            val key = SetKey(section, round, step, move)
            val proposed = remember(sets, key, line) { target?.let { sets.prefill(key, line.name, it) } }
            val entry = drafts[key] ?: proposed ?: SetEntry()
            val last = remember(sets, key, line) { sets.lastSession(line.name, section.date) }
            val shape = RoundedCornerShape(28.dp)
            Column(Modifier.fillMaxWidth().clip(shape).background(Surface1).border(1.dp, LineFaint, shape).padding(16.dp)) {
                Text(line.name, style = MaterialTheme.typography.titleLarge, color = Ink)
                val planned = when (target?.unit) {
                    AmountUnit.REPS -> "${line.amount} reps"
                    else -> line.amount
                }
                Text(listOf(planned, line.detail).filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = InkMuted)
                if (last.isNotEmpty()) {
                    Text(
                        "Last time: " + last.joinToString(", ") { it.entry.copy(rpe = null).text(it.unit) },
                        style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(top = 4.dp),
                    )
                    if (onProgress != null) {
                        TextButton(onClick = { onProgress(line.name) }, contentPadding = PaddingValues(0.dp)) { Text("See progress") }
                    }
                }
                if (target != null) {
                    Spacer(Modifier.height(8.dp))
                    ValueStepper(loadLabel(line.name), entry.loadKg, "kg", format = { "$it" }, step = 1) { drafts[key] = entry.copy(loadKg = it.takeIf { kg -> kg > 0 }) }
                    when (target.unit) {
                        AmountUnit.REPS -> ValueStepper("Reps", entry.amount, "reps", { "$it" }, 1) { drafts[key] = entry.copy(amount = it) }
                        AmountUnit.SECONDS -> ValueStepper("Time", entry.amount, "sec", { formatClock(it * 1000L) }, 5) { drafts[key] = entry.copy(amount = it) }
                        AmountUnit.METERS -> ValueStepper("Distance", entry.amount, "m", { "$it" }, 5) { drafts[key] = entry.copy(amount = it) }
                    }
                    if (target.rpe != null) {
                        Text("RPE", style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
                        SegmentedControl(
                            options = RPES.map { "$it" },
                            selected = RPES.indexOf(entry.rpe),
                            onSelect = { drafts[key] = entry.copy(rpe = RPES[it]) },
                            modifier = Modifier.fillMaxWidth(),
                            fill = true,
                        )
                    }
                }
            }
        }
    }
}

/** Says what to type, so that a load means the same thing in the log and once shared. */
internal fun loadLabel(exercise: String) = when (loadMeaning(exercise)) {
    LoadMeaning.TOTAL -> "Load"
    LoadMeaning.PER_DUMBBELL -> "Load per dumbbell"
    LoadMeaning.PER_KETTLEBELL -> "Load per kettlebell"
    LoadMeaning.ADDED -> "Added load"
}

private val RPES = listOf(6, 7, 8, 9, 10)

/** The sets of this step already done today. */
@Composable
private fun LoggedList(section: SectionRef, seg: Segment, sets: List<LoggedSet>) {
    val done = sets.filter { it.key.section == section && it.key.step == seg.step && it.key.round < seg.round }.groupBy { it.key.round }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
        done.forEach { (round, moves) ->
            Row(Modifier.heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${seg.label} $round", style = MaterialTheme.typography.bodyMedium, color = InkMuted, modifier = Modifier.width(84.dp))
                Text(moves.joinToString("  +  ") { it.entry.text(it.unit) }, style = MaterialTheme.typography.bodyMedium, color = Ink)
            }
        }
    }
}

/** What was just logged, shown during the rest and at the end; a tap corrects it. */
@Composable
fun LoggedRow(state: TimerState, sets: List<LoggedSet>, log: TrainingLog, round: Int, step: Int) {
    val section = state.workout.section ?: return
    val steps = state.workout.guide.firstOrNull()?.steps.orEmpty()
    val perRound = (state.workout.blocks.firstOrNull() as? Block.Sets)?.restSeconds?.size ?: return
    val lines = steps.getOrNull(((round - 1) * perRound + step) % steps.size.coerceAtLeast(1)) ?: return
    val unit = (state.workout.blocks.first() as Block.Sets).unit
    LoggedRow("$unit $round", section, round, step, lines, sets, log)
}

@Composable
fun LoggedRow(label: String, section: SectionRef, round: Int, step: Int, lines: List<GuideLine>, sets: List<LoggedSet>, log: TrainingLog) {
    val done = sets.filter { it.key.section == section && it.key.round == round && it.key.step == step }.sortedBy { it.key.move }
    if (done.isEmpty()) return
    var editing by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Edit") { editing = true }.padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            done.forEach {
                val name = if (done.size > 1) " · ${it.exercise}" else ""
                Text("$label$name · ${it.entry.text(it.unit)}", style = MaterialTheme.typography.bodyMedium, color = Ink)
            }
        }
        Text("Edit", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        Icon(Glyphs.ChevronRight, contentDescription = null, tint = InkMuted, modifier = Modifier.size(20.dp))
    }
    if (editing) EditSet(label, section, round, step, lines, sets, log) { editing = false }
}

@Composable
private fun EditSet(label: String, section: SectionRef, round: Int, step: Int, lines: List<GuideLine>, sets: List<LoggedSet>, log: TrainingLog, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val drafts = remember { mutableStateMapOf<SetKey, SetEntry>() }
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(36.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Ground).border(1.dp, LineStrong, shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(label, style = MaterialTheme.typography.titleLarge, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                SetFields(section, round, step, lines, sets, drafts)
            }
            PillButton("Save", onClick = {
                log.saveStep(section, round, step, lines, sets, drafts) { context.notSaved() }
                onDismiss()
            }, style = PillStyle.Brand, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = {
                    log.delete(SetKey(section, round, step)) { context.notSaved() }
                    onDismiss()
                }) { Text("Delete", color = PhaseWork) }
                TextButton(onClick = onDismiss) { Text("Cancel", color = InkMuted) }
            }
        }
    }
}

/** "Load   −  60 kg  +". A tap on the number opens the wheel; "–" until there is a value. */
@Composable
internal fun ValueStepper(
    label: String,
    value: Int?,
    unit: String,
    format: (Int) -> String,
    step: Int,
    /** Shown, and stepped from, while there is no value. */
    default: Double? = null,
    onChange: (Int) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    val shown = value ?: default?.toInt() ?: 0
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.weight(1f))
        StepSquare(Glyphs.Minus, "Less $label", 48.dp) { onChange((shown - step).coerceAtLeast(0)) }
        Column(
            Modifier.width(96.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Change $label") { editing = true }.padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value?.let(format) ?: default?.let { kiloText(it) } ?: "–", style = ClockStyle.copy(fontSize = 30.sp, lineHeight = 34.sp), color = Ink, maxLines = 1)
            Text(unit, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
        StepSquare(Glyphs.Plus, "More $label", 48.dp) { onChange(shown + step) }
    }
    if (editing) {
        StepperDialog(
            title = label,
            initial = shown,
            format = format,
            unit = unit,
            less = { (it - step).coerceAtLeast(0) },
            more = { (it + step).coerceAtMost(9999) },
            typeIn = { v, onTyped, onCancel -> NumberDialog(label, v, onDismiss = onCancel, onConfirm = onTyped) },
            onDismiss = { editing = false },
            onConfirm = {
                onChange(it)
                editing = false
            },
        )
    }
}

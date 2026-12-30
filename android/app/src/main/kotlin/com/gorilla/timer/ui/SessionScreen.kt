package com.gorilla.timer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gorilla.timer.core.Block
import com.gorilla.timer.core.LoggedSet
import com.gorilla.timer.core.ProgramDay
import com.gorilla.timer.core.ProgramSection
import com.gorilla.timer.core.ProgramWeek
import com.gorilla.timer.core.SectionContent
import com.gorilla.timer.core.SectionRef
import com.gorilla.timer.core.Workout
import com.gorilla.timer.core.describe
import com.gorilla.timer.core.minutes
import com.gorilla.timer.core.parse
import com.gorilla.timer.core.readableLines
import com.gorilla.timer.core.setProgress
import com.gorilla.timer.core.skippable
import com.gorilla.timer.core.summary
import com.gorilla.timer.core.timer
import com.gorilla.timer.core.timerChoices
import com.gorilla.timer.core.title
import com.gorilla.timer.data.HistoryEntry
import com.gorilla.timer.data.TrainingLog

val BigTitleStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp)

/** Back button and centred title. */
@Composable
fun ScreenBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(Glyphs.ChevronLeft, "Back", onBack, outlined = false)
        Text(
            title, style = MaterialTheme.typography.titleMedium, color = Ink, textAlign = TextAlign.Center,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(48.dp))
    }
}

/** What the athlete chose for one day. [skip] = letter of the block left out of the short version. */
data class SessionChoices(val short: Boolean = false, val skip: String? = null, val rounds: Map<String, Int> = emptyMap())

/** One day of the program: its blocks A to F, each opening on its text, with the timer of those that have one. */
@Composable
fun SessionScreen(
    week: ProgramWeek,
    day: ProgramDay,
    history: List<HistoryEntry>,
    sets: List<LoggedSet>,
    log: TrainingLog,
    choices: SessionChoices,
    onChoices: (SessionChoices) -> Unit,
    timerRunning: Boolean,
    onResume: () -> Unit,
    onStart: (Workout) -> Unit,
    onSummary: () -> Unit,
    onBack: () -> Unit,
) {
    val title = remember(day) { day.title }
    val minutes = remember(day) { day.minutes }
    val skippable = remember(day) { day.skippable }
    val skipped = if (choices.short) skippable.find { it.letter == choices.skip } ?: skippable.firstOrNull() else null
    fun ref(section: ProgramSection) = SectionRef(day.date, week.track, section.letter)
    val done = remember(history, day) { day.sections.filter { s -> history.any { it.workout.section == ref(s) } }.map { it.letter }.toSet() }
    val timers = remember(day, choices.rounds) {
        day.sections.mapNotNull { s -> s.timer(choices.rounds[s.letter], ref(s))?.let { s.letter to it } }.toMap()
    }
    val next = day.sections.firstOrNull { it.letter in timers && it.letter !in done && it != skipped }

    Column(Modifier.fillMaxSize().background(Ground)) {
        ScreenBar(day.localDate.long(), onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text("Week ${week.week} Day ${day.day}".uppercase(), style = PhaseLabelStyle, color = GorillaOrange)
            Text(title, style = BigTitleStyle, color = Ink, modifier = Modifier.padding(top = 6.dp))
            Text(
                listOfNotNull(week.track, minutes?.let { "$it min" }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            if (skippable.isNotEmpty()) {
                val full = minutes?.max
                val shorter = full?.minus((skipped ?: skippable.first()).maxMinutes ?: 0)
                SegmentedControl(
                    options = listOf("Full" + full?.let { " · $it min" }.orEmpty(), "Short" + shorter?.let { " · $it min" }.orEmpty()),
                    selected = if (choices.short) 1 else 0,
                    onSelect = { onChoices(choices.copy(short = it == 1)) },
                    modifier = Modifier.fillMaxWidth(),
                    fill = true,
                )
                if (skipped != null) {
                    if (skippable.size > 1) {
                        SettingRow("Skip", skipped.title, valueIsWord = true, onClick = {
                            onChoices(choices.copy(skip = skippable[(skippable.indexOf(skipped) + 1) % skippable.size].letter))
                        })
                    } else {
                        Text(
                            "${skipped.title} is skipped, as the program suggests.",
                            style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            day.sections.forEachIndexed { i, section ->
                if (i > 0) HorizontalDivider(color = LineFaint)
                SectionRow(
                    section,
                    timer = timers[section.letter]?.takeIf { section != skipped },
                    done = section.letter in done,
                    skipped = section == skipped,
                    enabled = !timerRunning,
                    sets = sets,
                    log = log,
                    rounds = choices.rounds[section.letter],
                    onRounds = { onChoices(choices.copy(rounds = choices.rounds + (section.letter to it))) },
                    onStart = onStart,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            if (timerRunning) {
                PillButton("Back to the timer", onClick = onResume, icon = Glyphs.Play, style = PillStyle.Inverse, modifier = Modifier.fillMaxWidth())
            } else if (next != null) {
                Text(
                    "${next.letter} · ${next.title}", style = MaterialTheme.typography.bodySmall, color = InkMuted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                )
                PillButton(
                    when {
                        timers[next.letter]?.setProgress(sets)?.let { it.first in 1 until it.second } == true -> "Resume"
                        done.isEmpty() -> "Start session"
                        else -> "Next block"
                    },
                    onClick = { timers[next.letter]?.let(onStart) },
                    icon = Glyphs.Play, style = PillStyle.Brand, modifier = Modifier.fillMaxWidth(),
                )
            } else if (done.isNotEmpty()) {
                PillButton("Finish session", onClick = onSummary, icon = Glyphs.Check, style = PillStyle.Brand, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SectionRow(
    section: ProgramSection,
    timer: Workout?,
    done: Boolean,
    skipped: Boolean,
    enabled: Boolean,
    sets: List<LoggedSet>,
    log: TrainingLog,
    rounds: Int?,
    onRounds: (Int) -> Unit,
    onStart: (Workout) -> Unit,
) {
    var open by remember(section) { mutableStateOf(false) }
    val summary = remember(section) {
        listOfNotNull(section.maxMinutes?.let { "$it min" }, section.summary().takeIf { it.isNotEmpty() }).joinToString(" · ")
    }
    val progress = remember(timer, sets) { timer?.setProgress(sets)?.takeIf { it.first > 0 } }
    Column(Modifier.alpha(if (skipped) 0.35f else 1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).heightIn(min = 64.dp)
                    .clickable(role = Role.Button) { open = !open }
                    .semantics {
                        stateDescription = listOfNotNull("Done".takeIf { done }, "Skipped".takeIf { skipped }, if (open) "Expanded" else "Collapsed").joinToString(", ")
                    }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(36.dp).border(1.dp, if (done) GorillaOrange else LineStrong, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (done) Icon(Glyphs.Check, contentDescription = null, tint = GorillaOrange, modifier = Modifier.size(20.dp))
                    else Text(section.letter, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Ink)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(section.title, style = MaterialTheme.typography.titleMedium, color = Ink)
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = InkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (progress != null) {
                        Text("${progress.first} of ${progress.second} sets logged", style = MaterialTheme.typography.bodySmall, color = GorillaOrange)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Icon(Glyphs.ChevronDown, contentDescription = null, tint = InkMuted, modifier = Modifier.size(20.dp).rotate(if (open) 180f else 0f))
            }
            if (timer != null) {
                Spacer(Modifier.width(8.dp))
                RoundIconButton(Glyphs.Play, "Start the ${section.title} timer", { onStart(timer) }, enabled = enabled)
            }
        }
        AnimatedVisibility(open) {
            Column {
                SectionText(section)
                if (timer != null) LoggedSets(timer, sets, log)
                if (timer != null) TimerChoice(section, timer, rounds, onRounds)
            }
        }
    }
}

/** What was logged for this block that day, to check or correct. */
@Composable
private fun LoggedSets(timer: Workout, sets: List<LoggedSet>, log: TrainingLog) {
    val section = timer.section ?: return
    val block = timer.blocks.singleOrNull() as? Block.Sets ?: return
    val steps = timer.guide.first().steps
    val done = sets.filter { it.key.section == section }.map { it.key.round to it.key.step }.distinct()
    if (done.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(start = 44.dp, bottom = 12.dp)) {
        done.forEach { (round, step) ->
            val lines = steps[((round - 1) * block.restSeconds.size + step) % steps.size]
            LoggedRow("${block.unit} $round", section, round, step, lines, sets, log)
        }
    }
}

/** The timer the play button starts, and its number of rounds when the program leaves the choice. */
@Composable
private fun TimerChoice(section: ProgramSection, timer: Workout, rounds: Int?, onRounds: (Int) -> Unit) {
    val options = remember(section) { section.timerChoices() }
    Column(Modifier.fillMaxWidth().padding(start = 48.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Timer: " + timer.blocks.joinToString(", then ") { it.describe() },
            style = MaterialTheme.typography.bodySmall, color = InkMuted,
        )
        if (options.isNotEmpty()) {
            val unit = when (val b = timer.blocks.first()) {
                is Block.Sets -> "${b.unit}s"
                else -> "Rounds"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(unit, style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.weight(1f))
                SegmentedControl(
                    options = options.map { "$it" },
                    selected = options.indexOf(rounds).let { if (it < 0) options.lastIndex else it },
                    onSelect = { onRounds(options[it]) },
                )
            }
        }
    }
}

@Composable
private fun SectionText(section: ProgramSection) {
    val focus = remember(section) { section.parse().content as? SectionContent.Focus }
    val lines = remember(section) { section.readableLines() }
    Column(Modifier.fillMaxWidth().padding(start = 48.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (focus != null) {
            Text(focus.movement, style = MaterialTheme.typography.titleMedium, color = Ink)
            Text(focus.cues, style = MaterialTheme.typography.bodyMedium, color = Ink)
            focus.shortVersion?.let {
                Text("Short on time?", style = MaterialTheme.typography.titleMedium, color = Ink)
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Ink)
            }
        } else {
            lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = Ink) }
        }
    }
}

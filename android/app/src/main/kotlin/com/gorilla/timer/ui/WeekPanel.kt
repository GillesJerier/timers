package com.gorilla.timer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.gorilla.timer.core.DayKind
import com.gorilla.timer.core.ProgramDay
import com.gorilla.timer.core.ProgramWeek
import com.gorilla.timer.core.ProgramWeeks
import com.gorilla.timer.core.SectionContent
import com.gorilla.timer.core.kind
import com.gorilla.timer.core.minutes
import com.gorilla.timer.core.otherBlocks
import com.gorilla.timer.core.parse
import com.gorilla.timer.core.shortSummary
import com.gorilla.timer.core.title
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** The top of the home screen: the week, and the session of the chosen day. */
@Composable
fun WeekPanel(
    weeks: ProgramWeeks,
    date: LocalDate?,
    onDate: (LocalDate?) -> Unit,
    onImport: () -> Unit,
    onSession: (ProgramWeek, ProgramDay) -> Unit,
    /** Whether the main button may be the lime one. */
    primary: Boolean = true,
) {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose { }
    }
    if (weeks.weeks.isEmpty()) {
        Card {
            Text("Your training week", style = BigTitleStyle, color = Ink)
            Text(
                "Share the weekly program PDF with this app, or pick it on your phone. Each day's session then shows here.",
                style = MaterialTheme.typography.bodyMedium, color = InkSoft,
            )
            PillButton("Import a week", onClick = onImport, icon = Glyphs.Import, style = if (primary) PillStyle.Primary else PillStyle.Glass, modifier = Modifier.fillMaxWidth())
        }
        return
    }

    val selected = date ?: today
    val week = weeks.weekOf(selected)
    val monday = week?.start ?: selected.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    fun select(d: LocalDate) = onDate(d.takeIf { it != today })

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Glyphs.ChevronLeft, "Previous week", { select(selected.minusDays(7)) }, style = IconStyle.Bare)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${monday.short()} to ${monday.plusDays(6).short()}",
                    style = BarTitleStyle, color = Ink, maxLines = 1,
                )
                if (week != null) Text("Week ${week.week}", style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
            RoundIconButton(Glyphs.ChevronRight, "Next week", { select(selected.plusDays(7)) }, style = IconStyle.Bare)
            RoundIconButton(Glyphs.Import, "Import a week", onImport)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 0L..6L) {
                val d = monday.plusDays(i)
                DayCell(d, week?.dayOn(d), selected = d == selected, today = d == today, onClick = { select(d) }, modifier = Modifier.weight(1f))
            }
        }
        DayCard(week, week?.dayOn(selected), selected, isToday = selected == today, onImport, onSession, primary)
    }
}

private val DayShape = RoundedCornerShape(16.dp)

@Composable
private fun DayCell(date: LocalDate, day: ProgramDay?, selected: Boolean, today: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val kind = remember(day) { day?.kind }
    val dot = when (kind) {
        DayKind.TRAINING -> Lime
        DayKind.RECOVERY -> LineStrong
        else -> Color.Transparent
    }
    val what = when (kind) {
        DayKind.TRAINING -> ", training"
        DayKind.RECOVERY -> ", recovery"
        else -> ""
    }
    Column(
        modifier.heightIn(min = 68.dp)
            .then(if (selected) Modifier.glass(DayShape, fill = Glass2) else Modifier.clip(DayShape))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = date.long() + what + if (today) ", today" else "" }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(date.weekday(), style = MaterialTheme.typography.bodySmall, color = InkMuted, maxLines = 1)
        Text(
            "${date.dayOfMonth}",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
            color = if (today) Lime else Ink,
        )
        Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
    }
}

@Composable
private fun DayCard(
    week: ProgramWeek?,
    day: ProgramDay?,
    date: LocalDate,
    isToday: Boolean,
    onImport: () -> Unit,
    onSession: (ProgramWeek, ProgramDay) -> Unit,
    primary: Boolean,
) {
    val label = if (isToday) "Today" else date.long()
    if (week == null) {
        Card {
            Text(label.uppercase(), style = LabelStyle, color = InkSoft)
            Text("No program for this week", style = MaterialTheme.typography.titleLarge, color = Ink)
            PillButton("Import a week", onClick = onImport, icon = Glyphs.Import, modifier = Modifier.fillMaxWidth())
        }
        return
    }
    val kind = remember(day) { day?.kind ?: DayKind.REST }
    val title = remember(day) { day?.title ?: "Nothing planned" }
    val minutes = remember(day) { day?.minutes }
    Card {
        Text(
            listOfNotNull(label, day?.let { "Week ${week.week} Day ${it.day}" }).joinToString(" · ").uppercase(),
            style = LabelStyle, color = if (isToday) Lime else InkSoft,
        )
        Column {
            Text(title, style = BigTitleStyle.copy(fontSize = 24.sp, lineHeight = 30.sp), color = Ink)
            Text(
                listOfNotNull(week.track, minutes?.let { "$it min" }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = InkSoft, modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (day != null && kind == DayKind.TRAINING) {
            val blocks = remember(day) {
                (day.sections.filter { it.parse().content is SectionContent.Strength } + day.otherBlocks).map { it.title to it.shortSummary() }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                blocks.forEach { (name, summary) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            summary, style = MaterialTheme.typography.bodySmall, color = InkSoft, textAlign = TextAlign.End,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        if (day != null && kind != DayKind.REST) {
            PillButton(
                "Open session", onClick = { onSession(week, day) },
                style = if (kind == DayKind.TRAINING && primary) PillStyle.Primary else PillStyle.Glass,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The main card of the home screen. */
@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().glass(HeroShape, hero = true).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) { content() }
}

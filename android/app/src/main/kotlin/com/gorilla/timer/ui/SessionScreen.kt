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
import com.gorilla.timer.core.ProgramDay
import com.gorilla.timer.core.ProgramSection
import com.gorilla.timer.core.ProgramWeek
import com.gorilla.timer.core.SectionContent
import com.gorilla.timer.core.minutes
import com.gorilla.timer.core.parse
import com.gorilla.timer.core.readableLines
import com.gorilla.timer.core.summary
import com.gorilla.timer.core.title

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

/** One day of the program, to read: its blocks A to F, each opening on its text. */
@Composable
fun SessionScreen(week: ProgramWeek, day: ProgramDay, onBack: () -> Unit) {
    val title = remember(day) { day.title }
    val minutes = remember(day) { day.minutes }
    Column(Modifier.fillMaxSize().background(Ground)) {
        ScreenBar(day.localDate.long(), onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding(),
        ) {
            Text("Week ${week.week} Day ${day.day}".uppercase(), style = PhaseLabelStyle, color = GorillaOrange)
            Text(title, style = BigTitleStyle, color = Ink, modifier = Modifier.padding(top = 6.dp))
            Text(
                listOfNotNull(week.track, minutes?.let { "$it min" }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            day.sections.forEachIndexed { i, section ->
                if (i > 0) HorizontalDivider(color = LineFaint)
                SectionRow(section)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionRow(section: ProgramSection) {
    var open by remember(section) { mutableStateOf(false) }
    val summary = remember(section) { section.summary() }
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp)
                .clickable(role = Role.Button) { open = !open }
                .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).border(1.dp, LineStrong, CircleShape), contentAlignment = Alignment.Center) {
                Text(section.letter, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Ink)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(section.title, style = MaterialTheme.typography.titleMedium, color = Ink)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = InkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            section.maxMinutes?.let {
                Spacer(Modifier.width(8.dp))
                Text("$it min", style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
            Spacer(Modifier.width(8.dp))
            Icon(Glyphs.ChevronDown, contentDescription = null, tint = InkMuted, modifier = Modifier.size(20.dp).rotate(if (open) 180f else 0f))
        }
        AnimatedVisibility(open) { SectionText(section) }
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

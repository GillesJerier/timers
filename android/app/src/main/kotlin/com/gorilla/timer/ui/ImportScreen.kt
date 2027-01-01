package com.gorilla.timer.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gorilla.timer.core.DayKind
import com.gorilla.timer.core.ProgramDay
import com.gorilla.timer.core.ProgramReader
import com.gorilla.timer.core.ProgramWeek
import com.gorilla.timer.core.ReadIssue
import com.gorilla.timer.core.kind
import com.gorilla.timer.core.otherBlocks
import com.gorilla.timer.core.title
import com.gorilla.timer.core.withoutRecovery
import com.gorilla.timer.data.PdfReadException
import com.gorilla.timer.data.PdfText
import com.gorilla.timer.data.PdfTextReader
import com.gorilla.timer.data.WeekStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

private sealed interface ImportState {
    data object Reading : ImportState
    data class Failed(val message: String, val pdf: PdfText? = null) : ImportState
    /** [issues] are worked out here, before showing anything, for each week in the order of [weeks]. */
    data class Ready(val pdf: PdfText, val weeks: List<ProgramWeek>, val issues: List<List<ReadIssue>>) : ImportState
}

/** Reads the shared PDF, shows what was found in it, and adds the week once confirmed. */
@Composable
fun ImportScreen(uri: Uri, store: WeekStore, onBack: () -> Unit, onPick: () -> Unit, onAdded: (ProgramWeek) -> Unit) {
    val context = LocalContext.current
    var state by remember(uri) { mutableStateOf<ImportState>(ImportState.Reading) }

    LaunchedEffect(uri) {
        var pdf: PdfText? = null
        state = try {
            val read = PdfTextReader.read(context.applicationContext, uri).also { pdf = it }
            val (weeks, issues) = withContext(Dispatchers.Default) {
                val weeks = ProgramReader.read(read.text)
                weeks to weeks.map(ProgramReader::check)
            }
            when {
                read.text.isBlank() -> ImportState.Failed("This PDF holds pictures, not text, so it can't be read.")
                weeks.isEmpty() -> ImportState.Failed("No training week was found in ${read.name}. Its layout may have changed.", read)
                else -> ImportState.Ready(read, weeks, issues)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: PdfReadException) {
            ImportState.Failed(e.message.orEmpty())
        } catch (e: Exception) {
            // The text was read but not understood: say so rather than stop the app.
            ImportState.Failed("This PDF couldn't be understood (${e.javaClass.simpleName}).", pdf)
        }
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        ScreenBar("Import a week", onBack)
        when (val s = state) {
            ImportState.Reading -> Message {
                CircularProgressIndicator(color = Lime, trackColor = Track)
                Text("Reading the PDF…", style = MaterialTheme.typography.bodyLarge, color = InkMuted)
            }
            is ImportState.Failed -> Message {
                Text(s.message, style = MaterialTheme.typography.bodyLarge, color = Ink, textAlign = TextAlign.Center)
                PillButton("Choose another PDF", onClick = onPick, style = PillStyle.Primary)
                if (s.pdf != null) PillButton("Share the text read", onClick = { context.shareText(s.pdf) })
            }
            is ImportState.Ready -> Found(s.pdf, s.weeks, s.issues, store) { week ->
                if (store.add(week)) onAdded(week)
                else Toast.makeText(context, "The week couldn't be saved. Is the storage full?", Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
private fun Message(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
private fun Found(pdf: PdfText, weeks: List<ProgramWeek>, allIssues: List<List<ReadIssue>>, store: WeekStore, onAdd: (ProgramWeek) -> Unit) {
    val context = LocalContext.current
    var week by remember { mutableStateOf(store.weeks.value.preferred(weeks) ?: weeks.first()) }
    var recovery by remember { mutableStateOf(true) }
    var choosing by remember { mutableStateOf(false) }
    val issues = allIssues.getOrNull(weeks.indexOf(week)).orEmpty()
    val training = remember(week) { week.days.filter { it.kind == DayKind.TRAINING } }
    val recoveryDays = remember(week) { week.days.filter { it.kind == DayKind.RECOVERY } }
    val replaced = store.weeks.value.weekOf(week.start)

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().glass().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Glyphs.Document, contentDescription = null, tint = InkMuted, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(pdf.name, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${pdf.pages} pages", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
            }
            Column {
                Text(
                    if (training.size == 1) "1 session found" else "${training.size} sessions found",
                    style = BigTitleStyle, color = Ink,
                )
                Text(
                    "Week ${week.week} · ${week.start.short()} to ${week.end.short()}",
                    style = MaterialTheme.typography.bodySmall, color = InkMuted,
                )
            }
            GlassRows {
                SettingRow("Track", week.track, valueIsWord = true, onClick = { choosing = true })
                training.forEach { DayRow(it) }
                if (recoveryDays.isNotEmpty()) {
                    SwitchRow(
                        "Recovery days", recovery, { recovery = it },
                        description = recoveryDays.map { it.localDate.weekday() }.joinWithAnd(),
                    )
                }
            }
            if (issues.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Glyphs.Check, contentDescription = null, tint = Lime, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Every line was read.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (issues.size == 1) "1 line to check" else "${issues.size} lines to check",
                        style = MaterialTheme.typography.titleMedium, color = PhasePrepare,
                    )
                    Text(
                        "The app doesn't understand them. They stay in the session, word for word.",
                        style = MaterialTheme.typography.bodySmall, color = InkMuted,
                    )
                    issues.forEach { issue ->
                        val where = listOfNotNull(issue.date?.let { LocalDate.parse(it).weekday() }, issue.section).joinToString(" ")
                        Text(listOf(where, issue.text).filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = Ink)
                    }
                    PillButton("Share the text read", onClick = { context.shareText(pdf) })
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (replaced != null) {
                Text(
                    "Replaces the ${replaced.track} week already there.",
                    style = MaterialTheme.typography.bodySmall, color = InkMuted,
                )
            }
            PillButton(
                "Add to my week",
                onClick = { onAdd(if (recovery) week else week.withoutRecovery()) },
                style = PillStyle.Primary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("Track") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    weeks.forEach { w ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                .clickable(role = Role.RadioButton) { week = w; choosing = false },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(w.track, style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.weight(1f))
                            if (w == week) Icon(Glyphs.Check, contentDescription = "Selected", tint = Lime, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun DayRow(day: ProgramDay) {
    val (title, blocks) = remember(day) { day.title to day.otherBlocks.joinToString(" · ") { it.title } }
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(day.localDate.weekday(), style = MaterialTheme.typography.bodySmall, color = InkMuted)
            Text("${day.localDate.dayOfMonth}", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp), color = Ink)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
            Text(blocks, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
    }
}

private fun List<String>.joinWithAnd(): String =
    if (size < 2) joinToString() else dropLast(1).joinToString(", ") + " and " + last()

/** Lets the user send the raw text when a new layout isn't understood. */
private fun Context.shareText(pdf: PdfText) {
    // Android refuses to pass much more than this between two apps.
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, pdf.name)
        .putExtra(Intent.EXTRA_TEXT, pdf.text.take(200_000))
    try {
        startActivity(Intent.createChooser(send, null))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, "No app can receive this text", Toast.LENGTH_SHORT).show()
    }
}

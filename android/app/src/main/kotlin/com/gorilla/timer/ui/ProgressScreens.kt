package com.gorilla.timer.ui

import com.gorilla.timer.core.AmountUnit
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.graphics.Brush
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gorilla.timer.core.ConditioningRun
import com.gorilla.timer.core.ExerciseProgress
import com.gorilla.timer.core.LoggedSet
import com.gorilla.timer.core.ProgramDay
import com.gorilla.timer.core.ProgramWeek
import com.gorilla.timer.core.ProgramSection
import com.gorilla.timer.core.ProgressCurve
import com.gorilla.timer.core.RoundTime
import com.gorilla.timer.core.SectionContent
import com.gorilla.timer.core.SectionRef
import com.gorilla.timer.core.blockLoad
import com.gorilla.timer.core.byExercise
import com.gorilla.timer.core.curve
import com.gorilla.timer.core.exerciseKey
import com.gorilla.timer.core.formatClock
import com.gorilla.timer.core.loadable
import com.gorilla.timer.core.parse
import com.gorilla.timer.core.search
import com.gorilla.timer.core.sessionSummary
import com.gorilla.timer.core.sharedSession
import com.gorilla.timer.core.text
import com.gorilla.timer.core.title
import com.gorilla.timer.core.trainingCsv
import com.gorilla.timer.data.HealthConnect
import com.gorilla.timer.data.HistoryEntry
import com.gorilla.timer.data.Storage
import com.gorilla.timer.data.TrainingLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

private fun LoggedSet.shortText() = entry.copy(rpe = null).text(unit)

/** "Dec 30", with the year when it isn't this one. */
private fun day(date: String): String {
    val d = LocalDate.parse(date)
    return if (d.year == LocalDate.now().year) d.short() else "${d.short()}, ${d.year}"
}

/** Lets the user save a CSV file; [content] is written once a place is chosen. */
@Composable
fun rememberCsvExport(content: () -> String): (String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = content()
        scope.launch {
            val ok = withContext(Dispatchers.IO) { context.writeText(uri, text) }
            Toast.makeText(context, if (ok) "Exported" else "Couldn't write the file", Toast.LENGTH_LONG).show()
        }
    }
    return { name -> launcher.launch(name) }
}

private fun Context.writeText(uri: Uri, text: String): Boolean =
    runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess

/** One exercise over time. [exercise] null = the one done last. */
@Composable
fun ProgressScreen(sets: List<LoggedSet>, exercise: String?, onChoose: () -> Unit, onBack: () -> Unit) {
    val all = remember(sets) { sets.byExercise() }
    val shown = remember(all, exercise) { if (exercise == null) all.firstOrNull() else all.find { it.key == exerciseKey(exercise) } }
    Column(Modifier.fillMaxSize()) {
        ScreenBar("Progress", onBack)
        if (shown == null) {
            Text(
                if (exercise == null) "No set logged yet.\nLog your sets during a session: they show here." else "No set logged yet for $exercise.",
                style = MaterialTheme.typography.bodyLarge, color = InkMuted, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(32.dp),
            )
        } else {
            ExerciseDetail(shown, onChoose)
        }
    }
}

@Composable
private fun ExerciseDetail(exercise: ExerciseProgress, onChoose: () -> Unit) {
    val curve = remember(exercise) { exercise.curve() }
    val oneRepMax = remember(exercise) { exercise.sessions.mapNotNull { it.oneRepMax }.maxOrNull() }
    val export = rememberCsvExport { trainingCsv(exercise.sessions.flatMap { it.sets }) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().glass()
                .clickable(role = Role.Button, onClickLabel = "Choose another exercise", onClick = onChoose)
                .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(exercise.name, style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
            Icon(Glyphs.ChevronDown, contentDescription = null, tint = InkMuted, modifier = Modifier.size(20.dp))
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val best = exercise.best
            val kg = best.entry.loadKg?.takeIf { it > 0 && best.unit == AmountUnit.REPS && best.entry.amount != null }
            val card = Modifier.weight(1f).fillMaxHeight()
            if (kg != null) StatCard(Glyphs.Trophy, "Best set · ${best.entry.amount} reps", "$kg", "kg", card)
            else StatCard(Glyphs.Trophy, "Best set", best.shortText(), "", card)
            if (oneRepMax != null) StatCard(Glyphs.Chart, "Estimated 1RM", "$oneRepMax", "kg", card)
        }
        if (curve.points.size > 1) {
            Column(Modifier.fillMaxWidth().glass().padding(16.dp)) {
                Text(curve.title.uppercase(), style = LabelStyle, color = InkMuted)
                Spacer(Modifier.height(12.dp))
                Curve(curve)
            }
        } else {
            Text("The curve starts with the second session.", style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(horizontal = 4.dp))
        }
        GlassRows {
            exercise.sessions.asReversed().forEach { session ->
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(day(session.date), style = MaterialTheme.typography.bodyMedium, color = InkMuted, modifier = Modifier.width(88.dp))
                    Column(Modifier.weight(1f)) {
                        Text(session.best.shortText(), style = MaterialTheme.typography.titleMedium, color = Ink)
                        if (session.sets.size > 1) {
                            Text(session.sets.joinToString(", ") { it.shortText() }, style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        }
                    }
                    session.best.entry.rpe?.let { Text("RPE $it", style = MaterialTheme.typography.bodySmall, color = InkMuted) }
                }
            }
        }
        PillButton("Export this exercise", onClick = {
            export("gorilla-training-${exercise.key.replace(Regex("[^a-z0-9]+"), "-").trim('-')}.csv")
        }, icon = Glyphs.Share, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
    }
}

private const val MAX_POINTS = 12

/** The last sessions, oldest first. Every point has its value while they are few, then the ends and the highest. */
@Composable
private fun Curve(curve: ProgressCurve) {
    val points = curve.points.takeLast(MAX_POINTS)
    val measurer = rememberTextMeasurer()
    val valueStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Ink)
    val dateStyle = TextStyle(fontFamily = Manrope, fontSize = 12.sp, color = InkMuted)
    val spoken = "${curve.title}: " + points.joinToString(", ") { "${it.value} on ${LocalDate.parse(it.date).short()}" }
    Canvas(Modifier.fillMaxWidth().height(190.dp).semantics { contentDescription = spoken }) {
        val min = points.minOf { it.value }
        val max = points.maxOf { it.value }
        val side = 24.dp.toPx()
        val top = 34.dp.toPx()
        val bottom = size.height - 40.dp.toPx()
        fun at(i: Int): Offset {
            val x = side + (size.width - 2 * side) * i / (points.size - 1)
            // Flat values run through the middle.
            val share = if (max == min) 0.5f else (points[i].value - min).toFloat() / (max - min)
            return Offset(x, bottom - (bottom - top) * share)
        }
        listOf(top - 8.dp.toPx(), (top + bottom) / 2, bottom + 8.dp.toPx()).forEach { y ->
            drawLine(ChartGrid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        val path = Path().apply {
            points.indices.forEach { i ->
                val p = at(i)
                if (i == 0) moveTo(p.x, p.y) else {
                    // Smooth, and flat at each point: the curve never goes above a real value.
                    val from = at(i - 1)
                    val middle = (from.x + p.x) / 2
                    cubicTo(middle, from.y, middle, p.y, p.x, p.y)
                }
            }
        }
        val area = Path().apply {
            addPath(path)
            lineTo(at(points.lastIndex).x, bottom + 8.dp.toPx())
            lineTo(at(0).x, bottom + 8.dp.toPx())
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(Lime.copy(alpha = 0.22f), Lime.copy(alpha = 0f)), startY = top, endY = bottom + 8.dp.toPx()))
        drawPath(path, Lime, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        val last = points.lastIndex
        val few = points.size <= 6
        val highest = points.indexOfLast { it.value == max }
        points.indices.forEach { i ->
            val p = at(i)
            drawCircle(Mint, 3.5.dp.toPx(), p)
            if (i == highest) drawCircle(Record, 8.dp.toPx(), p, style = Stroke(2.dp.toPx()))
            fun label(text: String, style: TextStyle, y: (Int) -> Float) {
                val t = measurer.measure(text, style)
                val x = (p.x - t.size.width / 2f).coerceIn(0f, (size.width - t.size.width).coerceAtLeast(0f))
                drawText(t, topLeft = Offset(x, y(t.size.height)))
            }
            // The highest may sit right next to an end: one label is enough there.
            if (few || i == 0 || i == last || (i == highest && i > 1 && i < last - 1)) label("${points[i].value}", valueStyle) { h -> p.y - (if (i == highest) 12 else 8).dp.toPx() - h }
            if (i == 0 || i == last || (few && size.width / points.size > 56.dp.toPx())) label(LocalDate.parse(points[i].date).short(), dateStyle) { h -> size.height - h }
        }
    }
}

/** Every exercise logged, with a search. */
@Composable
fun ExercisesScreen(sets: List<LoggedSet>, onPick: (String) -> Unit, onBack: () -> Unit) {
    val all = remember(sets) { sets.byExercise() }
    var query by rememberSaveable { mutableStateOf("") }
    val found = remember(all, query) { all.search(query) }
    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenBar("Choose an exercise", onBack)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search exercises") },
            leadingIcon = { Icon(Glyphs.Search, contentDescription = null, modifier = Modifier.size(22.dp)) },
            singleLine = true,
            shape = CardShape,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        Text(
            if (query.isBlank()) "RECENT" else "RESULTS", style = LabelStyle, color = InkMuted,
            modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
        )
        if (found.isEmpty()) {
            Text("No logged exercise matches your search.", style = MaterialTheme.typography.bodyLarge, color = InkMuted, modifier = Modifier.padding(16.dp))
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            items(found, key = { it.key }) { e ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).glass()
                        .clickable(role = Role.Button) { onPick(e.name) }.heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(e.name, style = MaterialTheme.typography.titleMedium, color = Ink)
                        Text("Last done ${day(e.lastDate)}", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(e.best.shortText(), style = MaterialTheme.typography.titleMedium, color = Ink)
                        Text("Best set", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                    Icon(Glyphs.ChevronRight, contentDescription = null, tint = InkMuted, modifier = Modifier.padding(start = 8.dp).size(20.dp))
                }
            }
        }
    }
}

/** The end of a training day: its time, its figures and its best set. */
@Composable
fun SessionDoneScreen(
    week: ProgramWeek,
    day: ProgramDay,
    history: List<HistoryEntry>,
    sets: List<LoggedSet>,
    times: List<RoundTime>,
    log: TrainingLog,
    storage: Storage,
    health: HealthConnect,
    onProgress: (String) -> Unit,
    onDone: () -> Unit,
) {
    val summary = remember(sets, times, day) { sessionSummary(day.date, week.track, sets, times) }
    val blocks = remember(history, day) { history.filter { it.workout.section?.date == day.date && it.workout.section?.track == week.track } }
    // What leaves the app follows the phone's language, as the apps that show it do.
    val french = Locale.getDefault().language == "fr"
    val women = storage.settings.collectAsStateWithLifecycle().value.womenValues
    val loads by log.loads.collectAsStateWithLifecycle()
    val session = remember(blocks, sets, times, women, loads) {
        val runs = day.sections.filter { it.parse().content is SectionContent.Conditioning }.mapNotNull { section ->
            // A block started twice counts once, as it was done last.
            val run = blocks.filter { it.workout.section?.letter == section.letter }.maxByOrNull { it.startedAtEpochMs } ?: return@mapNotNull null
            ConditioningRun(
                section, run.workout.blocks, run.startedAtEpochMs, run.workMs, run.completed, times.filter { it.section == run.workout.section },
                loads.filter { it.key.section == run.workout.section }.associate { exerciseKey(it.exercise) to (it.entry.loadKg ?: 0) },
            )
        }
        sharedSession(
            day.date, week.track, sets, runs, women,
            blocks.minOfOrNull { it.startedAtEpochMs }, blocks.maxOfOrNull { it.startedAtEpochMs + it.workMs },
            french,
        )
    }
    val total = remember(blocks, session) {
        if (session == null) null else {
            val fromStartToEnd = session.endMs - session.startMs
            // A block done hours later isn't one long session.
            if (fromStartToEnd < 4 * 3_600_000L) fromStartToEnd else blocks.sumOf { it.workMs }
        }
    }
    val best = summary.best
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Done!", style = BigTitleStyle.copy(fontSize = 34.sp, lineHeight = 40.sp), color = Ink, modifier = Modifier.padding(top = 24.dp))
            Text(
                "${day.title} · Week ${week.week} Day ${day.day}", style = MaterialTheme.typography.bodySmall, color = InkMuted,
                textAlign = TextAlign.Center,
            )
            if (total != null) TotalCard(total)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Figure("${summary.setsLogged}", if (summary.setsLogged == 1) "set logged" else "sets logged", Modifier.weight(1f))
                if (summary.volumeKg > 0) Figure(NumberFormat.getIntegerInstance(Locale.US).format(summary.volumeKg), "kg lifted", Modifier.weight(1f))
                summary.conditioningMs?.let { Figure(formatClock(it), "conditioning", Modifier.weight(1f)) }
            }
            if (best != null) {
                Row(
                    Modifier.fillMaxWidth().glass()
                        .clickable(role = Role.Button, onClickLabel = "See progress") { onProgress(best.exercise) }.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(if (summary.isRecord) "NEW BEST SET" else "BEST SET", style = LabelStyle, color = Record)
                        Text(best.shortText(), style = ValueStyle.copy(fontSize = 26.sp, lineHeight = 32.sp), color = Ink, modifier = Modifier.padding(top = 4.dp))
                        Text(best.exercise, style = MaterialTheme.typography.bodySmall, color = InkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Glyphs.ChevronRight, contentDescription = null, tint = InkMuted, modifier = Modifier.size(20.dp))
                }
            }
            day.sections.forEach { section ->
                val ref = blocks.find { it.workout.section?.letter == section.letter }?.workout?.section
                if (ref != null) BlockLoads(section, ref, loads, women, log)
            }
            ShareSession(
                storage, health,
                id = "gorilla-${week.track}-${day.date}",
                title = week.track + if (french) " · Semaine ${week.week}, jour ${day.day}" else " · Week ${week.week}, day ${day.day}",
                session = session,
            )
            Spacer(Modifier.height(16.dp))
        }
        PillButton("Done", onClick = onDone, style = PillStyle.Primary, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
    }
}

/** The loads of a conditioning block, for those who used one: the program's unless changed. */
@Composable
private fun BlockLoads(section: ProgramSection, ref: SectionRef, loads: List<LoggedSet>, women: Boolean, log: TrainingLog) {
    val context = LocalContext.current
    val exercises = remember(section, women) { section.loadable(women) }
    if (exercises.isEmpty()) return
    Column(Modifier.fillMaxWidth().glass().padding(16.dp)) {
        Text("${section.title} loads".uppercase(), style = LabelStyle, color = InkMuted)
        Text(
            "Optional. Change them if yours were different, or if you added weight.",
            style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(top = 4.dp),
        )
        exercises.forEachIndexed { i, e ->
            val typed = loads.find { it.key.section == ref && exerciseKey(it.exercise) == exerciseKey(e.exercise) }
            Text(e.exercise, style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.padding(top = 12.dp))
            ValueStepper(loadLabel(e.exercise), typed?.entry?.loadKg, "kg", { "$it" }, 1, default = e.loadKg) { kg ->
                log.save(listOf(blockLoad(ref, typed?.key?.move ?: i, e.exercise, kg, System.currentTimeMillis()))) {
                    Toast.makeText(context, "This load couldn't be saved. Is the storage full?", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) {
    Column(modifier.glass().padding(horizontal = 6.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = ValueStyle.copy(fontSize = 22.sp, lineHeight = 28.sp), color = Ink, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = InkMuted, textAlign = TextAlign.Center, maxLines = 1)
    }
}

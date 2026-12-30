package com.gorilla.timer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.*
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.gorilla.timer.core.*
import com.gorilla.timer.data.*
import com.gorilla.timer.timer.TimerController
import com.gorilla.timer.ui.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.time.LocalDate
import java.io.File

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w384dp-h820dp-xxhdpi")
class ShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun session(lift: String, press: String, metcon: String) = """
A) Daily Focus Notes:
$lift
Brace before each rep. Keep the
bar over the middle of the foot.
Short on time? Remove Strength Balance or $metcon based on your goals.
B) Warmup (8 min):
2 min Cardio of Choice
+
2-3 Sets
1. Glute Bridge; 10 reps
2. Hip Stretch; 3 reps/side with 5 sec stretch.
C) Strength Intensity (15 min):
$lift
4 Working Sets; rest 2-3 min
Working Set 1 - 8 reps @30X1 Tempo - RPE 7
Working Set 2 - 8 reps @30X1 Tempo - RPE 8
Working Set 3 - 6 reps @30X1 Tempo - RPE 8
Working Set 4 - 6 reps @30X1 Tempo - RPE 9
D) Strength Balance (10 min):
3 sets
1. $press; 8-10 reps @20X0 Tempo
directly into
2. Farmer Carry; 30m
rest 90 sec and back to 1.
E) $metcon (12-14 min):
3 Sets
14/11 Cal Bike (Male/Female)
8 DB Thruster 45/30
10 Burpees
-rest 90 seconds between sets-
"""
    private val app get() = rule.activity.application as GorillaApp
    private val names = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    private val week: ProgramWeek by lazy {
        val text = buildString {
            appendLine("Demo Condition 3x")
            appendLine("Monday, July 6th, 2026")
            names.forEachIndexed { i, name ->
                appendLine("$name, July ${6 + i}th, 2026")
                appendLine("Week 1 Day ${i + 1} - Persist DEMO CONDITION 3x")
                appendLine(when (i) {
                    0 -> session("Sumo Deadlift", "Push Press", "Full Body Conditioning")
                    2 -> session("Front Squat", "Chest Supported Row", "Engine Conditioning")
                    4 -> session("Bench Press", "Split Squat", "Core Conditioning")
                    6 -> "A letter from the coach."
                    else -> "A) Active Recovery Work:\nWalk for 30 minutes."
                }.trim())
            }
        }
        val w = ProgramReader.read(text).single()
        w.copy(days = w.days.mapIndexed { i, d -> d.copy(date = LocalDate.of(2026, 12, 28).plusDays(i.toLong()).toString()) })
    }
    private val day get() = week.days[2]
    private fun ref(l: String) = SectionRef(day.date, week.track, l)
    private fun timer(l: String) = day.sections.first { it.letter == l }.timer(null, ref(l))!!
    private val t0 = java.time.LocalDateTime.of(2026, 12, 30, 7, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun set(date: String, round: Int, kg: Int, reps: Int, rpe: Int) =
        LoggedSet(SetKey(SectionRef(date, week.track, "C"), round), "Front Squat", SetEntry(kg, reps, rpe), AmountUnit.REPS, t0 + (9 + 3 * round) * 60_000L)
    private val past by lazy {
        listOf("2026-12-02" to 62, "2026-12-09" to 64, "2026-12-16" to 65, "2026-12-23" to 68)
            .flatMap { (d, kg) -> listOf(set(d, 1, kg - 8, 8, 7), set(d, 2, kg - 4, 8, 8), set(d, 3, kg, 6, 8), set(d, 4, kg + 2, 6, 9)) }
    }
    private val now by lazy { listOf(set(day.date, 1, 64, 8, 7), set(day.date, 2, 68, 8, 8), set(day.date, 3, 72, 6, 8), set(day.date, 4, 74, 6, 9)) }
    private val balance by lazy {
        (1..3).flatMap { r -> listOf(
            LoggedSet(SetKey(ref("D"), r, 0), "Chest Supported Row", SetEntry(22, 10), AmountUnit.REPS, t0 + (24 + 3 * r) * 60_000L),
            LoggedSet(SetKey(ref("D"), r, 1), "Farmer Carry", SetEntry(24, 30), AmountUnit.METERS, t0 + (25 + 3 * r) * 60_000L)) }
    }

    @Before fun ready() { TimerController.reset() }

    private val taps = StringBuilder()
    private fun tap(shot: String, text: String) {
        val b = rule.onAllNodes(hasText(text) or hasContentDescription(text)).onFirst().fetchSemanticsNode().boundsInRoot
        File("shots").mkdirs(); File("shots/taps.txt").appendText("$shot|$text|${b.center.x.toInt()}|${b.center.y.toInt()}\n")
    }
    private fun pic(name: String) { rule.waitForIdle(); captureScreenRoboImage("shots/$name.png") }
    private fun show(glow: Float = 0.4f, content: @Composable () -> Unit) {
        rule.setContent { GorillaTheme { Box(Modifier.fillMaxSize().backdrop(glow)) { content() } } }; rule.waitForIdle()
    }
    private fun go(s: Double) { ShadowSystemClock.advanceBy(Duration.ofMillis((s * 1000).toLong())); TimerController.tick() }
    private val drafts = mutableStateMapOf<SetKey, SetEntry>()
    @Composable private fun Timer(logged: List<LoggedSet>) {
        val s = TimerController.state.collectAsState().value
        if (s != null) TimerScreen(s, app.storage.settings.value, logged, app.log, drafts, {}, {}, {}, {})
    }

    @Test fun import() { show { androidx.compose.foundation.layout.Column { ScreenBar("Import a week", {}); Found(PdfText("demo-week.pdf", 14, ""), listOf(week), app.weeks) {} } }; tap("imp", "Add to my week"); pic("imp") }
    @Test fun home() {
        show { HomeScreen(app.storage, ProgramWeeks().with(week), LocalDate.of(2026, 12, 30).takeIf { it != LocalDate.now() }, {}, {}, { _, _ -> }, false, {}, {}, {}, {}, {}, {}) }
        tap("home", "Open session"); pic("home")
    }
    @Test fun ses() {
        val c = mutableStateOf(SessionChoices())
        show { SessionScreen(week, day, listOf(HistoryEntry(startedAtEpochMs = 0, workout = Workout("B", WorkoutType.MIX, listOf(Block.Rest()), section = ref("B")), workMs = 1, completed = true)), past, app.log, c.value, { c.value = it }, false, {}, {}, {}, {}) }
        pic("ses0"); val short = rule.onNodeWithText("Short", substring = true)
        val b = short.fetchSemanticsNode().boundsInRoot; File("shots/taps.txt").appendText("ses0|Short|${b.center.x.toInt()}|${b.center.y.toInt()}\n")
        short.performClick(); tap("ses1", "Next block"); pic("ses1")
    }
    @Test fun log() {
        val sets = past + now.take(2)
        TimerController.start(timer("C").copy(prepSeconds = 0), sets); go(25.0)
        val key = SetKey(ref("C"), 3)
        drafts[key] = SetEntry(70, 6, 8)
        show(1f) { Timer(sets) }
        tap("log", "More Load"); tap("log", "Log set, start rest"); pic("log0")
        drafts[key] = SetEntry(71, 6, 8); pic("log1"); drafts[key] = SetEntry(72, 6, 8); pic("log2")
    }
    @Test fun rest() {
        TimerController.start(timer("C").copy(prepSeconds = 0), past + now.take(2)); go(32.0); TimerController.endSegment(); go(0.0)
        show(1f) { Timer(past + now.take(3)) }
        tap("rest", "+15"); pic("rest00")
        for (i in 1..14) { go(0.5); if (i == 9) { TimerController.adjustRest(15_000); go(0.0) }; pic("rest%02d".format(i)) }
        go(45.0); pic("rest-mid")
    }
    @Test fun con() {
        TimerController.start(timer("E").copy(prepSeconds = 0)); go(66.0)
        show(1f) { Timer(emptyList()) }
        tap("con", "Set done, rest"); pic("con00")
        for (i in 1..14) { go(0.5); pic("con%02d".format(i)) }
    }
    @Test fun amrap() {
        TimerController.start(Workout("AMRAP", WorkoutType.AMRAP, listOf(Block.Amrap(12 * 60)), prepSeconds = 0))
        repeat(4) { go(92.0); TimerController.addRound() }; go(41.0); show(1f) { Timer(emptyList()) }; pic("amrap")
    }
    @Test fun pro() { show { ProgressScreen(past + now, "Front Squat", {}, {}) }; pic("pro") }
    @Test fun done() {
        app.storage.updateSettings { it.copy(healthConnect = true) }
        val history = listOf(
            HistoryEntry(startedAtEpochMs = t0, workout = Workout("Warmup", WorkoutType.MIX, listOf(Block.Rest()), section = ref("B")), workMs = 480_000, completed = true),
            HistoryEntry(startedAtEpochMs = t0 + 10 * 60_000, workout = timer("C"), workMs = 780_000, completed = true),
            HistoryEntry(startedAtEpochMs = t0 + 25 * 60_000, workout = timer("D"), workMs = 600_000, completed = true),
            HistoryEntry(startedAtEpochMs = t0 + 37 * 60_000, workout = timer("E"), workMs = 742_000, completed = true))
        val times = listOf(178_000L, 185_000L, 199_000L).mapIndexed { i, ms -> RoundTime(ref("E"), 0, i + 1, ms) }
        show { SessionDoneScreen(week, day, history, past + now + balance, times, app.log, app.storage, app.health, {}, {}) }
        rule.mainClock.advanceTimeBy(1500); pic("done0")
        rule.onNodeWithText("Best set", substring = true, ignoreCase = true).performTouchInput { swipeUp(startY = centerY, endY = centerY - 900f, durationMillis = 400) }; rule.mainClock.advanceTimeBy(1500); tap("done1", "Copy"); pic("done1")
        rule.onNodeWithText("Copy").performClick(); pic("done2")
    }
}

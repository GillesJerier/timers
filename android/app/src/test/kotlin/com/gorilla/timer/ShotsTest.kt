package com.gorilla.timer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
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

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w384dp-h820dp-xxhdpi")
class ShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val monday = """
        A) Daily Focus Notes:
        Zebra Squat
        Stand like a zebra. Keep all
        four hooves on the floor.
        Short on time? Remove Strength Balance or Zebra Conditioning based on your goals.
        B) Warmup (8 min):
        2 min Cardio of Choice
        +
        2-3 Sets
        1. Hoof Taps; 10 reps/side
        2. Tail Stretch; 3 reps/side with 5 sec stretch.
        C) Strength Intensity (15 min):
        Zebra Squat
        4 Working Sets; rest 2-3 min
        Warm-Up Set - 9 reps @31X1 Tempo - Easy
        Working Set 1 - 7 reps/side @31X1 Tempo - RPE 7
        Working Set 2 - 5 reps @31X1 Tempo - RPE 8-9
        Working Set 3 - 3 reps @31X1 Tempo - RPE 9
        Working Set 4 - Max Unbroken reps @31X1 Tempo - RPE 10 - Set 1 weight.
        RPE = how hard it felt to the zebra.
        D) Strength Balance (10 min):
        3 sets
        1. Stripe Press; 6-8 reps @20X0 Tempo
        directly into
        2. Savanna Carry; 30m
        rest 90 sec and back to 1.
        Loading Note:
        Pick a load you can
        carry home.
        E) Zebra Conditioning (12-14 min):
        3 Sets
        14/11 Cal Bike (Male/Female)
        6 DB Gallop 45/30
        20 Big Hops or 40 Small Hops
        -rest 90 seconds between sets-
    """


    private val app get() = rule.activity.application as GorillaApp
    private val today = LocalDate.now()
    private val names = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    private val week: ProgramWeek by lazy {
        val text = buildString {
            appendLine("Zoo Condition 3x")
            appendLine("Monday, July 6th, 2026")
            names.forEachIndexed { i, name ->
                appendLine("$name, July ${6 + i}th, 2026")
                appendLine("Week 4 Day ${i + 1} - Persist ZOO CONDITION 3x")
                when (i) { 0, 2, 4 -> appendLine(monday.trimIndent()); 6 -> appendLine("A letter from the zoo keeper."); else -> appendLine("A) Active Recovery Work:\nWalk around the zoo.") }
            }
        }
        val w = ProgramReader.read(text).single()
        w.copy(days = w.days.mapIndexed { i, d -> d.copy(date = today.plusDays(i.toLong()).toString()) })
    }
    private val day get() = week.days[0]
    private fun ref(l: String) = SectionRef(day.date, week.track, l)
    private fun timer(l: String) = day.sections.first { it.letter == l }.timer(null, ref(l))!!
    private fun set(date: String, round: Int, kg: Int, reps: Int, l: String = "C", name: String = "Zebra Squat", rpe: Int? = 9) =
        LoggedSet(SetKey(SectionRef(date, week.track, l), round), name, SetEntry(kg, reps, rpe), AmountUnit.REPS, 1_000L * round)
    private val sets by lazy {
        listOf(28L to 82, 21L to 90, 14L to 88, 7L to 95).flatMap { (ago, kg) -> (1..3).map { set(today.minusDays(ago).toString(), it, kg - 6 + 2 * it, 6) } } +
            listOf(set(day.date, 1, 80, 7), set(day.date, 2, 90, 5))
    }

    @Before fun ready() { TimerController.reset() }

    private fun shot(name: String, glow: Float = 0.4f, before: () -> Unit = {}, content: @Composable () -> Unit) {
        rule.setContent { GorillaTheme { Box(Modifier.fillMaxSize().backdrop(glow)) { content() } } }
        rule.waitForIdle()
        before()
        rule.waitForIdle()
        captureScreenRoboImage("shots/$name.png")
    }

    private fun run(workout: Workout, seconds: Long, logged: List<LoggedSet> = emptyList(), act: () -> Unit = {}) {
        TimerController.start(workout.copy(prepSeconds = 0), logged)
        act()
        ShadowSystemClock.advanceBy(Duration.ofSeconds(seconds))
        TimerController.tick()
    }

    @Composable private fun Timer(logged: List<LoggedSet> = sets) =
        TimerScreen(TimerController.state.value!!, app.storage.settings.value, logged, app.log, mutableStateMapOf(), {}, {}, {}, {})

    private fun home(name: String, weeks: ProgramWeeks, running: Boolean = false, before: () -> Unit = {}) = shot(name, before = before) {
        HomeScreen(app.storage, weeks, null, {}, {}, { _, _ -> }, running, {}, {}, {}, {}, {}, {})
    }

    @Test fun home() = home("01-home", ProgramWeeks().with(week))
    @Test fun homeEmpty() = home("02-home-empty", ProgramWeeks())
    private fun session(name: String, choices: SessionChoices, before: () -> Unit = {}) = shot(name, before = before) {
        SessionScreen(week, day, listOf(HistoryEntry(startedAtEpochMs = 0, workout = Workout("B", WorkoutType.MIX, listOf(Block.Rest()), section = ref("B")), workMs = 1, completed = true)),
            sets, app.log, choices, {}, false, {}, {}, {}, {})
    }
    @Test fun session() = session("03-session", SessionChoices())
    @Test fun sessionOpen() = session("04-session-open", SessionChoices(short = true)) { rule.onNodeWithText("Strength Intensity").performClick() }
    @Test fun logSet() { run(timer("C"), 20, sets); shot("05-log-set", 1f) { Timer() } }
    @Test fun rest() { run(timer("C"), 47, sets.dropLast(1)) { ShadowSystemClock.advanceBy(Duration.ofSeconds(30)); TimerController.endSegment() }; shot("06-rest", 1f) { Timer() } }
    @Test fun conditioning() { run(timer("E"), 95); shot("07-conditioning", 1f) { Timer() } }
    @Test fun tabata() { run(Workout("Tabata", WorkoutType.TABATA, listOf(Block.Tabata())), 73); shot("08-tabata", 1f) { Timer() } }
    @Test fun amrap() { run(Workout("AMRAP", WorkoutType.AMRAP, listOf(Block.Amrap(12 * 60))), 200) { ShadowSystemClock.advanceBy(Duration.ofSeconds(90)); TimerController.addRound() }; shot("09-amrap", 1f) { Timer() } }
    @Test fun emomPaused() { run(Workout("EMOM", WorkoutType.EMOM, listOf(Block.Emom())), 80); TimerController.togglePause(); shot("10-emom-paused", 1f) { Timer() } }
    @Test fun forTime() { run(Workout("For Time", WorkoutType.FOR_TIME, listOf(Block.ForTime(0))), 3750); shot("11-for-time", 1f) { Timer() } }
    @Test @Config(qualifiers = "w820dp-h384dp-land-xxhdpi") fun landscape() { run(Workout("Tabata", WorkoutType.TABATA, listOf(Block.Tabata())), 73); shot("12-landscape", 1f) { Timer() } }
    @Test fun summary() { run(Workout("AMRAP", WorkoutType.AMRAP, listOf(Block.Amrap(12 * 60))), 200) { repeat(3) { ShadowSystemClock.advanceBy(Duration.ofSeconds(90)); TimerController.addRound() } }; TimerController.finishNow(); shot("13-summary", 1f) { Timer() } }
    @Test fun progress() = shot("14-progress") { ProgressScreen(sets, null, {}, {}) }
    @Test fun exercises() = shot("15-exercises") { ExercisesScreen(sets + set(day.date, 1, 40, 8, "D", "Stripe Press"), {}, {}) }
    @Test fun done() = shot("16-done") {
        SessionDoneScreen(week, day, listOf(HistoryEntry(startedAtEpochMs = 1_000, workout = timer("C"), workMs = 1_500_000, completed = true), HistoryEntry(startedAtEpochMs = 1_600_000, workout = timer("E"), workMs = 900_000, completed = true)),
            sets, emptyList(), app.log, app.storage, app.health, {}, {})
    }
    @Test fun setup() = shot("17-setup-mix") { SetupScreen(Workout("Mix", WorkoutType.MIX, listOf(Block.Amrap(), Block.Rest(), Block.Intervals())), null, app.storage, { _, _ -> }, {}, {}) }
    @Test fun setupTabata() = shot("18-setup-dialog", before = { rule.onNodeWithText("Work").performClick() }) { SetupScreen(Workout("Tabata", WorkoutType.TABATA, listOf(Block.Tabata())), null, app.storage, { _, _ -> }, {}, {}) }
    @Test fun settings() = shot("19-settings") { SettingsScreen(app.storage, app.backups, app.log, app.health, {}) }
    @Test fun settingsEnd() = shot("20-settings-end", before = { rule.onNodeWithText("Import backup").performScrollTo() }) { SettingsScreen(app.storage, app.backups, app.log, app.health, {}) }
    @Test fun lists() { app.storage.savePreset(Preset(workout = Workout("Friday burner", WorkoutType.MIX, listOf(Block.Amrap(), Block.Rest(), Block.Tabata())))); shot("21-presets") { PresetsScreen(app.storage, {}, {}, {}) } }
    @Test fun history() { app.storage.addHistory(HistoryEntry(startedAtEpochMs = 1_798_000_000_000, workout = Workout("AMRAP", WorkoutType.AMRAP, listOf(Block.Amrap())), workMs = 600_000, rounds = mapOf(0 to 5), completed = false)); shot("22-history") { HistoryScreen(app.storage, {}) } }
    @Test fun edit() { run(timer("C"), 47, sets.dropLast(1)) { ShadowSystemClock.advanceBy(Duration.ofSeconds(30)); TimerController.endSegment() }; shot("23-edit", 1f, { rule.onAllNodesWithText("Edit")[0].performClick() }) { Timer() } }
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun restSmall() { run(timer("C"), 47, sets.dropLast(1)) { ShadowSystemClock.advanceBy(Duration.ofSeconds(30)); TimerController.endSegment() }; shot("24-rest-small", 1f) { Timer() } }
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun conditioningSmall() { run(timer("E"), 95); shot("25-conditioning-small", 1f) { Timer() } }
}

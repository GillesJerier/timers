package com.gorilla.timer.core

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Made-up sessions only. */
class SetLogTest {
    private val today = SectionRef("2026-07-13", "Zoo Condition 3x", "C")
    private val lastWeek = today.copy(date = "2026-07-06")
    private val ten = Target(10, 10, rpe = 8)

    private fun set(section: SectionRef, round: Int, kg: Int?, reps: Int?, name: String = "Zebra Squat", step: Int = 0) =
        LoggedSet(SetKey(section, round, step), name, SetEntry(kg, reps, 7))

    private val squat = ProgramSection(
        "C", "Strength Intensity",
        lines = listOf("Zebra Squat", "3 Working Sets; rest 2 min") + (1..3).map { "Working Set $it - 5 reps @31X1 Tempo - RPE 7" },
    )

    @Test
    fun oneExerciseWhateverTheSpelling() {
        val names = listOf("Dumbbell (DB) Zebra Row", "DB Zebra Row", "Dumbbell Zebra Row", "dumbbell  zebra rows")
        assertEquals(setOf("dumbbell zebra row"), names.map(::exerciseKey).toSet())
        assertEquals("stripe press", exerciseKey("Stripe Press"))
        assertTrue(exerciseKey("Wide Zebra Row") != exerciseKey("Zebra Row"))
    }

    @Test
    fun aNewExerciseHasNoLoad() {
        assertEquals(SetEntry(null, 10, 8), emptyList<LoggedSet>().prefill(SetKey(today, 1), "Zebra Squat", ten))
    }

    @Test
    fun theFirstSetTakesTheLoadOfTheLastSession() {
        val log = listOf(set(lastWeek.copy(date = "2026-06-29"), 1, 40, 10), set(lastWeek, 2, 65, 10), set(lastWeek, 1, 60, 10))
        assertEquals(60, log.prefill(SetKey(today, 1), "Zebra Squats", ten).loadKg)
        // A later session, or another exercise, says nothing.
        assertNull(log.prefill(SetKey(today.copy(date = "2026-06-01"), 1), "Zebra Squat", ten).loadKg)
        assertNull(log.prefill(SetKey(today, 1), "Zebra Press", ten).loadKg)
    }

    @Test
    fun theNextSetsTakeTheLoadOfTheSetBefore() {
        val log = listOf(set(lastWeek, 1, 60, 10), set(today, 1, 62, 10), set(today, 2, 64, 9))
        assertEquals(SetEntry(64, 10, 8), log.prefill(SetKey(today, 3), "Zebra Squat", ten))
        assertEquals(62, log.prefill(SetKey(today, 4), "Zebra Squat", Target(null, null, rpe = 10, loadOfSet = 1)).loadKg)
    }

    @Test
    fun aMaxSetProposesTheLastMax() {
        val max = Target(null, null)
        assertNull(emptyList<LoggedSet>().prefill(SetKey(today, 4), "Zebra Squat", max).amount)
        assertEquals(17, listOf(set(lastWeek, 1, 60, 10), set(lastWeek, 4, 60, 17)).prefill(SetKey(today, 4), "Zebra Squat", max).amount)
    }

    @Test
    fun aRangeKeepsWhatWasManagedBefore() {
        val range = Target(8, 12)
        assertEquals(8, emptyList<LoggedSet>().prefill(SetKey(today, 1), "Zebra Squat", range).amount)
        assertEquals(11, listOf(set(lastWeek, 1, 60, 11)).prefill(SetKey(today, 1), "Zebra Squat", range).amount)
        assertEquals(8, listOf(set(lastWeek, 1, 60, 15)).prefill(SetKey(today, 1), "Zebra Squat", range).amount)
        assertEquals(9, listOf(set(lastWeek, 2, 60, 11), set(today, 1, 60, 9)).prefill(SetKey(today, 2), "Zebra Squat", range).amount)
    }

    @Test
    fun aLoggedSetComesBackAsItWas() {
        val log = listOf(set(today, 1, 61, 7))
        assertEquals(SetEntry(61, 7, 7), log.prefill(SetKey(today, 1), "Zebra Squat", ten))
    }

    @Test
    fun theExercisesOfACircuitDontMix() {
        val d = today.copy(letter = "D")
        val log = listOf(set(d, 1, 20, 10, "Stripe Press", step = 0), set(d, 1, 50, 10, "Hoof Row", step = 1))
        assertEquals(20, log.prefill(SetKey(d, 2, 0), "Stripe Press", ten).loadKg)
        assertEquals(50, log.prefill(SetKey(d, 2, 1), "Hoof Row", ten).loadKg)
    }

    @Test
    fun setsAsText() {
        assertEquals("60 kg × 10 · RPE 8", SetEntry(60, 10, 8).text())
        assertEquals("10 reps", SetEntry(null, 10).text())
        assertEquals("1 rep", SetEntry(null, 1).text())
        assertEquals("20 kg × 0:40", SetEntry(20, 40).text(AmountUnit.SECONDS))
        assertEquals("30 m", SetEntry(null, 30).text(AmountUnit.METERS))
        assertEquals("Done", SetEntry().text())
    }

    @Test
    fun aBlockLeftHalfwayStartsAgainAtTheNextSet() {
        val w = assertNotNull(squat.timer(ref = today))
        val segments = Timeline.build(w)
        assertEquals(0, w.resumeIndex(segments, emptyList()))
        val log = listOf(set(today, 1, 60, 5), set(today, 2, 60, 5), set(lastWeek, 3, 60, 5))
        assertEquals(2 to 3, w.setProgress(log))
        val engine = TimerEngine(segments)
        engine.start(0, from = w.resumeIndex(segments, log))
        assertEquals(SegmentKind.PREPARE, engine.snapshot(0).segment.kind)
        val snap = engine.snapshot(10_000)
        assertEquals(3, snap.segment.round)
        assertEquals(SegmentKind.WORK, snap.segment.kind)
        assertEquals(3, engine.nextWork(engine.snapshot(0))?.round)
        // Everything logged: from the start again.
        assertEquals(0, w.resumeIndex(segments, log + set(today, 3, 60, 5)))
    }

    @Test
    fun onlyStrengthAndCircuitsAreLogged() {
        val w = assertNotNull(squat.timer(ref = today))
        val work = Timeline.build(w).first { it.kind == SegmentKind.WORK }
        assertTrue(w.logsSet(work))
        assertTrue(!w.copy(section = null).logsSet(work))
        val conditioning = ProgramSection("E", "x", lines = listOf("3 Sets", "6 DB Gallop 45/30", "-rest 90 seconds between sets-"))
        val c = assertNotNull(conditioning.timer(ref = today.copy(letter = "E")))
        assertNull(c.setProgress(emptyList()))
    }

    @Test
    fun minutesAreAnnouncedInTimedSetsOnly() {
        fun marks(timed: Boolean): List<Cue> {
            val segments = Timeline.build(Workout("x", WorkoutType.CUSTOM, listOf(Block.Sets(2, listOf(60), timed = timed)), 0))
            val engine = TimerEngine(segments).apply { start(0) }
            return CueDetector(segments).cuesBetween(engine.snapshot(59_900), engine.snapshot(60_100))
        }
        assertEquals(listOf<Cue>(Cue.MinutesElapsed(1)), marks(timed = true))
        assertEquals(emptyList(), marks(timed = false))
    }

    @Test
    fun setsRoundTripThroughJson() {
        val s = set(today, 1, 60, 10)
        assertEquals(s, Json.decodeFromString(LoggedSet.serializer(), Json.encodeToString(LoggedSet.serializer(), s)))
    }
}

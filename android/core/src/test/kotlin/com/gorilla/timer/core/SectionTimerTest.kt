package com.gorilla.timer.core

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Made-up sessions only. */
class SectionTimerTest {
    private fun section(vararg lines: String, title: String = "Zebra Conditioning") = ProgramSection("E", title, lines = lines.toList())
    private fun timer(vararg lines: String, rounds: Int? = null) = assertNotNull(section(*lines).timer(rounds, prepSeconds = 0))

    private val strength = section(
        "Zebra Squat", "3 Working Sets; rest 2-3 min",
        "Warm-Up Set - 9 reps @31X1 Tempo - Easy",
        "Working Set 1 - 7 reps/side @31X1 Tempo - RPE 7",
        "Working Set 2 - 5 reps @31X1 Tempo - RPE 8",
        "Working Set 3 - Max Unbroken reps @31X1 Tempo - RPE 10 - Set 1 weight.",
        title = "Strength Intensity",
    )
    private val circuit = section(
        "2-3 sets", "1. Stripe Press; 6-8 reps @20X0 Tempo", "rest 30 sec",
        "2. Hoof Row; 10 reps", "directly into", "3. Savanna Carry; 30m", "rest 90 sec and back to 1.",
        title = "Strength Balance",
    )

    /** Plays a workout set by set: taps "finish" after [workMs] of each set and lets the rests run. */
    private fun play(engine: TimerEngine, workMs: Long): List<Segment> {
        var now = 0L
        val seen = mutableListOf<Segment>()
        engine.start(now)
        while (true) {
            val snap = engine.snapshot(now)
            if (snap.finished) return seen
            seen += snap.segment
            val d = snap.segment.durationMs
            if (d == null) { now += workMs; engine.endCurrentSegment(now) } else now += d
        }
    }

    @Test
    fun strengthRestsAfterEachSetButTheLast() {
        val w = assertNotNull(strength.timer(prepSeconds = 0))
        assertEquals("Zebra Squat", w.name)
        assertEquals(listOf(Block.Sets(3, listOf(120))), w.blocks)
        val phases = play(TimerEngine(Timeline.build(w)), 40_000)
        assertEquals(listOf(null, 120_000L, null, 120_000L, null), phases.map { it.durationMs })
        assertEquals(listOf(1, 1, 2, 2, 3), phases.map { it.round })
        assertTrue(phases.last().isOpenSet)
    }

    @Test
    fun strengthShowsTheSetToDo() {
        val w = assertNotNull(strength.timer(prepSeconds = 0))
        val sets = Timeline.build(w).filter { it.kind == SegmentKind.WORK }.map { w.guideFor(it).single() }
        assertEquals(GuideLine("7", "Zebra Squat", "per side · RPE 7 · 31X1", Target(7, 7, rpe = 7)), sets[0])
        assertEquals("5", sets[1].amount)
        assertEquals(GuideLine("Max", "Zebra Squat", "RPE 10 · 31X1 · load of set 1", Target(null, null, rpe = 10, loadOfSet = 1)), sets[2])
    }

    @Test
    fun circuitGroupsExercisesDoneWithoutRest() {
        val w = assertNotNull(circuit.timer(rounds = 2, prepSeconds = 0))
        assertEquals(listOf(Block.Sets(2, listOf(30, 90), "Round")), w.blocks)
        val works = Timeline.build(w).filter { it.kind == SegmentKind.WORK }
        assertEquals(
            listOf(listOf("Stripe Press"), listOf("Hoof Row", "Savanna Carry"), listOf("Stripe Press"), listOf("Hoof Row", "Savanna Carry")),
            works.map { s -> w.guideFor(s).map { it.name } },
        )
        assertEquals(listOf(0, 1, 0, 1), works.map { it.step })
        assertEquals("Hoof Row, Savanna Carry", works[1].say)
        assertEquals(listOf(30_000L, 90_000L, 30_000L), Timeline.build(w).filter { it.kind == SegmentKind.REST }.map { it.durationMs })
    }

    @Test
    fun aRangeOfSetsLeavesTheChoice() {
        assertEquals(listOf(2, 3), circuit.timerChoices())
        assertEquals(3, (circuit.timer()!!.blocks.single() as Block.Sets).rounds)
        assertEquals(emptyList(), strength.timerChoices())
    }

    @Test
    fun setsWithRestAreTimed() {
        val w = timer("3 Sets", "14/11 Cal Bike (Male/Female)", "6 DB Gallop 45/30", "-rest 90 seconds between sets-")
        assertEquals(listOf(Block.Sets(3, listOf(90), "Set", timed = true)), w.blocks)
        assertEquals(listOf(GuideLine("14/11", "Bike", "cal"), GuideLine("6", "DB Gallop", "20.5/13.5 kg")), w.guide.single().steps.single().map { it.copy(move = null) })
        val engine = TimerEngine(Timeline.build(w))
        play(engine, 50_000)
        val end = engine.snapshot(10_000_000)
        assertTrue(end.finished)
        assertEquals(mapOf(0 to listOf(50_000L, 50_000L, 50_000L)), engine.setTimes(w, end))
        assertEquals(3 * 50_000L + 2 * 90_000L, end.totalElapsedMs)
    }

    @Test
    fun emomTurnsThroughItsExercises() {
        val lines = arrayOf("EMOM (Every Minute on the Minute) x 15-18 min", "1st - 8-10 Hoof Clean", "2nd - 40 sec Zebra Plank", "3rd - 5 Zoo Run")
        assertEquals(listOf(15, 18), section(*lines).timerChoices())
        val w = timer(*lines, rounds = 15)
        assertEquals(listOf(Block.Emom(60, 15)), w.blocks)
        val s = Timeline.build(w)
        assertEquals(listOf("Hoof Clean", "Zebra Plank", "Zoo Run", "Hoof Clean"), s.take(4).map { w.guideFor(it).single().name })
        assertEquals("Zebra Plank", s[1].say)
    }

    @Test
    fun forTimeKnowsItsRounds() {
        val five = timer("5 rounds for time:", "6-10 Stripe Dip", "15/12 Cal Bike (Male/Female)")
        assertEquals(listOf(Block.ForTime(rounds = 5)), five.blocks)
        assertEquals(5, Timeline.build(five).single().targetRounds)

        val two = timer("For Time:", "15-12-9", "Cal Bike", "Hoof Row @21X1 Tempo", "rest 90 sec", "For Time:", "10-5", "Cal Bike")
        assertEquals(listOf(Block.ForTime(rounds = 3), Block.Rest(90), Block.ForTime(rounds = 2)), two.blocks)
        val first = Timeline.build(two).first()
        assertEquals(listOf("15", "15"), two.guideFor(first, counted = 0).map { it.amount })
        assertEquals("9", two.guideFor(first, counted = 2)[0].amount)
        assertEquals("9", two.guideFor(first, counted = 7)[0].amount)
    }

    @Test
    fun laddersGoUpRoundAfterRound() {
        val w = timer(
            "7 min running clock", "2-4-6-8... (add 2 reps per round)", "Tail Tuck",
            "*Between every round of tucks, perform 4 Zoo Step Up (2/side)",
            "Right into", "7 min running clock", "2-4-6-8... (add 2 reps per round)", "Zebra Sit Up",
        )
        assertEquals(listOf(Block.Amrap(420), Block.Amrap(420)), w.blocks)
        val first = Timeline.build(w).first()
        assertEquals("2", w.guideFor(first, 0)[0].amount)
        assertEquals("20", w.guideFor(first, 9)[0].amount)
        assertEquals(GuideLine("4", "Zoo Step Up", "between rounds · 2/side"), w.guideFor(first, 0)[1].copy(move = null))
        assertNull(first.say)
    }

    @Test
    fun everySoOftenAndContinuous() {
        assertEquals(listOf(Block.Emom(150, 5)), timer("Every 2:30 x 5 sets", "20 Zebra Sit Up", "30m/side Savanna Carry").blocks)
        assertEquals(listOf(Block.Amrap(720)), timer("12 min Continuous Clock", "8 Zebra Burpee").blocks)
    }

    @Test
    fun noTimerWithoutARestOrWithUnreadLines() {
        assertNull(section("2-3 Sets", "1. Hoof Taps; 10 reps/side", "2. Tail Stretch; 3 reps/side", title = "Warmup").timer())
        assertNull(section("3 Sets", "14/11 Cal Bike (Male/Female)", "gallop until sunset", "-rest 90 seconds between sets-").timer())
        assertEquals(emptyList(), section("Walk around the zoo.", title = "Active Recovery Work").timerChoices())
    }

    @Test
    fun theShortVersionNamesTheBlocksToSkip() {
        val focus = ProgramSection("A", "Daily Focus Notes", lines = listOf("Zebra Squat", "Stand tall.", "Short on time? Remove Strength Balance or Zebra Conditioning based on your goals."))
        val e = section("12 min Continuous Clock", "8 Zebra Burpee")
        val day = ProgramDay("2026-07-06", 1, listOf(focus, strength, circuit, e))
        assertEquals(listOf(circuit, e), day.skippable)
        assertEquals(emptyList(), day.copy(sections = listOf(strength, circuit)).skippable)
    }

    @Test
    fun restsCanBeMadeLongerOrShorter() {
        val engine = TimerEngine(Timeline.build(assertNotNull(strength.timer(prepSeconds = 0))))
        engine.start(0)
        engine.adjustRest(5_000, 15_000)
        assertNull(engine.snapshot(5_000).segment.durationMs) // a set isn't a rest
        engine.endCurrentSegment(10_000)
        engine.adjustRest(20_000, 15_000)
        assertEquals(125_000L, engine.snapshot(20_000).remainingInSegmentMs)
        assertEquals(135_000L, engine.snapshot(20_000).segment.durationMs)
        engine.adjustRest(20_000, -30_000)
        assertEquals(95_000L, engine.snapshot(20_000).remainingInSegmentMs)
        engine.adjustRest(110_000, -15_000) // 5 s left: ends the rest
        val next = engine.snapshot(110_000)
        assertEquals(2, next.segment.round)
        assertEquals(SegmentKind.WORK, next.segment.kind)
        assertEquals(0L, next.elapsedInSegmentMs)
    }

    @Test
    fun theCountdownFollowsAShortenedRest() {
        val segments = Timeline.build(assertNotNull(strength.timer(prepSeconds = 0)))
        val engine = TimerEngine(segments)
        val cues = CueDetector(segments)
        engine.start(0)
        engine.endCurrentSegment(10_000)
        engine.adjustRest(10_000, -60_000)
        assertEquals(emptyList(), cues.cuesBetween(engine.snapshot(60_000), engine.snapshot(66_000)))
        assertEquals(listOf<Cue>(Cue.Countdown(3)), cues.cuesBetween(engine.snapshot(66_500), engine.snapshot(67_100)))
    }

    @Test
    fun theNextSetIsKnownDuringTheRest() {
        val w = assertNotNull(strength.timer())
        val engine = TimerEngine(Timeline.build(w))
        engine.start(0)
        assertEquals(1, engine.nextWork(engine.snapshot(0))?.round)
        engine.endCurrentSegment(50_000) // the first set, started after the countdown
        assertEquals("5", w.guideFor(assertNotNull(engine.nextWork(engine.snapshot(50_000)))).single().amount)
    }

    @Test
    fun plainTimersAreUnchanged() {
        val w = Workout.default(WorkoutType.FOR_TIME)
        assertEquals("For Time, cap 20:00", w.blocks[0].describe())
        assertEquals(emptyList(), w.guideFor(Timeline.build(w).last()))
        assertEquals("3 rounds, rest 0:30 / 1:30", circuit.timer()!!.blocks[0].describe())
    }

    @Test
    fun workoutsSavedBeforeStillLoadFromJson() {
        val old = """{"name":"For Time","type":"FOR_TIME","blocks":[{"type":"for_time","capSeconds":600}],"prepSeconds":10}"""
        assertEquals(listOf<Block>(Block.ForTime(600)), Json.decodeFromString(Workout.serializer(), old).blocks)
        val w = assertNotNull(circuit.timer(ref = SectionRef("2026-07-06", "Zoo Condition 3x", "D")))
        assertEquals(w, Json.decodeFromString(Workout.serializer(), Json.encodeToString(Workout.serializer(), w)))
    }
}

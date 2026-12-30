package com.gorilla.timer.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Made-up sessions only. */
class ShareTest {
    private val day = "2026-07-13"
    private val track = "Zoo Condition 3x"

    private fun set(
        round: Int, kg: Int?, amount: Int?, name: String = "Zebra Press", at: Long = round * 100_000L, letter: String = "C",
        move: Int = 0, unit: AmountUnit = AmountUnit.REPS, date: String = day, rpe: Int? = null,
    ) = LoggedSet(SetKey(SectionRef(date, track, letter), round, 0, move), name, SetEntry(kg, amount, rpe), unit, at)

    /** Runs the block's own timer, with [counted] rounds timed in each part. */
    private fun run(vararg lines: String, counted: List<Int> = emptyList(), completed: Boolean = true, workMs: Long = 600_000, rounds: Int? = null): ConditioningRun {
        val section = ProgramSection("E", "Zebra Conditioning", lines = lines.toList())
        val times = counted.flatMapIndexed { b, n -> (1..n).map { RoundTime(SectionRef(day, track, "E"), b, it, 60_000) } }
        return ConditioningRun(section, assertNotNull(section.timer(rounds)).blocks, 1_000_000, workMs, completed, times)
    }

    private fun session(logged: List<LoggedSet>, vararg runs: ConditioningRun, women: Boolean = false, from: Long? = null, to: Long? = null) =
        sharedSession(day, track, logged, runs.toList(), women, from, to)

    private fun text(vararg runs: ConditioningRun, women: Boolean = false) = session(emptyList(), *runs, women = women)?.text

    @Test
    fun poundsBecomeHalfKilos() {
        assertEquals(listOf(22.5, 16.0, 24.0, 9.0), listOf(50, 35, 53, 20).map(::kilos))
        assertEquals("5 Zebra Thruster 22.5/16 kg", inKilos("5 Zebra Thruster 50/35"))
        assertEquals("Hoof Tuck (16/9 kg) (Male/Female) or Tail Tuck", inKilos("Hoof Tuck (35/20) (Male/Female) or Tail Tuck"))
        assertEquals("12 Hoof Press @ 24/16 kg (Male/Female)", inKilos("12 Hoof Press @ 53/35# (Male/Female)"))
        assertEquals("40m Hoof Carry (32/24 kg or 24/16 kg) (switch)", inKilos("40m Hoof Carry (70#/53# or 53#/35#) (switch)"))
        assertEquals("Hoof Lunge (22.5/16 kg Male/Female, scale 16/11.5 kg)", inKilos("Hoof Lunge (50/35 Male/Female, scale 35/25)"))
        for (same in listOf("15/12 Cal Bike (Male/Female)", "Row 18/16 Calories (Male/Female)", "12/10 Pull Up", "60 Box Jump 24/20\"", "10 (5/side) Lunge", "1 1/4 Squat")) {
            assertEquals(same, inKilos(same))
        }
    }

    @Test
    fun equalSetsMakeOneLine() {
        val sets = listOf(
            set(1, 60, 10, rpe = 7), set(2, 60, 10, rpe = 8), set(3, 62, 10), set(4, 60, 17),
            set(5, 20, 12, "Dumbbell (DB) Hoof Row", letter = "D"), set(5, null, 40, "Tail Hold", letter = "D", move = 1, unit = AmountUnit.SECONDS),
            set(6, 20, 12, "DB Hoof Row", letter = "D"), set(6, null, 40, "Tail Hold", letter = "D", move = 1, unit = AmountUnit.SECONDS),
            set(1, 99, 1, date = "2026-07-06"),
        )
        assertEquals(
            "2x10 Zebra Press 60kg\n1x10 Zebra Press 62kg\n1x17 Zebra Press 60kg\n2x12 Dumbbell Hoof Row 20kg\n2x40 sec Tail Hold",
            session(sets)?.text,
        )
    }

    @Test
    fun conditioningSetsGoWithTheirLoads() {
        val lines = arrayOf("3 Sets", "15/12 Cal Bike (Male/Female)", "5 DB Gallop 50/35", "24 Double Unders or 36 Single Unders", "-rest 90 seconds between sets-")
        assertEquals("3x15 cal Bike\n3x5 DB Gallop 22.5kg\n3x24 Double Unders", text(run(*lines, counted = listOf(3))))
        assertEquals("2x12 cal Bike\n2x5 DB Gallop 16kg\n2x24 Double Unders", text(run(*lines, counted = listOf(2)), women = true))
    }

    @Test
    fun forTimeAndLadders() {
        assertEquals(
            "1x15 cal Bike\n1x12 cal Bike\n1x9 cal Bike\n1x15 Hoof Row\n1x12 Hoof Row\n1x9 Hoof Row",
            text(run("For Time:", "15-12-9", "Cal Bike", "Hoof Row @21X1 Tempo", counted = listOf(3))),
        )
        assertEquals("5x6 Stripe Dip", text(run("5 rounds for time:", "6-10 Stripe Dip", counted = listOf(5))))
        val ladder = arrayOf("7 min running clock", "2-4-6-8... (add 2 reps per round)", "Tail Tuck (35/20) or Hoof Tuck")
        assertEquals("1x2 Tail Tuck\n1x4 Tail Tuck\n1x6 Tail Tuck", text(run(*ladder, counted = listOf(3))))
        // Rounds not counted: nothing is made up.
        assertEquals(emptyList(), run(*ladder).rounds(women = false))
    }

    @Test
    fun emomStopsWhereItWasStopped() {
        val lines = arrayOf("EMOM x 15-18 min", "1st - 8-10 Hoof Clean", "2nd - 40 sec Zebra Plank", "3rd - 5 Zoo Run")
        assertEquals("5x8 Hoof Clean\n5x40 sec Zebra Plank\n5x5 Zoo Run", text(run(*lines, rounds = 15)))
        assertEquals("2x8 Hoof Clean\n1x40 sec Zebra Plank\n1x5 Zoo Run", text(run(*lines, completed = false, workMs = 250_000)))
    }

    @Test
    fun aDayHasItsLiftsThenItsConditioning() {
        val e = run("3 Sets", "5 DB Gallop 50/35", "-rest 90 seconds between sets-", counted = listOf(3), workMs = 300_000)
        val s = assertNotNull(session(listOf(set(1, 60, 10), set(2, 60, 10)), e, from = 50_000, to = 1_300_000))
        assertEquals("2x10 Zebra Press 60kg\n3x5 DB Gallop 22.5kg", s.text)
        assertEquals("Zebra Press: 2x10x60 kg\nZebra Conditioning\nDB Gallop (load per dumbbell): 3x5x22.5 kg\nRound times: 1:00, 1:00, 1:00", s.notes)
        assertEquals(listOf(1, 2, 1, 2, 3), s.sets.map { it.set.set })
        assertEquals(60_000L to 1_300_000L, s.startMs to s.endMs)
        assertEquals(listOf(1_000_000L, 1_100_000L, 1_200_000L), s.sets.drop(2).map { it.startMs })
        s.sets.zipWithNext { a, b -> assertTrue(a.endMs <= b.startMs) }
        assertTrue(s.sets.all { it.startMs < it.endMs && it.startMs >= s.startMs && it.endMs <= s.endMs })
    }

    @Test
    fun notesGatherTheSetsOfAnExercise() {
        val sets = listOf(
            set(1, 80, 10, rpe = 7), set(2, 100, 10, rpe = 8), set(3, 110, 10),
            set(4, 10, 5, "Strict Bar Dip", letter = "D"), set(5, 8, 10, "Strict Bar Dip", letter = "D"), set(6, 8, 10, "Strict Bar Dip", letter = "D"),
            set(7, null, 12, "Hoof Tap", letter = "D"), set(8, 20, 40, "Tail Hold", letter = "D", unit = AmountUnit.SECONDS),
        )
        val gallop = run("3 Sets", "5 DB Gallop 50/35", "-rest 90 seconds between sets-", counted = listOf(2))
        assertEquals(
            "Zebra Press : 10x80 kg (RPE 7), 10x100 kg (RPE 8), 10x110 kg\nEn alternance : D1, D1, D1, D2, D3\nD1 Strict Bar Dip : 5x+10 kg, 2x10x+8 kg\nD2 Hoof Tap : 12 reps\nD3 Tail Hold : 40 s x 20 kg" +
                "\nZebra Conditioning\nDB Gallop (charge par haltère) : 2x5x22,5 kg\nTemps par tour : 1:00, 1:00",
            sharedSession(day, track, sets, listOf(gallop), false, null, null, french = true)?.notes,
        )
    }

    @Test
    fun theEffortIsInTheNotesOnly() {
        val s = assertNotNull(session(listOf(set(1, 60, 10, rpe = 7), set(2, 60, 10, rpe = 8), set(3, 60, 8, rpe = 9), set(4, 60, 8, rpe = 9))))
        assertEquals("Zebra Press: 2x10x60 kg (RPE 7, 8), 2x8x60 kg (RPE 9)", s.notes)
        assertEquals("2x10 Zebra Press 60kg\n2x8 Zebra Press 60kg", s.text)
        assertEquals("Zebra Press: 10x60 kg (RPE 7), 8x60 kg (RPE 8)", session(listOf(set(1, 60, 10, rpe = 7), set(2, 60, 8, rpe = 8)))?.notes)
    }

    @Test
    fun aCircuitTellsItsOrder() {
        val sets = (1..2).flatMap { r ->
            listOf(
                set(r, 8, 10, "Strict Bar Dip", at = r * 200_000L, letter = "D"),
                LoggedSet(SetKey(SectionRef(day, track, "D"), r, 1), "Incline Dumbbell Hoof Fly", SetEntry(16, 10), loggedAtEpochMs = r * 200_000L + 90_000),
            )
        }
        val s = assertNotNull(session(sets))
        assertEquals("In turn: D1, D2, D1, D2\nD1 Strict Bar Dip: 2x10x+8 kg\nD2 Incline Dumbbell Hoof Fly (load per dumbbell): 2x10x16 kg", s.notes)
        // The cards follow that order, each with its own number.
        assertEquals(listOf("Strict Bar Dip" to 1, "Incline Dumbbell Hoof Fly" to 1, "Strict Bar Dip" to 2, "Incline Dumbbell Hoof Fly" to 2), s.sets.map { it.set.exercise to it.set.set })
        assertEquals(listOf(Movement.OTHER, Movement.WEIGHTLIFTING), s.sets.take(2).map { it.set.movement() })
        assertEquals("2x10 Strict Bar Dip 8kg\n2x10 Incline Dumbbell Hoof Fly 16kg", s.text)
    }

    @Test
    fun roundsTappedByMistakeAreLeftOut() {
        val ladder = run(
            "7 min running clock", "2-4-6-8... (add 2 reps per round)", "Tail Tuck", "Right into",
            "7 min running clock", "2-4-6-8... (add 2 reps per round)", "Zebra Sit Up", counted = listOf(3, 2),
        )
        val mistaken = ladder.copy(times = ladder.times.map { if (it.round > 1) it.copy(ms = 300) else it })
        assertEquals(
            "Zebra Conditioning\nTail Tuck: 2 reps\nZebra Sit Up: 2 reps\nRound times, part 1: 1:00\nRound times, part 2: 1:00",
            session(emptyList(), mistaken)?.notes,
        )
        assertEquals("1x2 Tail Tuck\n1x2 Zebra Sit Up", text(mistaken))
    }

    @Test
    fun whatALoadCounts() {
        assertEquals(LoadMeaning.PER_DUMBBELL, loadMeaning("DB Hoof Row"))
        assertEquals(LoadMeaning.PER_KETTLEBELL, loadMeaning("Kettlebell (KB) Swing"))
        assertEquals(LoadMeaning.ADDED, loadMeaning("Pronated Strict Pull Up"))
        assertEquals(LoadMeaning.ADDED, loadMeaning("Strict Bar Dips"))
        assertEquals(LoadMeaning.TOTAL, loadMeaning("Romanian Deadlift"))
        assertEquals(LoadMeaning.TOTAL, loadMeaning("Zebra Diplomat Press"))
    }

    @Test
    fun setsEndWhenLoggedAndNeverOverlap() {
        val t = 1_000_000L
        val sets = listOf(
            set(1, 60, 10, at = t), set(2, 60, 10, at = t + 160_000),
            set(3, 60, 10, at = t + 170_000), // corrected quickly: less time than ten reps take
            set(1, 20, 5, "Hoof Row", at = t + 400_000, letter = "D"), set(1, 20, 5, "Tail Tuck", at = t + 400_000, letter = "D", move = 1),
        )
        val line = assertNotNull(session(sets, from = t - 60_000, to = t + 500_000))
        assertEquals(t - 40_000 to t, line.sets[0].startMs to line.sets[0].endMs)
        assertEquals(t + 160_000 to t + 170_000, line.sets[2].startMs to line.sets[2].endMs)
        assertEquals(listOf(t + 360_000 to t + 380_000, t + 380_000 to t + 400_000), line.sets.drop(3).map { it.startMs to it.endMs })
    }

    @Test
    fun theSessionHoldsEverySet() {
        val line = assertNotNull(session(listOf(set(1, 60, 10, at = 500_000), set(2, 60, 10, at = 900_000)), from = 480_000, to = 600_000))
        assertEquals(460_000L to 900_000L, line.startMs to line.endMs)
        assertEquals(2, line.sets.size)
        assertEquals(SharedSession("", "", 1, 2, emptyList()), session(emptyList(), from = 1, to = 2))
        assertNull(session(emptyList()))
    }

    @Test
    fun aTimerOpenedAgainLaterDoesNotStretchTheSession() {
        val s = assertNotNull(session(listOf(set(1, 60, 10), set(2, 60, 10)), from = 50_000, to = 9_000_000))
        assertEquals(60_000L to 200_000L, s.startMs to s.endMs)
        // Conditioning whose rounds weren't counted still takes its time.
        val ladder = run("7 min running clock", "2-4-6-8... (add 2 reps per round)", "Tail Tuck", workMs = 420_000)
        assertEquals(1_420_000L, session(listOf(set(1, 60, 10)), ladder)?.endMs)
    }

    @Test
    fun theLoadsTypedReplaceTheProgramOnes() {
        val ladder = run("7 min running clock", "2-4-6-8... (add 2 reps per round)", "Weighted Hanging Knee Tuck (35/20) (Male/Female) or Hoof Tuck", counted = listOf(3))
        val typed = ladder.copy(loads = mapOf(exerciseKey("Weighted Hanging Knee Tuck") to 6))
        val s = assertNotNull(sharedSession(day, track, emptyList(), listOf(typed), false, null, null, french = true))
        assertEquals("Zebra Conditioning\nWeighted Hanging Knee Tuck : 2, 4, 6 reps à +6 kg\nTemps par tour : 1:00, 1:00, 1:00", s.notes)
        assertEquals("1x2 Weighted Hanging Knee Tuck 6kg\n1x4 Weighted Hanging Knee Tuck 6kg\n1x6 Weighted Hanging Knee Tuck 6kg", s.text)
        assertEquals(listOf(6.0, 6.0, 6.0), s.sets.map { it.set.loadKg })
        assertEquals(listOf(Movement.CRUNCH), s.sets.map { it.set.movement() }.distinct())

        val sets = run("3 Sets", "5 DB Gallop 50/35", "8 Hoof Tap", "-rest 90 seconds between sets-", counted = listOf(3))
        val key = exerciseKey("DB Gallop")
        assertEquals("3x5 DB Gallop 22.5kg\n3x8 Hoof Tap", text(sets))
        assertEquals("3x5 DB Gallop 20kg\n3x8 Hoof Tap", text(sets.copy(loads = mapOf(key to 20))))
        assertEquals("3x5 DB Gallop\n3x8 Hoof Tap", text(sets.copy(loads = mapOf(key to 0))))
    }

    @Test
    fun onlyExercisesThatTakeALoadAreAsked() {
        val section = run("3 Sets", "15/12 Cal Bike (Male/Female)", "5 DB Gallop 50/35", "8 Hoof Tap", "24 Double Unders or 36 Single Unders", "-rest 90 seconds between sets-").section
        assertEquals(listOf("DB Gallop" to 22.5, "Hoof Tap" to null), section.loadable(women = false).map { it.exercise to it.loadKg })
        assertEquals(16.0, section.loadable(women = true).first().loadKg)
        assertEquals(emptyList(), ProgramSection("A", "x", lines = listOf("Walk around the zoo.")).loadable(false))
    }

    @Test
    fun aLadderReadsAtAGlance() {
        val ladder = run("7 min running clock", "2-4-6-8... (add 2 reps per round)", "Tail Tuck", counted = listOf(4))
        assertEquals("Zebra Conditioning\nTail Tuck: 2, 4, 6, 8 reps\nRound times: 1:00, 1:00, 1:00, 1:00", session(emptyList(), ladder)?.notes)
    }

    @Test
    fun movementsHealthConnectKnows() {
        fun of(name: String, kg: Double? = 20.0, unit: ShareUnit = ShareUnit.REPS) = SharedSet(name, 10, unit, kg).movement()
        assertEquals(Movement.BENCH_PRESS, of("Incline Barbell Bench Press"))
        assertEquals(Movement.DEADLIFT, of("Split Stance Dumbbell RDL"))
        assertEquals(Movement.LUNGE, of("Zercher Split Squat"))
        assertEquals(Movement.SQUAT, of("Front Squat"))
        assertEquals(Movement.DUMBBELL_ROW, of("Dumbbell (DB) Bent Over Row"))
        assertEquals(Movement.WEIGHTLIFTING, of("Supinated Bent Over Row"))
        assertEquals(Movement.ROWING_MACHINE, of("Row", null, ShareUnit.CALORIES))
        assertEquals(Movement.BIKE, of("Bike", null, ShareUnit.CALORIES))
        assertEquals(Movement.CRUNCH, of("Weighted Hanging Knee Tuck", null))
        assertEquals(Movement.JUMP_ROPE, of("Double Unders", null))
        assertEquals(Movement.PULL_UP, of("Pronated Strict Pull Up", null))
        assertEquals(Movement.SHOULDER_PRESS, of("Back Supported Dumbbell (DB) Press"))
        assertEquals(Movement.OTHER, of("Zebra Gallop", null))
        assertEquals(Movement.WEIGHTLIFTING, of("Zebra Gallop"))
    }
}

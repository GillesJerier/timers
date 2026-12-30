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
        round: Int, kg: Int?, amount: Int?, name: String = "Zebra Press", at: Long = 0, letter: String = "C",
        move: Int = 0, unit: AmountUnit = AmountUnit.REPS, date: String = day, rpe: Int? = null,
    ) = LoggedSet(SetKey(SectionRef(date, track, letter), round, 0, move), name, SetEntry(kg, amount, rpe), unit, at)

    @Test
    fun equalSetsMakeOneLine() {
        val sets = listOf(
            set(1, 60, 10, rpe = 7), set(2, 60, 10, rpe = 8), set(3, 62, 10), set(4, 60, 17),
            set(1, 20, 12, "Dumbbell (DB) Hoof Row", letter = "D"), set(1, null, 40, "Tail Hold", letter = "D", move = 1, unit = AmountUnit.SECONDS),
            set(2, 20, 12, "DB Hoof Row", letter = "D"), set(2, null, 40, "Tail Hold", letter = "D", move = 1, unit = AmountUnit.SECONDS),
            set(1, 24, 30, "Savanna Carry", letter = "E", unit = AmountUnit.METERS),
            set(1, 99, 1, date = "2026-07-06"),
        )
        assertEquals(
            "2x10 Zebra Press 60kg\n1x10 Zebra Press 62kg\n1x17 Zebra Press 60kg\n2x12 Dumbbell Hoof Row 20kg\n2x40 sec Tail Hold\n1x30 m Savanna Carry 24kg",
            workoutText(day, track, sets),
        )
        assertEquals("", workoutText("2026-01-01", track, sets))
    }

    @Test
    fun notesAddTheConditioningTimes() {
        val e = SectionRef(day, track, "E")
        val times = listOf(RoundTime(e, 0, 2, 160_000), RoundTime(e, 0, 1, 156_000), RoundTime(e.copy(date = "2026-07-06"), 0, 1, 1))
        assertEquals("1x10 Zebra Press 60kg\nConditioning: 2:36, 2:40", sessionNotes(day, track, listOf(set(1, 60, 10)), times))
        assertEquals("Conditioning: 2:36, 2:40", sessionNotes(day, track, emptyList(), times))
    }

    @Test
    fun setsEndWhenLoggedAndNeverOverlap() {
        val t = 1_000_000L
        val sets = listOf(
            set(1, 60, 10, at = t), set(2, 60, 10, at = t + 160_000),
            set(3, 60, 10, at = t + 170_000), // corrected quickly: less time than ten reps take
            set(1, 20, 5, "Hoof Row", at = t + 400_000, letter = "D"), set(1, 20, 5, "Tail Tuck", at = t + 400_000, letter = "D", move = 1),
        )
        val line = assertNotNull(sessionTimeline(day, track, sets, t - 60_000, t + 500_000))
        assertEquals(t - 60_000 to t + 500_000, line.startMs to line.endMs)
        assertEquals(t - 40_000 to t, line.sets[0].startMs to line.sets[0].endMs)
        assertEquals(t + 160_000 to t + 170_000, line.sets[2].startMs to line.sets[2].endMs)
        assertEquals(listOf(t + 360_000 to t + 380_000, t + 380_000 to t + 400_000), line.sets.drop(3).map { it.startMs to it.endMs })
        line.sets.zipWithNext { a, b -> assertTrue(a.endMs <= b.startMs) }
        assertTrue(line.sets.all { it.startMs < it.endMs && it.startMs >= line.startMs && it.endMs <= line.endMs })
    }

    @Test
    fun theSessionHoldsEverySet() {
        val line = assertNotNull(sessionTimeline(day, track, listOf(set(1, 60, 10, at = 500_000), set(2, 60, 10, at = 900_000)), 480_000, 600_000))
        assertEquals(460_000L to 900_000L, line.startMs to line.endMs)
        assertEquals(2, line.sets.size)
        assertEquals(SessionTimeline(1, 2, emptyList()), sessionTimeline(day, track, emptyList(), 1, 2))
        assertNull(sessionTimeline(day, track, emptyList(), null, null))
    }

    @Test
    fun movementsHealthConnectKnows() {
        fun of(name: String, kg: Int? = 20) = set(1, kg, 10, name).movement()
        assertEquals(Movement.BENCH_PRESS, of("Incline Barbell Bench Press"))
        assertEquals(Movement.DEADLIFT, of("Split Stance Dumbbell RDL"))
        assertEquals(Movement.LUNGE, of("Zercher Split Squat"))
        assertEquals(Movement.SQUAT, of("Front Squat"))
        assertEquals(Movement.DUMBBELL_ROW, of("Dumbbell (DB) Bent Over Row"))
        assertEquals(Movement.WEIGHTLIFTING, of("Supinated Bent Over Row"))
        assertEquals(Movement.PULL_UP, of("Pronated Strict Pull Up", null))
        assertEquals(Movement.DUMBBELL_FRONT_RAISE, of("DB Front Raise"))
        assertEquals(Movement.OTHER, of("Zebra Gallop", null))
        assertEquals(Movement.WEIGHTLIFTING, of("Zebra Gallop"))
    }
}

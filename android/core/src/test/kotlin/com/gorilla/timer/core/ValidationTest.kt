package com.gorilla.timer.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The weeks and workouts here are made up. */
class ValidationTest {
    private fun day(date: String, n: Int) = ProgramDay(date, n, listOf(ProgramSection("A", "Walk", lines = listOf("Walk around the zoo."))))
    private val good = ProgramWeek("Zoo Condition 3x", 4, (1..7).map { day(LocalDate.of(2026, 7, 5 + it).toString(), it) })

    @Test
    fun everyWorkoutTheAppOffersIsAccepted() {
        for (type in WorkoutType.entries) assertNull(Workout.default(type).problem(), "$type")
        // The largest values the setup screens allow: 6 hours, 999 rounds, a Death by.
        val six = 6 * 60 * 60
        val largest = Workout(
            "Largest", WorkoutType.MIX,
            listOf(
                Block.ForTime(six, 999), Block.Amrap(six), Block.Emom(six, 999), Block.Emom(60, 999, deathBy = true),
                Block.Tabata(six, six, 999), Block.Intervals(List(20) { IntervalItem("Part $it", six) }, 999),
                Block.Sets(999, listOf(90, 90, 120)), Block.Rest(six),
            ),
            prepSeconds = 60,
        )
        assertNull(largest.problem())
    }

    @Test
    fun anEmomOfTwoBillionRoundsIsRefused() {
        assertNotNull(Workout("EMOM", WorkoutType.EMOM, listOf(Block.Emom(60, 2_000_000_000))).problem())
        // Too many phases altogether, though each number is allowed.
        val many = Workout("Intervals", WorkoutType.CUSTOM, listOf(Block.Intervals(List(500) { IntervalItem("Work", 10) }, 999)))
        assertEquals("too many phases", many.problem())
    }

    @Test
    fun negativeOrHugeValuesAreRefused() {
        assertNotNull(Workout("AMRAP", WorkoutType.AMRAP, listOf(Block.Amrap(-1))).problem())
        assertNotNull(Workout("AMRAP", WorkoutType.AMRAP, listOf(Block.Amrap(Int.MAX_VALUE))).problem())
        assertNotNull(Workout("Tabata", WorkoutType.TABATA, listOf(Block.Tabata(rounds = -3))).problem())
        assertNotNull(Workout("AMRAP", WorkoutType.AMRAP, listOf(Block.Amrap()), prepSeconds = -10).problem())
        assertNotNull(sessionProblem(Workout.default(WorkoutType.AMRAP), workMs = -1, rounds = emptyMap()))
        assertNotNull(sessionProblem(Workout.default(WorkoutType.AMRAP), workMs = 600_000, rounds = mapOf(0 to -2)))
        assertNull(sessionProblem(Workout.default(WorkoutType.AMRAP), workMs = 600_000, rounds = mapOf(0 to 12)))
    }

    @Test
    fun weeksThatWouldStopTheHomeScreenAreLeftOut() {
        val badDate = good.copy(days = good.days.map { it.copy(date = "July 6th") })
        val noDays = good.copy(days = emptyList())
        val weeks = ProgramWeeks(listOf(good, badDate, noDays), track = "Zoo Condition 3x")
        // Before: the home screen crashed on each opening.
        assertFailsWith<java.time.format.DateTimeParseException> { ProgramWeeks(listOf(badDate)).weekOf(LocalDate.of(2026, 7, 8)) }
        assertFailsWith<NoSuchElementException> { ProgramWeeks(listOf(noDays)).weekOf(LocalDate.of(2026, 7, 8)) }

        val valid = weeks.valid()
        assertEquals(listOf(good), valid.weeks)
        assertEquals("Zoo Condition 3x", valid.track)
        assertEquals(good, valid.weekOf(LocalDate.of(2026, 7, 8)))
        assertNull(ProgramWeeks(listOf(good)).problem())
        assertNotNull(weeks.problem())
        assertNotNull(good.copy(week = -1).problem())
        assertNotNull(good.copy(days = good.days.map { it.copy(day = 0) }).problem())
    }

    @Test
    fun loggedSetsAndTimesNeedARealDate() {
        val ref = SectionRef("2026-07-06", "Zoo Condition 3x", "C")
        val set = LoggedSet(SetKey(ref, round = 1), "Zebra Squat", SetEntry(loadKg = 60, amount = 5, rpe = 8))
        assertNull(set.problem())
        assertNotNull(set.copy(key = set.key.copy(section = ref.copy(date = "yesterday"))).problem())
        assertNotNull(set.copy(entry = SetEntry(loadKg = -5)).problem())
        assertNull(RoundTime(ref, 0, 1, 95_000).problem())
        assertNotNull(RoundTime(ref.copy(date = ""), 0, 1, 95_000).problem())
        assertNotNull(RoundTime(ref, 0, 1, -1).problem())
        assertNotNull(Workout.default(WorkoutType.AMRAP).copy(section = ref.copy(date = "2026-13-40")).problem())
    }

    @Test
    fun copiesStopPastTheLimit() {
        val bytes = ByteArray(1000) { it.toByte() }
        val out = ByteArrayOutputStream()
        assertEquals(1000L, copyAtMost(ByteArrayInputStream(bytes), out, 1000))
        assertContentEquals(bytes, out.toByteArray())
        assertFailsWith<TooLargeException> { copyAtMost(ByteArrayInputStream(bytes), ByteArrayOutputStream(), 999) }
        assertFailsWith<TooLargeException> { readAtMost(ByteArrayInputStream(ByteArray(200_000)), 100_000) }
        assertContentEquals(bytes, readAtMost(ByteArrayInputStream(bytes), Limits.MAX_FILE_BYTES))
    }
}

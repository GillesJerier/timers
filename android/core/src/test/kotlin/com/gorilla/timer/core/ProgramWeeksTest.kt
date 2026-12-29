package com.gorilla.timer.core

import kotlinx.serialization.json.Json
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Made-up sessions only. */
class ProgramWeeksTest {
    private val july6 = LocalDate.of(2026, 7, 6)
    private val lift = ProgramSection(
        "C", "Strength Intensity",
        lines = listOf("Zebra Squat", "1 Working Set; rest 2 min", "Working Set 1 - 5 reps @31X1 Tempo - RPE 7"),
    )
    private val walk = ProgramSection("A", "Active Recovery Work", lines = listOf("Walk around the zoo."))

    private fun week(start: LocalDate, track: String = "Zoo Condition 3x", number: Int = 1) = ProgramWeek(
        track, number,
        (0..6).map { i ->
            ProgramDay(start.plusDays(i.toLong()).toString(), i + 1, when (i) { 0, 2, 4 -> listOf(lift); 6 -> emptyList(); else -> listOf(walk) })
        },
    )

    @Test
    fun findsTheWeekOfADate() {
        val weeks = ProgramWeeks().with(week(july6))
        assertEquals(july6, weeks.weekOf(july6)?.start)
        assertEquals(july6, weeks.weekOf(july6.plusDays(6))?.start)
        assertNull(weeks.weekOf(july6.minusDays(1)))
        assertNull(weeks.weekOf(july6.plusDays(7)))
    }

    @Test
    fun weeksStayInOrderWhateverTheImportOrder() {
        val weeks = ProgramWeeks().with(week(july6.plusDays(7))).with(week(july6))
        assertEquals(listOf(july6, july6.plusDays(7)), weeks.weeks.map { it.start })
    }

    @Test
    fun theSameDatesAreReplaced() {
        val weeks = ProgramWeeks().with(week(july6)).with(week(july6, track = "Zoo Lift 5x"))
        assertEquals(listOf("Zoo Lift 5x"), weeks.weeks.map { it.track })
        assertEquals("Zoo Lift 5x", weeks.track)
    }

    @Test
    fun proposesTheLastTrackThenTheUsualOneThenTheFirst() {
        val found = listOf("Zoo Lift 5x", ProgramWeeks.DEFAULT_TRACK, "Zoo Condition 3x").map { week(july6, track = it) }
        assertEquals("Zoo Condition 3x", ProgramWeeks(track = "Zoo Condition 3x").preferred(found)?.track)
        assertEquals(ProgramWeeks.DEFAULT_TRACK, ProgramWeeks(track = "Gone").preferred(found)?.track)
        assertEquals("Zoo Lift 5x", ProgramWeeks().preferred(found.take(1))?.track)
        assertNull(ProgramWeeks().preferred(emptyList()))
    }

    @Test
    fun recoveryDaysCanBeLeftOut() {
        val w = week(july6).withoutRecovery()
        assertEquals(listOf(1, 3, 5, 7), w.days.map { it.day })
        assertEquals(july6, w.start)
        assertEquals(july6.plusDays(6), w.end)
    }

    @Test
    fun shortSummaries() {
        assertEquals("1 set", lift.shortSummary())
        assertEquals("2-3 rounds", ProgramSection("D", "x", lines = listOf("2-3 sets", "1. Stripe Press; 6 reps", "rest 90 sec and back to 1.")).shortSummary())
        assertEquals("For time 15-12-9", ProgramSection("E", "x", lines = listOf("For Time", "15-12-9", "Bike")).shortSummary())
    }

    @Test
    fun cutSentencesArePutBackTogether() {
        val long = "The zebra " + "walks ".repeat(12) + "around the"
        val section = ProgramSection("A", "x", lines = listOf(long, "zoo.", "Rest 30 sec", "x 8"))
        assertEquals(listOf("$long zoo.", "Rest 30 sec", "x 8"), section.readableLines())
    }

    @Test
    fun weeksRoundTripThroughJson() {
        val weeks = ProgramWeeks().with(week(july6))
        assertEquals(weeks, Json.decodeFromString(ProgramWeeks.serializer(), Json.encodeToString(ProgramWeeks.serializer(), weeks)))
    }
}

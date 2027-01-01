package com.gorilla.timer.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Made-up sessions only. */
class ProgressTest {
    private fun set(
        date: String, kg: Int?, amount: Int?, rpe: Int? = 9, name: String = "Zebra Squat", round: Int = 1,
        letter: String = "C", step: Int = 0, unit: AmountUnit = AmountUnit.REPS,
    ) = LoggedSet(SetKey(SectionRef(date, "Zoo Condition 3x", letter), round, step), name, SetEntry(kg, amount, rpe), unit)

    @Test
    fun oneRepMaxComesFromShortHardSetsOnly() {
        assertEquals(87, set("2026-07-06", 65, 10).oneRepMax())
        assertEquals(100, set("2026-07-06", 100, 1, rpe = 10).oneRepMax())
        assertNull(set("2026-07-06", 65, 11).oneRepMax())
        assertNull(set("2026-07-06", 65, 10, rpe = 7).oneRepMax())
        assertNull(set("2026-07-06", 65, 10, rpe = null).oneRepMax())
        assertNull(set("2026-07-06", null, 10).oneRepMax())
        assertNull(set("2026-07-06", 20, 10, unit = AmountUnit.SECONDS).oneRepMax())
    }

    @Test
    fun theBestSetWeighsLoadAndReps() {
        val e = listOf(set("2026-07-06", 70, 6), set("2026-07-13", 65, 10), set("2026-07-20", 40, 30)).byExercise().single()
        assertEquals(65, e.best.entry.loadKg)
        assertEquals(listOf("2026-07-06", "2026-07-13", "2026-07-20"), e.sessions.map { it.date })
        // Without load, the most reps.
        assertEquals(12, listOf(set("2026-07-06", null, 12), set("2026-07-13", null, 9)).byExercise().single().best.entry.amount)
        assertEquals(17, listOf(set("2026-07-06", 60, 17), set("2026-07-13", 60, 12)).byExercise().single().best.entry.amount)
    }

    @Test
    fun spellingsOfOneExerciseAreGrouped() {
        val list = listOf(
            set("2026-07-06", 20, 10, name = "Dumbbell (DB) Hoof Row"),
            set("2026-07-13", 22, 10, name = "DB Hoof Row"),
            set("2026-07-08", 60, 5),
        ).byExercise()
        assertEquals(listOf("DB Hoof Row", "Zebra Squat"), list.map { it.name })
        assertEquals(2, list[0].sessions.size)
    }

    @Test
    fun searchTakesWordsInAnyOrder() {
        val list = listOf(
            set("2026-07-06", 20, 10, name = "Dumbbell Hoof Row"), set("2026-07-06", 20, 10, name = "Zebra Press"), set("2026-07-06", 20, 10),
        ).byExercise()
        fun names(q: String) = list.search(q).map { it.name }
        assertEquals(listOf("Dumbbell Hoof Row"), names("row db"))
        assertEquals(listOf("Zebra Press"), names("press"))
        assertEquals(listOf("Zebra Press", "Zebra Squat"), names(" ZEB "))
        assertEquals(listOf("Zebra Squat"), names("squats"))
        assertEquals(3, names("").size)
        assertEquals(emptyList(), names("lion"))
    }

    @Test
    fun theCurveShowsWhatTheExerciseAllows() {
        val lifted = listOf(set("2026-07-06", 60, 10), set("2026-07-06", 60, 15, round = 2), set("2026-07-13", 60, 10, rpe = 7), set("2026-07-20", 65, 10)).byExercise().single().curve()
        assertEquals(ProgressCurve("Estimated 1RM, kg", listOf(CurvePoint("2026-07-06", 80), CurvePoint("2026-07-20", 87))), lifted)
        val circuit = listOf(set("2026-07-06", 20, 12, rpe = null), set("2026-07-13", 22, 12, rpe = null)).byExercise().single().curve()
        assertEquals("Heaviest set, kg" to listOf(20, 22), circuit.title to circuit.points.map { it.value })
        val body = listOf(set("2026-07-06", null, 8, rpe = null)).byExercise().single().curve()
        assertEquals("Most reps" to listOf(8), body.title to body.points.map { it.value })
        assertEquals("Longest set, seconds", listOf(set("2026-07-06", null, 40, rpe = null, unit = AmountUnit.SECONDS)).byExercise().single().curve().title)
        assertEquals(emptyList(), listOf(set("2026-07-06", null, null)).byExercise().single().curve().points)
    }

    @Test
    fun theSummaryOfADay() {
        val day = "2026-07-13"
        val ref = SectionRef(day, "Zoo Condition 3x", "E")
        val sets = listOf(
            set("2026-07-06", 60, 10),
            set(day, 60, 10), set(day, 65, 10, round = 2),
            set(day, 20, 12, name = "Hoof Row", letter = "D", rpe = null), set(day, 20, 30, name = "Savanna Carry", letter = "D", step = 1, unit = AmountUnit.METERS),
        )
        val s = sessionSummary(day, "Zoo Condition 3x", sets, listOf(RoundTime(ref, 0, 1, 150_000), RoundTime(ref, 0, 2, 160_000), RoundTime(ref.copy(date = "2026-07-06"), 0, 1, 1)))
        assertEquals(4, s.setsLogged)
        assertEquals(600 + 650 + 240, s.volumeKg)
        assertEquals(310_000L, s.conditioningMs)
        assertEquals(65, s.best?.entry?.loadKg)
        assertTrue(s.isRecord)
        assertFalse(sessionSummary("2026-07-06", "Zoo Condition 3x", sets, emptyList()).isRecord)
        assertEquals(SessionSummary(0, 0, null, null, false), sessionSummary("2026-01-01", "Zoo Condition 3x", sets, emptyList()))
    }

    @Test
    fun equallingTheBestIsNoRecord() {
        val sets = listOf(set("2026-07-06", 60, 10), set("2026-07-13", 60, 10))
        assertFalse(sessionSummary("2026-07-13", "Zoo Condition 3x", sets, emptyList()).isRecord)
    }

    @Test
    fun csvForASpreadsheet() {
        val csv = trainingCsv(
            listOf(set("2026-07-13", 65, 10, round = 2), set("2026-07-13", 20, 40, rpe = null, name = "Front Hoof, \"Long\" Plank", letter = "D", unit = AmountUnit.SECONDS), set("2026-07-06", null, 12, rpe = null)),
            listOf(RoundTime(SectionRef("2026-07-13", "Zoo Condition 3x", "E"), 1, 1, 150_400)),
        )
        assertEquals(
            listOf(
                "Date,Program,Block,Exercise,Set,Load (kg),Reps,Seconds,Meters,RPE,Estimated 1RM (kg),Round time (s)",
                "2026-07-06,Zoo Condition 3x,C,Zebra Squat,1,,12,,,,,",
                "2026-07-13,Zoo Condition 3x,C,Zebra Squat,2,65,10,,,9,87,",
                "2026-07-13,Zoo Condition 3x,D,\"Front Hoof, \"\"Long\"\" Plank\",1,20,,40,,,,",
                "2026-07-13,Zoo Condition 3x,E,\"Conditioning, part 2\",1,,,,,,,150",
                "",
            ),
            csv.split("\r\n"),
        )
    }

    @Test
    fun csvKeepsTextThatLooksLikeAFormulaAsText() {
        val names = listOf("=HYPERLINK(\"http://zoo.example\",\"Zebra\")", "+Tail Lift", "-rest Walk", "@Savanna Carry", "Zebra - Squat")
        val csv = trainingCsv(names.map { set("2026-07-06", 20, 10, rpe = null, name = it) }, emptyList())
        val exercises = csv.split("\r\n").drop(1).filter { it.isNotEmpty() }.map { it.split(",")[3] }
        assertEquals(
            listOf("\"'=HYPERLINK(\"\"http://zoo.example\"\"", "'+Tail Lift", "'-rest Walk", "'@Savanna Carry", "Zebra - Squat"),
            exercises,
        )
        // A track name is text too; numbers, even negative ones, are left as they are.
        val track = trainingCsv(listOf(set("2026-07-06", -5, 10, rpe = null).let { it.copy(key = it.key.copy(section = it.key.section.copy(track = "=Zoo"))) }))
        assertEquals("2026-07-06,'=Zoo,C,Zebra Squat,1,-5,10,,,,,", track.split("\r\n")[1])
    }
}

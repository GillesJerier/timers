package com.gorilla.timer.core

import kotlinx.serialization.json.Json
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The sessions here are made up: only their layout is the one of the weekly document. */
class ProgramReaderTest {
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

    private fun document(first: String = monday, track: String = "ZOO CONDITION 3x", start: Int = 6): String = buildString {
        appendLine("Zoo Condition 3x")
        appendLine("Monday, July ${start}th, 2026") // the index at the top of the document
        val names = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        names.forEachIndexed { i, name ->
            appendLine("$name, July ${start + i}th, 2026")
            appendLine("Week 4 Day ${i + 1} - Persist $track")
            when (i) {
                0 -> appendLine(first.trimIndent())
                6 -> appendLine("A letter from the zoo keeper.")
                else -> appendLine("A) Active Recovery Work:\nWalk around the zoo.")
            }
        }
    }

    private fun week(first: String = monday) = ProgramReader.read(document(first)).single()
    private fun section(vararg lines: String, title: String = "Zebra Conditioning") =
        ProgramSection("E", title, lines = lines.toList()).parse()

    private fun conditioning(vararg lines: String): List<ConditioningPart> {
        val parsed = section(*lines)
        assertEquals(emptyList(), parsed.unread)
        return (parsed.content as SectionContent.Conditioning).parts
    }

    @Test
    fun readsTheWeek() {
        val w = week()
        assertEquals("Zoo Condition 3x", w.track)
        assertEquals(4, w.week)
        assertEquals(LocalDate.of(2026, 7, 6), w.start)
        assertEquals(LocalDate.of(2026, 7, 12), w.end)
        assertEquals((1..7).toList(), w.days.map { it.day })
        assertEquals(listOf("A", "B", "C", "D", "E"), w.days[0].sections.map { it.letter })
        assertEquals(DayKind.TRAINING, w.days[0].kind)
        assertEquals(DayKind.RECOVERY, w.days[1].kind)
        assertEquals(DayKind.REST, w.days[6].kind)
        assertEquals("Zebra Squat", w.dayOn(LocalDate.of(2026, 7, 6))?.title)
        assertEquals(Span(45, 47), w.days[0].minutes)
        assertEquals(emptyList(), ProgramReader.check(w))
    }

    @Test
    fun readsEveryTrackSeparately() {
        val text = document() + document(track = "ZOO LIFT 5x", first = "A) Active Recovery Work:\nNap.")
        val weeks = ProgramReader.read(text)
        assertEquals(listOf("Zoo Condition 3x", "Zoo Lift 5x"), weeks.map { it.track })
        assertEquals(DayKind.RECOVERY, weeks[1].days[0].kind)
    }

    @Test
    fun readsTheSameWeekWhateverTheLineEnds() {
        val expected = week()
        assertEquals(expected, ProgramReader.read(document().replace("\n", "\r\n")).single())
        assertEquals(expected, ProgramReader.read(document().replace("\n", " \u200B\n\u000C")).single())
    }

    @Test
    fun undoesTheHyphenPdfiumGluesToTheNextLine() {
        val text = "$monday\n        Effort Note:\n        Run like a zebra."
        val expected = week(text)
        val glued = document(text).replace("between sets-\n", "between sets\uFFFE")
        assertTrue('\uFFFE' in glued)
        assertEquals(expected, ProgramReader.read(glued).single())
        // Another reader could drop the hyphen altogether.
        val dropped = ProgramReader.read(glued.replace("\uFFFE", "")).single()
        assertEquals(emptyList(), ProgramReader.check(dropped))
        assertEquals(expected.days[0].sections.last().parse().content, dropped.days[0].sections.last().parse().content)
        assertEquals("Run like a zebra.", expected.days[0].sections.last().parse().note)
    }

    @Test
    fun anotherLayoutGivesNothing() {
        assertEquals(emptyList(), ProgramReader.read("A recipe for zebra cake.\n1. Eat; 2 reps"))
        assertEquals(emptyList(), ProgramReader.read(""))
    }

    @Test
    fun reportsWhatItDoesNotUnderstand() {
        val w = week(monday.replace("6 DB Gallop 45/30", "gallop until sunset"))
        assertEquals(listOf(ReadIssue("2026-07-06", "E", "gallop until sunset")), ProgramReader.check(w))
    }

    @Test
    fun reportsMissingDaysAndSections() {
        val w = week()
        val holes = w.copy(days = w.days.drop(1))
        assertEquals("Days found: 2, 3, 4, 5, 6, 7", ProgramReader.check(holes).single().text)
        assertEquals(w.start, holes.start)
        val first = w.days[0]
        val noWarmup = w.copy(days = listOf(first.copy(sections = first.sections.filter { it.letter != "B" })) + w.days.drop(1))
        assertEquals("Sections found: A, C, D, E", ProgramReader.check(noWarmup).single().text)
    }

    @Test
    fun focusNotes() {
        val focus = week().days[0].sections[0].parse().content as SectionContent.Focus
        assertEquals("Zebra Squat", focus.movement)
        assertEquals("Stand like a zebra. Keep all four hooves on the floor.", focus.cues)
        assertEquals("Remove Strength Balance or Zebra Conditioning based on your goals.", focus.shortVersion)
    }

    @Test
    fun strengthSets() {
        val s = week().days[0].sections[2].parse().content as SectionContent.Strength
        assertEquals("Zebra Squat", s.exercise)
        assertEquals(Span(120, 180), s.restSeconds)
        assertEquals(listOf(PlannedSet(Span(9), tempo = "31X1")), s.warmups)
        assertEquals(PlannedSet(Span(7), perSide = true, tempo = "31X1", rpe = Span(7)), s.sets[0])
        assertEquals(Span(8, 9), s.sets[1].rpe)
        assertNull(s.sets[3].reps)
        assertEquals(1, s.sets[3].loadOfSet)
    }

    @Test
    fun aMissingSetIsReported() {
        val parsed = section(
            "Zebra Squat", "3 Working Sets; rest 2 min",
            "Working Set 1 - 5 reps @31X1 Tempo - RPE 7", "Working Set 2 - 5 reps @31X1 Tempo - RPE 8",
        )
        assertEquals(listOf("2 sets read, 3 announced"), parsed.unread)
    }

    @Test
    fun circuits() {
        val warmup = week().days[0].sections[1].parse().content as SectionContent.Circuit
        assertEquals(Move("Cardio of Choice", seconds = Span(120)), warmup.before)
        assertEquals(Span(2, 3), warmup.rounds)
        assertEquals(Move("Hoof Taps", reps = Span(10), perSide = true), warmup.moves[0])
        assertEquals(Move("Tail Stretch", reps = Span(3), perSide = true, holdSeconds = 5), warmup.moves[1])

        val parsed = week().days[0].sections[3].parse()
        val balance = parsed.content as SectionContent.Circuit
        assertEquals(Move("Stripe Press", reps = Span(6, 8), tempo = "20X0", restSeconds = Span(0)), balance.moves[0])
        assertEquals(Move("Savanna Carry", meters = Span(30), restSeconds = Span(90)), balance.moves[1])
        assertEquals("Pick a load you can carry home.", parsed.note)
    }

    @Test
    fun setsWithRest() {
        val part = (week().days[0].sections[4].parse().content as SectionContent.Conditioning).parts.single()
        assertEquals(PartFormat.SETS, part.format)
        assertEquals(Span(3), part.rounds)
        assertEquals(Span(90), part.restSeconds)
        assertEquals(Move("Bike", calories = Pair2(14, 11)), part.moves[0])
        assertEquals(Move("DB Gallop", reps = Span(6), loadLb = Pair2(45, 30)), part.moves[1])
        assertEquals(Move("Small Hops", reps = Span(40)), part.moves[2].alternative)
    }

    @Test
    fun emomNamesTheMoveOfEachMinute() {
        val part = conditioning("EMOM (Every Minute on the Minute) x 15-18 min", "1st - 8-10 Hoof Clean", "2nd - 40 sec Zebra Plank", "3rd - 5 Zoo Run").single()
        assertEquals(PartFormat.EMOM, part.format)
        assertEquals(Span(900, 1080), part.seconds)
        assertEquals(listOf(1, 2, 3), part.moves.map { it.minute })
        assertEquals(Span(40), part.moves[1].seconds)
    }

    @Test
    fun forTime() {
        val rounds = conditioning("5 rounds for time:", "6-10 Stripe Dip", "15/12 Cal Bike (Male/Female)").single()
        assertEquals(Span(5), rounds.rounds)
        val two = conditioning("For Time:", "15-12-9", "Cal Bike", "Hoof Row @21X1 Tempo", "rest 90 sec", "For Time:", "15-12-9", "Cal Bike")
        assertEquals(2, two.size)
        assertEquals(listOf(15, 12, 9), two[0].repScheme)
        assertEquals(Move("Hoof Row", tempo = "21X1"), two[0].moves[1])
        assertEquals(Span(90), two[0].restSeconds)
    }

    @Test
    fun laddersOnTwoClocks() {
        val parts = conditioning(
            "7 min running clock", "2-4-6-8... (add 2 reps per round)", "Tail Tuck",
            "*Between every round of tucks, perform 4 Zoo Step Up (2/side)",
            "Right into", "7 min running clock", "2-4-6-8... (add 2 reps per round)", "Zebra Sit Up",
        )
        assertEquals(listOf(PartFormat.LADDER, PartFormat.LADDER), parts.map { it.format })
        assertEquals(2, parts[0].repsAddedPerRound)
        assertEquals(Move("Zoo Step Up", reps = Span(4), note = "2/side"), parts[0].betweenRounds)
    }

    @Test
    fun everySoOftenAndContinuous() {
        val every = conditioning("Every 2:30 x 5 sets", "20 Zebra Sit Up", "30m/side Savanna Carry").single()
        assertEquals(150, every.intervalSeconds)
        assertEquals(Move("Savanna Carry", meters = Span(30), perSide = true), every.moves[1])
        assertEquals(PartFormat.CONTINUOUS, conditioning("12 min Continuous Clock", "8 Zebra Burpee").single().format)
    }

    @Test
    fun summaries() {
        assertEquals(
            listOf("Today's coaching cues", "Hoof Taps + Tail Stretch", "4 sets · 31X1 · rest 2:00-3:00", "Stripe Press + Savanna Carry", "3 sets · 3 moves · rest 1:30"),
            week().days[0].sections.map { it.summary() },
        )
        assertEquals("EMOM 15-18 min · 1 move", ProgramSection("E", "x", lines = listOf("EMOM x 15-18 min", "1st - 5 Zoo Run")).summary())
        assertEquals("For time 15-12-9", ProgramSection("E", "x", lines = listOf("For Time", "15-12-9", "Bike")).summary())
    }

    @Test
    fun weekRoundTripsThroughJson() {
        val w = week()
        assertEquals(w, Json.decodeFromString(ProgramWeek.serializer(), Json.encodeToString(ProgramWeek.serializer(), w)))
    }

    @Test
    fun aWeekNumberTooLargeLeavesItsDayOutInsteadOfCrashing() {
        val text = document().replace("Week 4 Day 1 -", "Week 99999999999 Day 1 -")
        val w = ProgramReader.read(text).single()
        assertEquals((2..7).toList(), w.days.map { it.day })
        assertEquals(listOf(ReadIssue(null, null, "Days found: 2, 3, 4, 5, 6, 7")), ProgramReader.check(w))
    }

    @Test
    fun aDayNumberTooLargeLeavesItsDayOut() {
        val w = ProgramReader.read(document().replace("Week 4 Day 3 -", "Week 4 Day 99999999999 -")).single()
        assertEquals(listOf(1, 2, 4, 5, 6, 7), w.days.map { it.day })
    }

    @Test
    fun aSectionLengthTooLargeIsIgnored() {
        val w = week(monday.replace("C) Strength Intensity (15 min):", "C) Strength Intensity (99999999999 min):"))
        assertEquals(null, w.days[0].sections[2].minMinutes)
        assertEquals("C", w.days[0].sections[2].letter)
    }

    @Test
    fun aRepCountTooLargeMakesItsLineUnread() {
        val huge = "Working Set 1 - 99999999999 reps @31X1 Tempo - RPE 7"
        val w = week(monday.replace("Working Set 1 - 7 reps/side @31X1 Tempo - RPE 7", huge))
        val parsed = w.days[0].sections[2].parse()
        assertTrue(huge in parsed.unread)
        assertEquals(3, (parsed.content as SectionContent.Strength).sets.size)
        assertTrue(ProgramReader.check(w).any { it.text == huge })
    }

    @Test
    fun everyNumberTooLargeMakesItsLineUnread() {
        val lines = listOf(
            "99999999999 min running clock",
            "EMOM x 99999999999 min",
            "99999999999 rounds for time",
            "Every 1:30 x 99999999999 sets",
            "99999999999 Sets",
            "-rest 99999999999 seconds between sets-",
            "99999999999/12 Cal Bike",
            "6 DB Gallop 99999999999/30",
            "99999999999 Big Hops or 40 Small Hops",
            "Run 99999999999m",
        )
        for (l in lines) {
            val parsed = section("3 Sets", "14/11 Cal Bike", l)
            assertTrue(l in parsed.unread, "not left unread: $l")
        }
        val circuit = section("99999999999 sets", "1. Stripe Press; 99999999999 reps", "1. Savanna Carry; 30m", "rest 99999999999 sec", title = "Strength Balance")
        assertEquals(3, circuit.unread.size)
        assertEquals(listOf("Savanna Carry"), (circuit.content as SectionContent.Circuit).moves.map { it.name })
        // Still read: the largest number a real line could hold.
        assertEquals(Span(Limits.MAX_NUMBER), (section("${Limits.MAX_NUMBER} Sets", "14/11 Cal Bike").content as SectionContent.Conditioning).parts[0].rounds)
    }
}

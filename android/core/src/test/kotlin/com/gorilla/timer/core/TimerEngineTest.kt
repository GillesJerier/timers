package com.gorilla.timer.core

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimelineTest {
    @Test
    fun tabataHasNoTrailingRest() {
        val segs = Timeline.build(Workout("t", WorkoutType.TABATA, listOf(Block.Tabata(20, 10, 8)), prepSeconds = 10))
        assertEquals(SegmentKind.PREPARE, segs.first().kind)
        assertEquals(1 + 8 + 7, segs.size)
        assertEquals(SegmentKind.WORK, segs.last().kind)
        assertEquals(10_000L + 8 * 20_000L + 7 * 10_000L, segs.sumOf { it.durationMs!! })
    }

    @Test
    fun emomRounds() {
        val segs = Timeline.build(Workout("e", WorkoutType.EMOM, listOf(Block.Emom(60, 5)), prepSeconds = 0))
        assertEquals(5, segs.size)
        assertEquals(listOf(1, 2, 3, 4, 5), segs.map { it.round })
    }

    @Test
    fun forTimeWithoutCapIsOpen() {
        val w = Workout("f", WorkoutType.FOR_TIME, listOf(Block.ForTime(0)), prepSeconds = 0)
        assertNull(Timeline.build(w).single().durationMs)
        assertNull(w.plannedDurationMs())
    }

    @Test
    fun mixChainsBlocks() {
        val w = Workout.default(WorkoutType.MIX, prepSeconds = 0)
        val segs = Timeline.build(w)
        assertEquals(1 + 1 + 10, segs.size)
        assertEquals(listOf(0, 1, 2), segs.map { it.blockIndex }.distinct())
        assertEquals(8 * 60_000L + 2 * 60_000L + 10 * 60_000L, w.plannedDurationMs())
    }

    @Test
    fun workoutRoundTripsThroughJson() {
        val w = Workout.default(WorkoutType.MIX)
        val json = Json.encodeToString(Workout.serializer(), w)
        assertEquals(w, Json.decodeFromString(Workout.serializer(), json))
    }

    @Test
    fun clockFormat() {
        assertEquals("0:00", formatClock(0))
        assertEquals("1:05", formatClock(65_000))
        assertEquals("0:01", formatClock(1, roundUp = true))
        assertEquals("1:00:00", formatClock(3_600_000))
    }
}

class TimerEngineTest {
    private fun tabata() = TimerEngine(
        Timeline.build(Workout("t", WorkoutType.TABATA, listOf(Block.Tabata(20, 10, 2)), prepSeconds = 5)),
    )

    @Test
    fun walksSegmentsFromClock() {
        val e = tabata()
        e.start(1_000)
        assertEquals(0, e.snapshot(1_000).segmentIndex)
        val s = e.snapshot(1_000 + 7_000) // 2 s into first work
        assertEquals(1, s.segmentIndex)
        assertEquals(2_000, s.elapsedInSegmentMs)
        assertEquals(18_000, s.remainingInSegmentMs)
        assertEquals(18_000, s.displayMs)
        assertEquals(2, e.snapshot(1_000 + 26_000).segmentIndex) // rest
        assertTrue(e.snapshot(1_000 + 55_000).finished)
        assertEquals(55_000, e.snapshot(1_000 + 999_000).totalElapsedMs)
    }

    @Test
    fun pauseFreezesTime() {
        val e = tabata()
        e.start(0)
        e.pause(3_000)
        assertEquals(3_000, e.snapshot(60_000).totalElapsedMs)
        assertTrue(e.snapshot(60_000).paused)
        e.resume(60_000)
        assertEquals(4_000, e.snapshot(61_000).totalElapsedMs)
    }

    @Test
    fun openForTimeEndsOnFinish() {
        val e = TimerEngine(Timeline.build(Workout("f", WorkoutType.FOR_TIME, listOf(Block.ForTime(0)), prepSeconds = 0)))
        e.start(0)
        val s = e.snapshot(10 * 60_000)
        assertFalse(s.finished)
        assertEquals(600_000, s.displayMs)
        e.endCurrentSegment(12 * 60_000)
        val done = e.snapshot(20 * 60_000)
        assertTrue(done.finished)
        assertEquals(720_000, done.totalElapsedMs)
    }

    @Test
    fun skipMovesToNextSegment() {
        val e = tabata()
        e.start(0)
        e.endCurrentSegment(2_000) // skip the prep
        val s = e.snapshot(2_000)
        assertEquals(1, s.segmentIndex)
        assertEquals(0, s.elapsedInSegmentMs)
    }

    @Test
    fun blockTimeRunsAcrossTabataIntervals() {
        val e = tabata() // 5 s prep, then work 20 / rest 10 / work 20
        e.start(0)
        val s = e.snapshot(5_000 + 20_000 + 10_000 + 3_000) // 3 s into the second work interval
        assertEquals(3, s.segmentIndex)
        assertTrue(s.segment.tracksRounds)
        assertEquals(33_000, e.elapsedInBlockMs(s))
        assertEquals(5_000, e.segmentStartMs(1))
    }

    @Test
    fun finishNowKeepsTimeDone() {
        val e = tabata()
        e.start(0)
        e.finishNow(12_000)
        val s = e.snapshot(100_000)
        assertTrue(s.finished)
        assertEquals(12_000, s.totalElapsedMs)
        assertEquals(1, s.segmentIndex)
    }
}

class CueDetectorTest {
    private fun run(workout: Workout, stepMs: Long, options: CueOptions = CueOptions()): List<Cue> {
        val segs = Timeline.build(workout)
        val e = TimerEngine(segs)
        val d = CueDetector(segs, options)
        e.start(0)
        val cues = mutableListOf<Cue>()
        var prev: TimerSnapshot? = null
        var t = 0L
        while (true) {
            val s = e.snapshot(t)
            cues += d.cuesBetween(prev, s)
            if (s.finished) break
            prev = s
            t += stepMs
        }
        return cues
    }

    @Test
    fun tabataCuesAreCompleteWithIrregularTicks() {
        val w = Workout("t", WorkoutType.TABATA, listOf(Block.Tabata(20, 10, 2)), prepSeconds = 5)
        for (step in listOf(100L, 333L, 1_000L)) {
            val cues = run(w, step)
            // prep, work, rest, work: 4 segment starts
            assertEquals(4, cues.count { it is Cue.SegmentStarted }, "step $step")
            // 3-2-1 before the end of each of the 4 segments
            assertEquals(4 * 3, cues.count { it is Cue.Countdown }, "step $step")
            assertEquals(1, cues.count { it is Cue.Finished })
            val last = cues.filterIsInstance<Cue.SegmentStarted>().filter { it.lastRound }
            assertEquals(1, last.size)
            assertEquals(2, last.single().segment.round)
        }
    }

    @Test
    fun amrapHalfwayAndMinuteLeft() {
        val cues = run(Workout("a", WorkoutType.AMRAP, listOf(Block.Amrap(10 * 60)), prepSeconds = 0), 250)
        assertEquals(1, cues.count { it == Cue.Halfway })
        assertEquals(1, cues.count { it == Cue.OneMinuteLeft })
    }

    @Test
    fun halfwayForEveryWorkPhaseOfOneMinuteOrMore() {
        val amrap = run(Workout("a", WorkoutType.AMRAP, listOf(Block.Amrap(60)), prepSeconds = 0), 250)
        assertEquals(1, amrap.count { it == Cue.Halfway })
        val emom = run(Workout("e", WorkoutType.EMOM, listOf(Block.Emom(60, 5)), prepSeconds = 0), 250)
        assertEquals(5, emom.count { it == Cue.Halfway })
        val tabata = run(Workout("t", WorkoutType.TABATA, listOf(Block.Tabata(20, 10, 4)), prepSeconds = 0), 250)
        assertEquals(0, tabata.count { it == Cue.Halfway })
    }

    @Test
    fun forTimeAnnouncesMinutes() {
        val cues = run(Workout("f", WorkoutType.FOR_TIME, listOf(Block.ForTime(5 * 60)), prepSeconds = 0), 500)
        assertEquals(listOf(1, 2, 3, 4), cues.filterIsInstance<Cue.MinutesElapsed>().map { it.minutes })
    }

    /** The cues of one rest of [seconds], between two short work phases. */
    private fun restCues(seconds: Int, options: CueOptions = CueOptions()): List<Cue> {
        val w = Workout("m", WorkoutType.MIX, listOf(Block.Amrap(15), Block.Rest(seconds), Block.Amrap(15)), prepSeconds = 0)
        val all = run(w, 250, options)
        val restStart = all.indexOfFirst { it is Cue.SegmentStarted && it.segment.kind == SegmentKind.REST }
        val restEnd = all.indexOfLast { it is Cue.SegmentStarted && it.segment.kind == SegmentKind.WORK }
        return all.subList(restStart, restEnd)
    }

    @Test
    fun restsAnnounceOneMinuteLeftWhenLongerThanOneMinute() {
        assertEquals(1, restCues(90).count { it == Cue.OneMinuteLeft })
        assertEquals(1, restCues(61).count { it == Cue.OneMinuteLeft })
        assertEquals(0, restCues(60).count { it == Cue.OneMinuteLeft })
        assertEquals(0, restCues(90, CueOptions(oneMinuteLeft = false)).count { it == Cue.OneMinuteLeft })
        // Tabata and interval rests are rests too.
        val tabata = run(Workout("t", WorkoutType.TABATA, listOf(Block.Tabata(20, 90, 3)), prepSeconds = 0), 250)
        assertEquals(2, tabata.count { it == Cue.OneMinuteLeft })
    }

    @Test
    fun restsAnnounceTenSecondsLeftWhenLongerThanTenSeconds() {
        assertEquals(1, restCues(90).count { it == Cue.TenSecondsLeft })
        assertEquals(1, restCues(11).count { it == Cue.TenSecondsLeft })
        assertEquals(0, restCues(10).count { it == Cue.TenSecondsLeft })
        assertEquals(0, restCues(90, CueOptions(tenSecondsLeft = false)).count { it == Cue.TenSecondsLeft })
        // One minute first, then ten seconds, then the countdown beeps.
        val order = restCues(90).filter { it == Cue.OneMinuteLeft || it == Cue.TenSecondsLeft || it is Cue.Countdown }
        assertEquals(listOf(Cue.OneMinuteLeft, Cue.TenSecondsLeft, Cue.Countdown(3), Cue.Countdown(2), Cue.Countdown(1)), order)
    }

    @Test
    fun workPhasesDontSayTenSecondsLeft() {
        val cues = run(Workout("a", WorkoutType.AMRAP, listOf(Block.Amrap(5 * 60)), prepSeconds = 0), 250)
        assertEquals(0, cues.count { it == Cue.TenSecondsLeft })
        assertEquals(1, cues.count { it == Cue.OneMinuteLeft })
    }
}

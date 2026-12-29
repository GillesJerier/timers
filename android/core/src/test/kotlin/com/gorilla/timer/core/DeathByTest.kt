package com.gorilla.timer.core

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeathByTest {
    private fun workout(vararg blocks: Block) = Workout("d", WorkoutType.EMOM, blocks.toList(), prepSeconds = 0)
    private val deathBy = Block.Emom(intervalSeconds = 60, rounds = 3, deathBy = true)

    private fun started(vararg blocks: Block) = TimerEngine(Timeline.build(workout(*blocks))).apply { start(0) }

    @Test
    fun goesOnPastTheRoundsSetForThePlainEmom() {
        val s = started(deathBy).snapshot(11 * 60_000 + 20_000)
        assertFalse(s.finished)
        assertEquals(12, s.segment.round)
        assertEquals(40_000, s.displayMs)
    }

    @Test
    fun hasNoPlannedLengthUntilFinished() {
        assertNull(workout(deathBy).plannedDurationMs())
        assertNull(started(deathBy).snapshot(90_000).totalDurationMs)
        assertEquals(3 * 60_000L, workout(deathBy.copy(deathBy = false)).plannedDurationMs())
    }

    @Test
    fun finishEndsTheWholeBlockAndScoresFullRounds() {
        val e = started(deathBy)
        e.endCurrentSegment(5 * 60_000 + 25_000) // gives up in round 6
        val s = e.snapshot(30 * 60_000)
        assertTrue(s.finished)
        assertEquals(325_000, s.totalElapsedMs)
        assertEquals(325_000L, s.totalDurationMs)
        assertEquals(6, s.segment.round)
        assertEquals(mapOf(0 to 5), e.openRoundsDone(s))
    }

    @Test
    fun finishInTheFirstRoundScoresZero() {
        val e = started(deathBy)
        e.endCurrentSegment(20_000)
        assertEquals(mapOf(0 to 0), e.openRoundsDone(e.snapshot(60_000)))
    }

    @Test
    fun stoppingTheWorkoutKeepsTheScore() {
        val e = started(deathBy, Block.Rest(60))
        e.finishNow(130_000)
        val s = e.snapshot(500_000)
        assertTrue(s.finished)
        assertEquals(mapOf(0 to 2), e.openRoundsDone(s))
    }

    @Test
    fun inAMixFinishMovesToTheNextPart() {
        val e = started(deathBy, Block.Rest(60), Block.Amrap(120))
        e.endCurrentSegment(200_000)
        val rest = e.snapshot(201_000)
        assertFalse(rest.finished)
        assertEquals(1, rest.segment.blockIndex)
        assertEquals(1_000, rest.elapsedInSegmentMs)
        assertEquals(200_000L + 60_000 + 120_000, rest.totalDurationMs)
        assertEquals(mapOf(0 to 3), e.openRoundsDone(rest))
        assertTrue(e.snapshot(380_000).finished)
    }

    @Test
    fun pausingDoesNotAddRounds() {
        val e = started(deathBy)
        e.pause(70_000)
        e.resume(400_000)
        val s = e.snapshot(410_000) // 80 s of work
        assertEquals(2, s.segment.round)
        assertEquals(mapOf(0 to 1), e.openRoundsDone(s))
    }

    @Test
    fun everyRoundIsAnnouncedAndNoneIsTheLast() {
        val segs = Timeline.build(workout(deathBy))
        val e = TimerEngine(segs).apply { start(0) }
        val d = CueDetector(segs)
        val cues = mutableListOf<Cue>()
        var prev: TimerSnapshot? = null
        for (t in 0L..230_000L step 250) e.snapshot(t).let { cues += d.cuesBetween(prev, it); prev = it }
        val starts = cues.filterIsInstance<Cue.SegmentStarted>()
        assertEquals(listOf(1, 2, 3, 4), starts.map { it.segment.round })
        assertTrue(starts.none { it.lastRound })
        assertEquals(3 * 3, cues.count { it is Cue.Countdown })
    }

    @Test
    fun emomSavedBeforeDeathByLoadsFromJson() {
        val old = """{"type":"emom","intervalSeconds":90,"rounds":6}"""
        assertEquals<Block>(Block.Emom(90, 6), Json.decodeFromString(Block.serializer(), old))
    }
}

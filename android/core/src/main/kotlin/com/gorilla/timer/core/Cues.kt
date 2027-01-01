package com.gorilla.timer.core

/** Something the app should announce with a sound, voice line or vibration. */
sealed interface Cue {
    data class SegmentStarted(val segment: Segment, val lastRound: Boolean) : Cue
    data class Countdown(val secondsLeft: Int) : Cue
    data object Halfway : Cue
    data object OneMinuteLeft : Cue
    data object TenSecondsLeft : Cue
    data class MinutesElapsed(val minutes: Int) : Cue
    data object Finished : Cue
}

data class CueOptions(
    val countdownSeconds: Int = 3,
    val halfway: Boolean = true,
    val oneMinuteLeft: Boolean = true,
    /** "Ten seconds left" in the rests. */
    val tenSecondsLeft: Boolean = true,
    /** Announce each full minute while a For Time clock counts up. */
    val minuteMarks: Boolean = true,
)

/**
 * Finds the cues crossed between two snapshots. Comparing snapshots (rather than firing on exact
 * ticks) means no cue is missed or doubled however irregular the tick rate is.
 */
class CueDetector(private val segments: List<Segment>, private val options: CueOptions = CueOptions()) {

    fun cuesBetween(prev: TimerSnapshot?, cur: TimerSnapshot): List<Cue> {
        if (!cur.started) return emptyList()
        if (cur.finished) return if (prev?.finished == true) emptyList() else listOf(Cue.Finished)

        val out = mutableListOf<Cue>()
        val seg = cur.segment
        val sameSegment = prev != null && !prev.finished && prev.segmentIndex == cur.segmentIndex
        if (!sameSegment) out += Cue.SegmentStarted(seg, isLastRoundStart(cur.segmentIndex))

        val prevElapsed = if (sameSegment) prev!!.elapsedInSegmentMs else 0L
        val curElapsed = cur.elapsedInSegmentMs
        val duration = seg.durationMs

        if (duration != null) {
            val prevRemaining = duration - prevElapsed
            val curRemaining = duration - curElapsed
            fun crossed(threshold: Long) = prevRemaining > threshold && curRemaining <= threshold

            if (seg.kind == SegmentKind.WORK) {
                // Halfway for every work phase of 1 minute or more, each EMOM minute included.
                if (options.halfway && duration >= 60_000 && crossed(duration / 2)) out += Cue.Halfway
                if (options.oneMinuteLeft && duration >= 180_000 && crossed(60_000)) out += Cue.OneMinuteLeft
            } else if (seg.kind == SegmentKind.REST) {
                // In every rest longer than the time left announced, so never as the rest begins.
                if (options.oneMinuteLeft && duration > 60_000 && crossed(60_000)) out += Cue.OneMinuteLeft
                if (options.tenSecondsLeft && duration > 10_000 && crossed(10_000)) out += Cue.TenSecondsLeft
            }
            for (n in options.countdownSeconds downTo 1) {
                if (n * 1000L < duration && crossed(n * 1000L)) out += Cue.Countdown(n)
            }
        }
        if (seg.countsUp && options.minuteMarks && (!seg.isOpenSet || seg.timed)) {
            val prevMin = prevElapsed / 60_000
            val curMin = curElapsed / 60_000
            val remaining = duration?.let { it - curElapsed }
            // Don't talk over the final countdown of a capped clock.
            if (curMin > prevMin && curMin > 0 && (remaining == null || remaining > 5_000)) {
                out += Cue.MinutesElapsed(curMin.toInt())
            }
        }
        return out
    }

    private fun isLastRoundStart(index: Int): Boolean {
        val seg = segments[index]
        if (seg.kind != SegmentKind.WORK || seg.totalRounds < 2 || seg.round != seg.totalRounds) return false
        val before = segments.getOrNull(index - 1) ?: return true
        return before.blockIndex != seg.blockIndex || before.round != seg.round
    }
}

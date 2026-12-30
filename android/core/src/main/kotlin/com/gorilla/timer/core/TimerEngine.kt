package com.gorilla.timer.core

/** What the clock shows at one instant. */
data class TimerSnapshot(
    val segmentIndex: Int,
    val segment: Segment,
    val elapsedInSegmentMs: Long,
    /** null while in an open (uncapped) segment. */
    val remainingInSegmentMs: Long?,
    val totalElapsedMs: Long,
    /** null when the workout contains an open segment. */
    val totalDurationMs: Long?,
    val started: Boolean,
    val paused: Boolean,
    val finished: Boolean,
) {
    /** The value for the big clock: counts up for For Time, down otherwise. */
    val displayMs: Long
        get() = if (segment.countsUp || remainingInSegmentMs == null) elapsedInSegmentMs else remainingInSegmentMs

    /** Progress of the current segment in 0..1, or null for an open segment. */
    val segmentProgress: Float?
        get() = segment.durationMs?.let { d -> if (d == 0L) 1f else (elapsedInSegmentMs.toFloat() / d).coerceIn(0f, 1f) }
}

/**
 * The timer itself. It stores only timestamps, never counts ticks, so it cannot drift: every
 * [snapshot] is computed from the monotonic clock value passed in ([now], in ms, e.g.
 * SystemClock.elapsedRealtime()). It is not thread-safe; callers serialise access.
 */
class TimerEngine(val segments: List<Segment>) {
    init {
        require(segments.isNotEmpty()) { "A workout needs at least one segment" }
    }

    /** Effective durations: open segments get a length once the athlete ends them. */
    private val durations: MutableList<Long?> = segments.map { it.durationMs }.toMutableList()

    /** Death by blocks not ended yet: until then the total length is unknown. */
    private val openBlocks = segments.filter { it.openRounds }.map { it.blockIndex }.toMutableSet()

    private var startedAt: Long? = null
    private var pausedAt: Long? = null
    private var pausedTotal = 0L
    private var frozenElapsed: Long? = null

    val isStarted get() = startedAt != null
    val isPaused get() = pausedAt != null

    /** @param from the phase to begin with, after the get-ready countdown: the ones before it are skipped. */
    fun start(now: Long, from: Int = 0) {
        if (startedAt != null) return
        for (i in 0 until from.coerceAtMost(segments.lastIndex)) if (segments[i].kind != SegmentKind.PREPARE) durations[i] = 0L
        startedAt = now
    }

    fun pause(now: Long) {
        if (startedAt != null && pausedAt == null && frozenElapsed == null) pausedAt = now
    }

    fun resume(now: Long) {
        val p = pausedAt ?: return
        pausedTotal += now - p
        pausedAt = null
    }

    fun elapsed(now: Long): Long {
        frozenElapsed?.let { return it }
        val s = startedAt ?: return 0L
        return ((pausedAt ?: now) - s - pausedTotal).coerceAtLeast(0L)
    }

    /**
     * Ends the current segment now and moves on: "Finish" on an open For Time, or "Skip" on any
     * other segment. In a Death by it ends the whole block, not just the round. Ending the last
     * segment finishes the workout.
     */
    fun endCurrentSegment(now: Long) {
        if (!isStarted) return
        val snap = snapshot(now)
        if (snap.finished) return
        durations[snap.segmentIndex] = snap.elapsedInSegmentMs
        var last = snap.segmentIndex
        if (snap.segment.openRounds) {
            openBlocks -= snap.segment.blockIndex
            while (last < segments.lastIndex && segments[last + 1].blockIndex == snap.segment.blockIndex) durations[++last] = 0L
        }
        if (last == segments.lastIndex) frozenElapsed = snap.totalElapsedMs
    }

    /**
     * Makes the current rest longer, or shorter when [deltaMs] is negative; shorter than the time
     * already rested ends it. Other phases keep their length.
     */
    fun adjustRest(now: Long, deltaMs: Long) {
        if (!isStarted) return
        val snap = snapshot(now)
        if (snap.finished || snap.segment.kind != SegmentKind.REST) return
        val d = durations[snap.segmentIndex] ?: return
        if (d + deltaMs <= snap.elapsedInSegmentMs) endCurrentSegment(now) else durations[snap.segmentIndex] = d + deltaMs
    }

    /** The next work phase after the current one, or null in the last one. */
    fun nextWork(snapshot: TimerSnapshot): Segment? =
        (snapshot.segmentIndex + 1..segments.lastIndex)
            .firstOrNull { segments[it].kind == SegmentKind.WORK && durations[it] != 0L }
            ?.let { segments[it] }

    /** Work time of each round ended so far in the [Block.Sets] of [workout] that are timed, by block index. */
    fun setTimes(workout: Workout, snapshot: TimerSnapshot): Map<Int, List<Long>> {
        val ended = if (snapshot.finished) snapshot.segmentIndex else snapshot.segmentIndex - 1
        return segments.indices
            .filter { i -> i <= ended && segments[i].isOpenSet && (workout.blocks[segments[i].blockIndex] as? Block.Sets)?.timed == true }
            .groupBy { segments[it].blockIndex }
            .mapValues { (_, sets) -> sets.groupBy { segments[it].round }.values.map { round -> round.sumOf { durations[it] ?: 0L } } }
    }

    /** Stops the whole workout now, keeping the time done so far. */
    fun finishNow(now: Long) {
        if (!isStarted) return
        val snap = snapshot(now)
        if (snap.finished) return
        durations[snap.segmentIndex] = snap.elapsedInSegmentMs
        for (i in snap.segmentIndex + 1..segments.lastIndex) durations[i] = 0L
        openBlocks.clear()
        frozenElapsed = snap.totalElapsedMs
    }

    /** When a segment starts, in ms of workout time (open segments before it count once ended). */
    fun segmentStartMs(index: Int): Long = (0 until index.coerceIn(0, segments.size)).sumOf { durations[it] ?: 0L }

    /** Rounds done in full in each Death by reached so far, by block index: the athlete's score. */
    fun openRoundsDone(snapshot: TimerSnapshot): Map<Int, Int> {
        val done = mutableMapOf<Int, Int>()
        var end = 0L
        for (i in 0..snapshot.segmentIndex) {
            val d = durations[i] ?: break
            end += d
            val seg = segments[i]
            if (!seg.openRounds) continue
            val full = d == seg.durationMs && end <= snapshot.totalElapsedMs
            done[seg.blockIndex] = (done[seg.blockIndex] ?: 0) + if (full) 1 else 0
        }
        return done
    }

    /** Time spent in the block of the current segment, from the start of its first segment. */
    fun elapsedInBlockMs(snapshot: TimerSnapshot): Long {
        val first = segments.indexOfFirst { it.blockIndex == snapshot.segment.blockIndex }
        return snapshot.totalElapsedMs - segmentStartMs(first)
    }

    fun snapshot(now: Long): TimerSnapshot {
        val elapsed = elapsed(now)
        val total = if (openBlocks.isNotEmpty() || durations.any { it == null }) null else durations.sumOf { it!! }
        var cumulative = 0L
        for (i in segments.indices) {
            val d = durations[i]
            if (d == null || elapsed < cumulative + d) {
                val inSeg = elapsed - cumulative
                return TimerSnapshot(
                    segmentIndex = i,
                    // A rest may have been made longer or shorter.
                    segment = if (d == null || d == segments[i].durationMs) segments[i] else segments[i].copy(durationMs = d),
                    elapsedInSegmentMs = inSeg,
                    remainingInSegmentMs = d?.let { it - inSeg },
                    totalElapsedMs = elapsed,
                    totalDurationMs = total,
                    started = isStarted,
                    paused = isPaused,
                    finished = false,
                )
            }
            cumulative += d
        }
        // Past the end: report the last segment that actually ran, completed.
        val lastIndex = durations.indexOfLast { it != 0L }.let { if (it < 0) segments.lastIndex else it }
        val lastDuration = durations[lastIndex] ?: 0L
        return TimerSnapshot(
            segmentIndex = lastIndex,
            segment = segments[lastIndex],
            elapsedInSegmentMs = lastDuration,
            remainingInSegmentMs = 0L,
            totalElapsedMs = cumulative,
            totalDurationMs = total,
            started = isStarted,
            paused = false,
            finished = true,
        )
    }
}

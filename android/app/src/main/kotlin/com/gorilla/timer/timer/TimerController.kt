package com.gorilla.timer.timer

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.gorilla.timer.core.Cue
import com.gorilla.timer.core.CueDetector
import com.gorilla.timer.core.LoggedSet
import com.gorilla.timer.core.RoundTime
import com.gorilla.timer.core.Segment
import com.gorilla.timer.core.SegmentKind
import com.gorilla.timer.core.Timeline
import com.gorilla.timer.core.TimerEngine
import com.gorilla.timer.core.TimerSnapshot
import com.gorilla.timer.core.Workout
import com.gorilla.timer.core.resumeIndex
import com.gorilla.timer.data.HistoryEntry
import com.gorilla.timer.data.Storage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Everything the timer screen needs to draw one frame. */
data class TimerState(
    val workout: Workout,
    val snapshot: TimerSnapshot,
    /** Round split times (ms since the block started) by block index, for blocks counted by hand. */
    val roundSplits: Map<Int, List<Long>>,
    /** Full rounds done in each Death by, by block index. */
    val openRoundsDone: Map<Int, Int> = emptyMap(),
    /** The work phase after the current one. */
    val nextWork: Segment? = null,
    /** Work time of each set done, by block index, where it is a result (conditioning). */
    val setTimes: Map<Int, List<Long>> = emptyMap(),
) {
    val roundsInCurrentBlock: Int get() = roundSplits[snapshot.segment.blockIndex]?.size ?: 0
}

/**
 * The one running workout of the app. The UI calls the commands; [TimerService] drives [tick]
 * while a workout runs, so time keeps flowing with the screen off.
 */
object TimerController {
    private lateinit var appContext: Context
    private lateinit var storage: Storage

    private var engine: TimerEngine? = null
    private var detector: CueDetector? = null
    private var workout: Workout? = null
    private var lastSnapshot: TimerSnapshot? = null
    private var startedAtEpochMs = 0L
    private var historySaved = false
    private val splits = mutableMapOf<Int, MutableList<Long>>()

    /** Called once a workout is over and in the history, with the times of its rounds if it is part of a session. */
    var onSaved: ((Workout, List<RoundTime>) -> Unit)? = null

    private val _state = MutableStateFlow<TimerState?>(null)
    val state: StateFlow<TimerState?> = _state.asStateFlow()

    fun init(context: Context, storage: Storage) {
        appContext = context.applicationContext
        this.storage = storage
    }

    private fun now() = SystemClock.elapsedRealtime()

    @Synchronized
    fun start(workout: Workout, logged: List<LoggedSet> = emptyList()) {
        val segments = Timeline.build(workout)
        if (segments.isEmpty()) return
        val e = TimerEngine(segments)
        this.workout = workout
        engine = e
        detector = CueDetector(segments, storage.settings.value.cueOptions())
        lastSnapshot = null
        historySaved = false
        splits.clear()
        startedAtEpochMs = System.currentTimeMillis()
        // A block left half-way goes on from the first set not logged.
        e.start(now(), from = workout.resumeIndex(segments, logged))
        publish(e.snapshot(now()))
        ContextCompat.startForegroundService(appContext, Intent(appContext, TimerService::class.java))
    }

    @Synchronized
    fun togglePause() {
        val e = engine ?: return
        if (e.isPaused) e.resume(now()) else e.pause(now())
        publish(e.snapshot(now()))
    }

    /** Skips the current phase, or finishes an uncapped For Time or a Death by. */
    @Synchronized
    fun endSegment() {
        val e = engine ?: return
        e.endCurrentSegment(now())
        publish(e.snapshot(now()))
    }

    /** Makes the current rest longer or shorter. */
    @Synchronized
    fun adjustRest(deltaMs: Long) {
        val e = engine ?: return
        e.adjustRest(now(), deltaMs)
        publish(e.snapshot(now()))
    }

    /** One more round of a block whose rounds are known; the last one ends the block. */
    @Synchronized
    fun roundDone() {
        val e = engine ?: return
        val seg = e.snapshot(now()).segment
        addRound()
        if (seg.targetRounds > 0 && (splits[seg.blockIndex]?.size ?: 0) >= seg.targetRounds) endSegment()
    }

    /** Ends the workout early but keeps it (and saves it to history). */
    @Synchronized
    fun finishNow() {
        val e = engine ?: return
        e.finishNow(now())
        publish(e.snapshot(now()))
    }

    @Synchronized
    fun addRound() {
        val e = engine ?: return
        val snap = e.snapshot(now())
        if (snap.finished || !snap.segment.tracksRounds) return
        // Split times run from the start of the block, so they stay right across a Tabata's intervals.
        splits.getOrPut(snap.segment.blockIndex) { mutableListOf() } += e.elapsedInBlockMs(snap)
        publish(snap)
    }

    @Synchronized
    fun removeRound() {
        val e = engine ?: return
        val snap = e.snapshot(now())
        splits[snap.segment.blockIndex]?.removeLastOrNull()
        publish(snap)
    }

    /** Throws the workout away and stops the service. */
    @Synchronized
    fun reset() {
        engine = null
        workout = null
        detector = null
        lastSnapshot = null
        splits.clear()
        _state.value = null
        appContext.stopService(Intent(appContext, TimerService::class.java))
    }

    /** Called by the service loop: advances the state and returns the cues to play. */
    @Synchronized
    fun tick(): List<Cue> {
        val e = engine ?: return emptyList()
        val snap = e.snapshot(now())
        val cues = if (snap.paused) emptyList() else detector?.cuesBetween(lastSnapshot, snap).orEmpty()
        lastSnapshot = snap
        publish(snap)
        if (snap.finished) saveHistory(snap)
        return cues
    }

    private fun publish(snap: TimerSnapshot) {
        val w = workout ?: return
        val e = engine ?: return
        _state.value = TimerState(w, snap, splits.mapValues { it.value.toList() }, e.openRoundsDone(snap), e.nextWork(snap), e.setTimes(w, snap))
    }

    private fun roundTimes(w: Workout, snap: TimerSnapshot): List<RoundTime> {
        val section = w.section ?: return emptyList()
        // Rounds counted by hand are kept as split times: turn them into lengths.
        val counted = splits.mapValues { (_, s) -> s.mapIndexed { i, t -> t - (s.getOrNull(i - 1) ?: 0L) } }
        return (counted + engine?.setTimes(w, snap).orEmpty()).flatMap { (block, times) ->
            times.mapIndexed { i, ms -> RoundTime(section, block, i + 1, ms) }
        }
    }

    private fun saveHistory(snap: TimerSnapshot) {
        if (historySaved) return
        historySaved = true
        val w = workout ?: return
        val segments = engine?.segments ?: return
        val prepMs = segments.firstOrNull()?.takeIf { it.kind == SegmentKind.PREPARE }?.durationMs ?: 0L
        val workMs = (snap.totalElapsedMs - prepMs).coerceAtLeast(0L)
        if (workMs < 1_000) return // stopped during the countdown: nothing worth keeping
        // A Death by has no planned end: stopping in the last one is how it is completed.
        val completed = segments.last().let { last ->
            (last.openRounds && snap.segment.blockIndex == last.blockIndex) ||
                snap.segmentIndex == segments.lastIndex && snap.elapsedInSegmentMs == (last.durationMs ?: snap.elapsedInSegmentMs)
        }
        storage.addHistory(
            HistoryEntry(
                startedAtEpochMs = startedAtEpochMs,
                // What to do is in the imported week already: no need to keep it twice.
                workout = w.copy(guide = emptyList()),
                workMs = workMs,
                rounds = splits.mapValues { it.value.size } + engine?.openRoundsDone(snap).orEmpty(),
                completed = completed,
            ),
        )
        onSaved?.invoke(w, roundTimes(w, snap))
    }
}

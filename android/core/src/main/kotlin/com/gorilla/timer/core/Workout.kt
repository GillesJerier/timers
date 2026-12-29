package com.gorilla.timer.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The workout formats offered on the home screen. */
enum class WorkoutType { FOR_TIME, AMRAP, EMOM, TABATA, CUSTOM, MIX }

/** One piece of a workout. A single-mode workout has one block; a MIX workout chains several. */
@Serializable
sealed interface Block {
    /** Counts up. [capSeconds] = 0 means no time cap: the athlete taps "Finish". */
    @Serializable
    @SerialName("for_time")
    data class ForTime(val capSeconds: Int = 0) : Block

    /** As Many Rounds As Possible: counts down from [durationSeconds]. */
    @Serializable
    @SerialName("amrap")
    data class Amrap(val durationSeconds: Int = 10 * 60) : Block

    /**
     * Every [intervalSeconds] for [rounds] rounds. With [deathBy] the rounds keep coming until the
     * athlete taps "Finish"; [rounds] is then unused, and kept for when it is switched off again.
     */
    @Serializable
    @SerialName("emom")
    data class Emom(val intervalSeconds: Int = 60, val rounds: Int = 10, val deathBy: Boolean = false) : Block

    /** Work / rest repeated [rounds] times. */
    @Serializable
    @SerialName("tabata")
    data class Tabata(val workSeconds: Int = 20, val restSeconds: Int = 10, val rounds: Int = 8) : Block

    /** Any list of labelled intervals, repeated [rounds] times. */
    @Serializable
    @SerialName("intervals")
    data class Intervals(val items: List<IntervalItem> = DEFAULT_ITEMS, val rounds: Int = 3) : Block

    /** A plain rest, used between parts of a MIX workout. */
    @Serializable
    @SerialName("rest")
    data class Rest(val seconds: Int = 60) : Block

    companion object {
        val DEFAULT_ITEMS = listOf(
            IntervalItem("Work", 40, rest = false),
            IntervalItem("Rest", 20, rest = true),
        )
    }
}

@Serializable
data class IntervalItem(val label: String, val seconds: Int, val rest: Boolean = false)

@Serializable
data class Workout(
    val name: String,
    val type: WorkoutType,
    val blocks: List<Block>,
    /** "3-2-1-GO" lead-in before the first block. */
    val prepSeconds: Int = 10,
) {
    companion object {
        fun default(type: WorkoutType, prepSeconds: Int = 10): Workout = when (type) {
            WorkoutType.FOR_TIME -> Workout("For Time", type, listOf(Block.ForTime(capSeconds = 20 * 60)), prepSeconds)
            WorkoutType.AMRAP -> Workout("AMRAP", type, listOf(Block.Amrap()), prepSeconds)
            WorkoutType.EMOM -> Workout("EMOM", type, listOf(Block.Emom()), prepSeconds)
            WorkoutType.TABATA -> Workout("Tabata", type, listOf(Block.Tabata()), prepSeconds)
            WorkoutType.CUSTOM -> Workout("Custom", type, listOf(Block.Intervals()), prepSeconds)
            WorkoutType.MIX -> Workout(
                "Mix", type,
                listOf(Block.Amrap(8 * 60), Block.Rest(2 * 60), Block.Emom(60, 10)),
                prepSeconds,
            )
        }
    }
}

/** Human-readable one-line summary, e.g. "AMRAP 10:00" or "Tabata 8 × 0:20/0:10". */
fun Block.describe(): String = when (this) {
    is Block.ForTime -> if (capSeconds > 0) "For Time, cap ${formatClock(capSeconds * 1000L)}" else "For Time, no cap"
    is Block.Amrap -> "AMRAP ${formatClock(durationSeconds * 1000L)}"
    is Block.Emom -> if (deathBy) "Death by, every ${formatClock(intervalSeconds * 1000L)}" else "EMOM ${rounds} × ${formatClock(intervalSeconds * 1000L)}"
    is Block.Tabata -> "Tabata $rounds × ${formatClock(workSeconds * 1000L)}/${formatClock(restSeconds * 1000L)}"
    is Block.Intervals -> "Intervals $rounds × ${items.size} parts"
    is Block.Rest -> "Rest ${formatClock(seconds * 1000L)}"
}

/** Total planned length in ms, or null when a block has no fixed end (For Time without cap, Death by). */
fun Workout.plannedDurationMs(): Long? {
    val segments = Timeline.build(this)
    if (segments.any { it.durationMs == null || it.openRounds }) return null
    return segments.sumOf { it.durationMs!! }
}

/** Formats ms as M:SS, or H:MM:SS past an hour. Rounds up so a countdown shows 0:01 until it ends. */
fun formatClock(ms: Long, roundUp: Boolean = false): String {
    val totalSeconds = if (roundUp) (ms + 999) / 1000 else ms / 1000
    val s = (totalSeconds.coerceAtLeast(0))
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

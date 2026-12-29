package com.gorilla.timer.core

import kotlinx.serialization.Serializable

/** The last values entered in each mode's setup screen, by [WorkoutType] name. Immutable. */
@Serializable
data class LastSetups(val blocks: Map<String, List<Block>> = emptyMap()) {

    /** The mode as it was last set up, or its default the first time (or if every part was removed). */
    fun workoutFor(type: WorkoutType, prepSeconds: Int): Workout {
        val default = Workout.default(type, prepSeconds)
        val last = blocks[type.name]?.takeIf { it.isNotEmpty() } ?: return default
        return default.copy(blocks = last)
    }

    /**
     * Remembers [workout] for its mode. A preset ([presetId] not null) has its own values, so it
     * leaves the mode's last setup alone.
     */
    fun remember(workout: Workout, presetId: String?): LastSetups =
        if (presetId != null) this else LastSetups(blocks + (workout.type.name to workout.blocks))
}

package com.gorilla.timer.core

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class LastSetupsTest {
    /** One setup per mode, each different from the mode's default. */
    private val edited: Map<WorkoutType, List<Block>> = mapOf(
        WorkoutType.FOR_TIME to listOf(Block.ForTime(capSeconds = 0)),
        WorkoutType.AMRAP to listOf(Block.Amrap(durationSeconds = 7 * 60)),
        WorkoutType.EMOM to listOf(Block.Emom(intervalSeconds = 90, rounds = 6, deathBy = true)),
        WorkoutType.TABATA to listOf(Block.Tabata(workSeconds = 30, restSeconds = 15, rounds = 5)),
        WorkoutType.CUSTOM to listOf(Block.Intervals(listOf(IntervalItem("Row", 45), IntervalItem("Easy", 75, rest = true)), rounds = 4)),
        WorkoutType.MIX to listOf(Block.ForTime(), Block.Rest(90), Block.ForTime(), Block.Rest(90), Block.ForTime()),
    )

    private fun LastSetups.with(type: WorkoutType, blocks: List<Block>, presetId: String? = null) =
        remember(Workout.default(type).copy(blocks = blocks), presetId)

    @Test
    fun firstTimeOpensWithTheDefault() {
        for (type in WorkoutType.entries) {
            assertEquals(Workout.default(type, 10), LastSetups().workoutFor(type, 10), type.name)
        }
    }

    @Test
    fun everyModeReopensWithItsOwnLastValues() {
        assertEquals(WorkoutType.entries.toSet(), edited.keys, "a mode is missing from this test")
        val setups = edited.entries.fold(LastSetups()) { s, (type, blocks) -> s.with(type, blocks) }
        for ((type, blocks) in edited) assertEquals(blocks, setups.workoutFor(type, 10).blocks, type.name)
    }

    @Test
    fun latestValuesReplaceEarlierOnes() {
        val setups = LastSetups()
            .with(WorkoutType.EMOM, listOf(Block.Emom(60, 12)))
            .with(WorkoutType.EMOM, listOf(Block.Emom(120, 5)))
        assertEquals(listOf<Block>(Block.Emom(120, 5)), setups.workoutFor(WorkoutType.EMOM, 10).blocks)
    }

    @Test
    fun editingAPresetLeavesTheModeAlone() {
        val setups = LastSetups()
            .with(WorkoutType.AMRAP, listOf(Block.Amrap(300)))
            .with(WorkoutType.AMRAP, listOf(Block.Amrap(1200)), presetId = "cindy")
        assertEquals(listOf<Block>(Block.Amrap(300)), setups.workoutFor(WorkoutType.AMRAP, 10).blocks)
    }

    @Test
    fun emptiedMixReopensWithTheDefault() {
        val setups = LastSetups().with(WorkoutType.MIX, emptyList())
        assertEquals(Workout.default(WorkoutType.MIX, 10), setups.workoutFor(WorkoutType.MIX, 10))
    }

    @Test
    fun nameAndCountdownAreNotCarriedOver() {
        val named = Workout("My EMOM", WorkoutType.EMOM, listOf(Block.Emom(45, 8)), prepSeconds = 3)
        val reopened = LastSetups().remember(named, presetId = null).workoutFor(WorkoutType.EMOM, 20)
        assertEquals("EMOM", reopened.name)
        assertEquals(20, reopened.prepSeconds)
    }

    @Test
    fun lastValuesRoundTripThroughJson() {
        val setups = edited.entries.fold(LastSetups()) { s, (type, blocks) -> s.with(type, blocks) }
        val text = Json.encodeToString(LastSetups.serializer(), setups)
        assertEquals(setups, Json.decodeFromString(LastSetups.serializer(), text))
    }
}

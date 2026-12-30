package com.gorilla.timer.core

enum class SegmentKind { PREPARE, WORK, REST }

/**
 * One continuous phase of the timer: the clock shows one phase at a time.
 *
 * @param durationMs length of the phase, or null for an open phase (For Time without cap, set)
 *   that only ends when the athlete taps "Finish".
 * @param countsUp true when the big clock should count up (For Time) rather than down.
 * @param tracksRounds true when the athlete counts their own rounds with the "+1 round" button.
 * @param openRounds true when the rounds of this block go on until the athlete taps "Finish"
 *   (Death by); [totalRounds] is then 0.
 */
data class Segment(
    val kind: SegmentKind,
    val durationMs: Long?,
    val label: String,
    val blockIndex: Int,
    val blockCount: Int,
    val round: Int,
    val totalRounds: Int,
    val countsUp: Boolean = false,
    val tracksRounds: Boolean = false,
    val openRounds: Boolean = false,
    /** Rounds known in advance in a block counted by hand; 0 when they aren't. */
    val targetRounds: Int = 0,
    /** Which work phase of its block this is, from 0; for a rest, the one before it. */
    val workIndex: Int = 0,
    /** In [Block.Sets], the exercise of the round, from 0. */
    val step: Int = 0,
    /** The exercises to read aloud, in a block where they change from one phase to the next. */
    val say: String? = null,
    /** The time of this set is a result, so its minutes are worth announcing. */
    val timed: Boolean = false,
) {
    /** A set the athlete ends by hand, then usually rests. */
    val isOpenSet: Boolean get() = kind == SegmentKind.WORK && durationMs == null && !tracksRounds
}

object Timeline {
    /** Where a Death by stops by itself: far beyond what anyone can do, one more rep each round. */
    const val MAX_OPEN_ROUNDS = 200

    /** Expands a workout into the ordered phases the clock walks through. */
    fun build(workout: Workout): List<Segment> {
        val out = mutableListOf<Segment>()
        val blockCount = workout.blocks.size
        if (workout.prepSeconds > 0) {
            out += Segment(SegmentKind.PREPARE, workout.prepSeconds * 1000L, "Get ready", -1, blockCount, 0, 0)
        }
        workout.blocks.forEachIndexed { index, block ->
            out += guided(segmentsFor(block, index, blockCount), workout.guide.getOrNull(index))
        }
        return out.filter { it.durationMs == null || it.durationMs > 0 }
    }

    /** Numbers the work phases and, when the exercises change, says which ones each phase holds. */
    private fun guided(segments: List<Segment>, guide: BlockGuide?): List<Segment> {
        val spoken = guide?.steps.orEmpty().map { step -> step.joinToString(", ") { it.name.replace(PARENTHESES, "") } }
        val changes = spoken.distinct().size > 1
        var works = 0
        return segments.map { s ->
            if (s.kind != SegmentKind.WORK) return@map s.copy(workIndex = (works - 1).coerceAtLeast(0))
            val i = works++
            s.copy(workIndex = i, say = if (changes && !s.tracksRounds) spoken[i % spoken.size] else null)
        }
    }

    private val PARENTHESES = Regex("""\s*\([^)]*\)""")

    private fun segmentsFor(block: Block, index: Int, blockCount: Int): List<Segment> = when (block) {
        is Block.ForTime -> listOf(
            Segment(
                SegmentKind.WORK,
                if (block.capSeconds > 0) block.capSeconds * 1000L else null,
                "For Time", index, blockCount, 1, 1,
                countsUp = true, tracksRounds = true, targetRounds = block.rounds,
            ),
        )
        is Block.Amrap -> listOf(
            Segment(SegmentKind.WORK, block.durationSeconds * 1000L, "AMRAP", index, blockCount, 1, 1, tracksRounds = true),
        )
        is Block.Emom -> if (block.deathBy) {
            (1..MAX_OPEN_ROUNDS).map { r ->
                Segment(SegmentKind.WORK, block.intervalSeconds * 1000L, "Death by", index, blockCount, r, 0, openRounds = true)
            }
        } else {
            (1..block.rounds).map { r ->
                Segment(SegmentKind.WORK, block.intervalSeconds * 1000L, "EMOM", index, blockCount, r, block.rounds)
            }
        }
        is Block.Tabata -> (1..block.rounds).flatMap { r ->
            buildList {
                add(Segment(SegmentKind.WORK, block.workSeconds * 1000L, "Work", index, blockCount, r, block.rounds, tracksRounds = true))
                // No rest after the very last work interval of the block.
                if (r < block.rounds) {
                    add(Segment(SegmentKind.REST, block.restSeconds * 1000L, "Rest", index, blockCount, r, block.rounds))
                }
            }
        }
        is Block.Intervals -> (1..block.rounds).flatMap { r ->
            block.items.mapIndexedNotNull { i, item ->
                val isLastOfAll = r == block.rounds && i == block.items.lastIndex
                if (item.rest && isLastOfAll) null
                else Segment(
                    if (item.rest) SegmentKind.REST else SegmentKind.WORK,
                    item.seconds * 1000L,
                    item.label.ifBlank { if (item.rest) "Rest" else "Work" },
                    index, blockCount, r, block.rounds,
                )
            }
        }
        is Block.Sets -> (1..block.rounds).flatMap { r ->
            block.restSeconds.flatMapIndexed { i, rest ->
                val last = r == block.rounds && i == block.restSeconds.lastIndex
                listOfNotNull(
                    Segment(SegmentKind.WORK, null, block.unit, index, blockCount, r, block.rounds, countsUp = true, step = i, timed = block.timed),
                    // No rest after the very last set: the next block brings its own.
                    if (last) null else Segment(SegmentKind.REST, rest * 1000L, "Rest", index, blockCount, r, block.rounds, step = i),
                )
            }
        }
        is Block.Rest -> listOf(
            Segment(SegmentKind.REST, block.seconds * 1000L, "Rest", index, blockCount, 1, 1),
        )
    }
}

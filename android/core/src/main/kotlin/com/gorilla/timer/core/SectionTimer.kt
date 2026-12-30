package com.gorilla.timer.core

import kotlin.math.roundToInt

/**
 * The timer of a block of the program, ready to start, with what to do in each phase. Null when the
 * block has nothing to time (notes, warmup, stretches) or holds lines the parser didn't understand:
 * a wrong timer would be worse than none.
 *
 * @param rounds one of [timerChoices], when the program leaves a choice; by default the most.
 */
fun ProgramSection.timer(rounds: Int? = null, ref: SectionRef? = null, prepSeconds: Int = 10): Workout? {
    val parsed = parse()
    if (parsed.unread.isNotEmpty()) return null
    val parts: List<TimedBlock> = when (val c = parsed.content) {
        is SectionContent.Strength -> listOfNotNull(c.toBlock())
        is SectionContent.Circuit -> listOfNotNull(c.toBlock(rounds))
        is SectionContent.Conditioning -> c.toBlocks(rounds) ?: return null
        else -> emptyList()
    }
    if (parts.isEmpty()) return null
    val name = (parsed.content as? SectionContent.Strength)?.exercise ?: title
    val type = if (parts.size > 1) WorkoutType.MIX else when (parts[0].block) {
        is Block.ForTime -> WorkoutType.FOR_TIME
        is Block.Amrap -> WorkoutType.AMRAP
        is Block.Emom -> WorkoutType.EMOM
        else -> WorkoutType.CUSTOM
    }
    return Workout(name, type, parts.map { it.block }, prepSeconds, parts.map { it.guide }, ref)
}

/** "2-3 sets" or "15-18 min": the numbers of rounds to choose from, or nothing to choose. */
fun ProgramSection.timerChoices(): List<Int> {
    if (timer() == null) return emptyList()
    val all = when (val c = parse().content) {
        is SectionContent.Circuit -> c.rounds.choices()
        is SectionContent.Conditioning -> c.parts.firstNotNullOfOrNull { p -> p.roundChoices().takeIf { it.size > 1 } }.orEmpty()
        else -> emptyList()
    }
    return if (all.size > 4) listOf(all.first(), all.last()) else all.takeIf { it.size > 1 }.orEmpty()
}

/** The blocks the program allows to skip when time is short; the athlete keeps the others. */
val ProgramDay.skippable: List<ProgramSection>
    get() {
        val advice = sections.firstNotNullOfOrNull { (it.parse().content as? SectionContent.Focus)?.shortVersion } ?: return emptyList()
        return sections.filter { it.parse().content !is SectionContent.Focus && advice.contains(it.title, ignoreCase = true) }
    }

private class TimedBlock(val block: Block, val guide: BlockGuide)

private fun SectionContent.Strength.toBlock(): TimedBlock? {
    val rest = restSeconds?.min?.takeIf { it > 0 } ?: return null
    if (sets.isEmpty()) return null
    val steps = sets.map { s ->
        val detail = listOfNotNull(
            "per side".takeIf { s.perSide },
            s.rpe?.let { "RPE $it" },
            s.tempo,
            s.loadOfSet?.let { "load of set $it" },
        )
        val target = Target(s.reps?.min, s.reps?.max, AmountUnit.REPS, s.rpe?.min, s.loadOfSet)
        listOf(GuideLine(s.reps?.toString() ?: "Max", exercise, detail.joinToString(" · "), target))
    }
    return TimedBlock(Block.Sets(sets.size, listOf(rest)), BlockGuide(steps))
}

private fun SectionContent.Circuit.toBlock(chosen: Int?): TimedBlock? =
    rounds?.let { setsOf(moves, null, chosen ?: it.max, "Round", timed = false) }

/** What to log for an exercise of a circuit; null when there is nothing to count. */
private fun Move.target(): Target? {
    val (span, unit) = when {
        reps != null -> reps to AmountUnit.REPS
        seconds != null -> seconds to AmountUnit.SECONDS
        meters != null -> meters to AmountUnit.METERS
        else -> return null
    }
    return Target(span.min, span.max, unit)
}

/** The exercises up to each rest make one step; null when there is no rest at all to time. */
private fun setsOf(moves: List<Move>, lastRest: Span?, rounds: Int, unit: String, timed: Boolean): TimedBlock? {
    val steps = mutableListOf<List<Move>>()
    val rests = mutableListOf<Int>()
    var step = emptyList<Move>()
    moves.forEachIndexed { i, move ->
        step = step + move
        val last = i == moves.lastIndex
        val rest = (if (last) lastRest ?: move.restSeconds else move.restSeconds)?.min ?: 0
        if (rest > 0 || last) {
            steps += step
            rests += rest
            step = emptyList()
        }
    }
    if (rounds < 1 || rests.none { it > 0 }) return null
    return TimedBlock(Block.Sets(rounds, rests, unit, timed), BlockGuide(steps.map { s -> s.map { m -> if (timed) m.line() else m.line().copy(target = m.target()) } }))
}

private fun SectionContent.Conditioning.toBlocks(chosen: Int?): List<TimedBlock>? {
    val choice = parts.firstOrNull { it.roundChoices().size > 1 }
    val out = mutableListOf<TimedBlock>()
    parts.forEachIndexed { i, part ->
        out += part.toBlock(chosen.takeIf { part === choice }) ?: return null
        val rest = part.restSeconds?.min ?: 0
        if (i < parts.lastIndex && rest > 0) out += TimedBlock(Block.Rest(rest), BlockGuide(emptyList()))
    }
    return out
}

private fun ConditioningPart.toBlock(chosen: Int?): TimedBlock? {
    if (moves.isEmpty()) return null
    val all = moves.map { it.line(withRest = true) }
    fun same(block: Block) = TimedBlock(block, BlockGuide(listOf(all)))
    return when (format) {
        PartFormat.SETS -> {
            val n = chosen ?: rounds?.max ?: return null
            setsOf(moves, restSeconds, n, "Set", timed = true) ?: same(Block.ForTime(rounds = n))
        }
        PartFormat.FOR_TIME ->
            if (repScheme.isEmpty()) same(Block.ForTime(rounds = chosen ?: rounds?.max ?: 0))
            else TimedBlock(Block.ForTime(rounds = repScheme.size), BlockGuide(repScheme.mapIndexed { i, n -> schemeRound(n, last = i == repScheme.lastIndex) }))
        PartFormat.LADDER -> {
            val time = seconds?.min ?: return null
            val add = repsAddedPerRound ?: 0
            val scheme = if (add > 0 && repScheme.isNotEmpty()) List(LADDER_ROUNDS) { repScheme.first() + it * add } else repScheme
            if (scheme.isEmpty()) return null
            TimedBlock(Block.Amrap(time), BlockGuide(scheme.map { schemeRound(it, last = false) }))
        }
        PartFormat.CONTINUOUS -> same(Block.Amrap(seconds?.max ?: return null))
        PartFormat.EMOM -> {
            val n = chosen ?: roundChoices().lastOrNull() ?: return null
            val minutes = moves.filter { it.minute != null }.groupBy { it.minute }.toSortedMap(compareBy { it }).values
            val steps = if (minutes.isEmpty()) listOf(all) else minutes.map { m -> m.map { it.line(withRest = true) } }
            TimedBlock(Block.Emom(intervalSeconds ?: 60, n), BlockGuide(steps))
        }
        PartFormat.INTERVAL -> same(Block.Emom(intervalSeconds ?: return null, chosen ?: rounds?.max ?: return null))
    }
}

/** Far beyond what anyone does in one ladder. */
private const val LADDER_ROUNDS = 30

/** One round of "15-12-9" or of a ladder: every exercise for [reps], then what comes between two rounds. */
private fun ConditioningPart.schemeRound(reps: Int, last: Boolean): List<GuideLine> =
    moves.map { m ->
        val line = m.line(withRest = true)
        // "15-12-9 Cal Bike": the scheme counts the calories.
        line.copy(amount = "$reps", detail = listOf(line.amount, line.detail).filter { it.isNotEmpty() }.joinToString(" · "))
    } + listOfNotNull(
        betweenRounds?.takeIf { !last }?.line()?.let { it.copy(detail = listOf("between rounds", it.detail).filter(String::isNotEmpty).joinToString(" · ")) },
    )

private fun ConditioningPart.roundChoices(): List<Int> = when (format) {
    PartFormat.EMOM -> {
        val every = intervalSeconds ?: 60
        // Whole turns of the exercises only: 15 or 18 minutes of a three-minute turn.
        val turn = (moves.mapNotNull { it.minute }.distinct().size).coerceAtLeast(1)
        seconds?.let { s -> (s.min / every..s.max / every step turn).toList() }.orEmpty()
    }
    PartFormat.SETS, PartFormat.INTERVAL -> rounds.choices()
    PartFormat.FOR_TIME -> if (repScheme.isEmpty()) rounds.choices() else emptyList()
    else -> emptyList()
}

private fun Span?.choices(): List<Int> = this?.let { (it.min..it.max).toList() }.orEmpty()

/** "50 / 35 lb" also in kilos, since the plates are. */
private const val KG_PER_LB = 0.45359237

private fun Pair2.text(factor: Double = 1.0): String {
    val m = (male * factor).roundToInt()
    val f = (female * factor).roundToInt()
    return if (m == f) "$m" else "$m/$f"
}

internal fun Move.line(withRest: Boolean = false): GuideLine {
    val amount = when {
        reps != null -> "$reps"
        calories != null -> calories.text()
        seconds != null -> seconds.clock()
        meters != null -> "$meters m"
        feet != null -> "$feet ft"
        else -> ""
    }
    val detail = listOfNotNull(
        "per side".takeIf { perSide },
        note,
        "cal".takeIf { calories != null && !name.contains("cal", ignoreCase = true) },
        // What didn't fit in the amount.
        seconds?.clock()?.takeIf { it != amount },
        meters?.let { "$it m" }?.takeIf { it != amount },
        holdSeconds?.let { "hold $it s" },
        tempo,
        loadLb?.let { "${it.text()} lb (${it.text(KG_PER_LB)} kg)" },
        alternative?.let { a -> a.line().let { "or ${it.amount} ${it.name}".replace("  ", " ") } },
        restSeconds?.takeIf { withRest && it.max > 0 }?.let { "then rest ${it.clock()}" },
    )
    return GuideLine(amount, name, detail.joinToString(" · "))
}

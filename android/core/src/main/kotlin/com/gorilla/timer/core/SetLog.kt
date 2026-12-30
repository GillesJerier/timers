package com.gorilla.timer.core

import kotlinx.serialization.Serializable

enum class AmountUnit { REPS, SECONDS, METERS }

/**
 * What the program asks for in one set.
 *
 * @param min null for a set of as many reps as possible.
 * @param loadOfSet use the load of this set (1-based).
 */
@Serializable
data class Target(
    val min: Int?,
    val max: Int?,
    val unit: AmountUnit = AmountUnit.REPS,
    val rpe: Int? = null,
    val loadOfSet: Int? = null,
)

/** The values of one set, before or after logging it. [loadKg] null = no load. */
@Serializable
data class SetEntry(val loadKg: Int? = null, val amount: Int? = null, val rpe: Int? = null)

/** Where a logged set belongs: an exercise ([move]) of a step of a round of a block. Round from 1, others from 0. */
@Serializable
data class SetKey(val section: SectionRef, val round: Int, val step: Int = 0, val move: Int = 0)

@Serializable
data class LoggedSet(
    val key: SetKey,
    /** As printed in the program; [exerciseKey] tells whether two names are the same exercise. */
    val exercise: String,
    val entry: SetEntry,
    val unit: AmountUnit = AmountUnit.REPS,
    val loggedAtEpochMs: Long = 0,
)

/** The load used for one exercise of a conditioning block, whatever the round: kept as a set of round 0. */
fun blockLoad(section: SectionRef, index: Int, exercise: String, loadKg: Int, now: Long) =
    LoggedSet(SetKey(section, round = 0, move = index), exercise, SetEntry(loadKg = loadKg), loggedAtEpochMs = now)

val LoggedSet.isBlockLoad: Boolean get() = key.round == 0

/** Time of one round of a conditioning block. [block] = its part, from 0; [round] from 1. */
@Serializable
data class RoundTime(val section: SectionRef, val block: Int, val round: Int, val ms: Long)

private val PARENTHESES = Regex("""\([^)]*\)""")
private val SPACES = Regex("""\s+""")

/** The program writes "DB", "Dumbbell" and "Dumbbell (DB)", "Shrug" and "Shrugs": one exercise, one key. */
fun exerciseKey(name: String): String {
    val words = name.lowercase().replace(PARENTHESES, " ").trim().split(SPACES).map {
        when (it) {
            "db" -> "dumbbell"
            "kb" -> "kettlebell"
            "bw" -> "bodyweight"
            else -> it
        }
    }
    val last = words.last()
    val singular = if (last.length > 3 && last.endsWith("s") && !last.endsWith("ss")) last.dropLast(1) else last
    return (words.dropLast(1) + singular).joinToString(" ")
}

/** What the load of an exercise counts, so that a number means the same thing from one session to the next. */
enum class LoadMeaning { TOTAL, PER_DUMBBELL, PER_KETTLEBELL, ADDED }

private val BODYWEIGHT = listOf("dip", "pull up", "pull-up", "chin up", "chin-up", "push up", "push-up", "sit up", "sit-up", "knee tuck", "knee raise", "leg raise")

/** The program gives dumbbell and kettlebell loads for one; on a dip or a pull up, the load comes on top of the body. */
fun loadMeaning(exercise: String): LoadMeaning {
    val key = exerciseKey(exercise)
    val words = key.split(' ', '-', '/')
    return when {
        "dumbbell" in words -> LoadMeaning.PER_DUMBBELL
        "kettlebell" in words -> LoadMeaning.PER_KETTLEBELL
        BODYWEIGHT.any { Regex("\\b" + Regex.escape(it) + "\\b") in key } -> LoadMeaning.ADDED
        else -> LoadMeaning.TOTAL
    }
}

/** The sets of the last session before [date] with this exercise, in order; empty when it is new. */
fun List<LoggedSet>.lastSession(exercise: String, date: String): List<LoggedSet> {
    val key = exerciseKey(exercise)
    val before = filter { it.key.section.date < date && exerciseKey(it.exercise) == key }
    val last = before.maxOfOrNull { it.key.section.date } ?: return emptyList()
    return before.filter { it.key.section.date == last }.sortedWith(compareBy({ it.key.section.letter }, { it.key.round }, { it.key.step }, { it.key.move }))
}

/**
 * The values proposed for a set, so that logging it is one tap: the load of the previous set (or of
 * the set the program names, or of the last session), and the reps the program asks for.
 */
fun List<LoggedSet>.prefill(key: SetKey, exercise: String, target: Target): SetEntry {
    find { it.key == key }?.let { return it.entry }
    val today = filter { it.key.section == key.section && it.key.step == key.step && it.key.move == key.move && it.key.round < key.round }
        .sortedBy { it.key.round }
    val last = lastSession(exercise, key.section.date)
    val sameRoundLast = last.find { it.key.round == key.round }

    val source = target.loadOfSet?.let { n -> today.find { it.key.round == n } } ?: today.lastOrNull() ?: last.firstOrNull()
    val amount = if (target.min == null) {
        (sameRoundLast ?: today.firstOrNull())?.entry?.amount
    } else {
        // Within a range, what was managed before; never outside of what the program asks.
        val range = target.min..(target.max ?: target.min)
        listOf(today.lastOrNull(), sameRoundLast).firstNotNullOfOrNull { s -> s?.entry?.amount?.takeIf { it in range } } ?: target.min
    }
    return SetEntry(source?.entry?.loadKg, amount, target.rpe)
}

/** "60 kg × 10 · RPE 8", "10 reps", "20 kg × 0:40". */
fun SetEntry.text(unit: AmountUnit = AmountUnit.REPS): String {
    val load = loadKg?.let { "$it kg" }
    val done = amount?.let {
        when (unit) {
            AmountUnit.REPS -> if (load != null) "$it" else if (it == 1) "1 rep" else "$it reps"
            AmountUnit.SECONDS -> formatClock(it * 1000L)
            AmountUnit.METERS -> "$it m"
        }
    }
    val main = listOfNotNull(load, done).joinToString(" × ").ifEmpty { "Done" }
    return main + rpe?.let { " · RPE $it" }.orEmpty()
}

/** The sets of a block whose sets are logged, by round and step, in the order they are done. */
private fun Workout.setsToLog(segments: List<Segment>): List<IndexedValue<Segment>> =
    if (section == null) emptyList()
    else segments.withIndex().filter { (_, s) -> s.isOpenSet && !s.timed && guideFor(s).any { it.target != null } }

/** The set the athlete logs during [segment], or null when nothing is logged there. */
fun Workout.logsSet(segment: Segment): Boolean =
    section != null && segment.isOpenSet && !segment.timed && guideFor(segment).any { it.target != null }

/** Sets logged and sets planned in this workout; null when it has none to log. */
fun Workout.setProgress(logged: List<LoggedSet>): Pair<Int, Int>? {
    val sets = setsToLog(Timeline.build(this))
    if (sets.isEmpty()) return null
    return sets.count { isLogged(it.value, logged) } to sets.size
}

/**
 * Where to start [segments]: at the first set not logged yet, when the block was left half-way.
 * 0 when nothing or everything is logged.
 */
fun Workout.resumeIndex(segments: List<Segment>, logged: List<LoggedSet>): Int {
    val sets = setsToLog(segments)
    if (sets.none { isLogged(it.value, logged) }) return 0
    return sets.firstOrNull { !isLogged(it.value, logged) }?.index ?: 0
}

private fun Workout.isLogged(set: Segment, logged: List<LoggedSet>) =
    logged.any { it.key.section == section && it.key.round == set.round && it.key.step == set.step }

package com.gorilla.timer.core

import kotlin.math.roundToInt

enum class ShareUnit { REPS, SECONDS, METERS, CALORIES }

/** One set as other apps get it. [set] counts the sets of this exercise in the session, from 1. */
data class SharedSet(
    val exercise: String,
    val amount: Int?,
    val unit: ShareUnit = ShareUnit.REPS,
    val loadKg: Double? = null,
    val rpe: Int? = null,
    val set: Int = 1,
)

/** One set placed in time. Health Connect wants a start and an end for each. */
data class TimedSet(val set: SharedSet, val startMs: Long, val endMs: Long)

/** A conditioning block that was done: what the program asked for, and how far it went. */
data class ConditioningRun(
    val section: ProgramSection,
    /** The timer that ran, with the number of rounds chosen. */
    val blocks: List<Block>,
    val startMs: Long,
    val workMs: Long,
    val completed: Boolean,
    /** Rounds counted or timed, by part. */
    val times: List<RoundTime>,
    /** The loads the athlete typed, in kg, by [exerciseKey]; they replace the program's. 0 = without load. */
    val loads: Map<String, Int> = emptyMap(),
)

/** A training day as other apps get it. */
data class SharedSession(
    /** What Strava's text import reads: "3x10 Zebra Press 60kg", one line for each run of equal sets. */
    val text: String,
    /** To read: one line for each exercise, and the round times of the conditioning. */
    val notes: String,
    val startMs: Long,
    val endMs: Long,
    val sets: List<TimedSet>,
)

private val PARENTHESES = Regex("""\s*\([^)]*\)""")
private const val METERS_PER_FOOT = 0.3048

/** "Weighted Hoof Tuck (35/20) or Hoof Tuck" → "Weighted Hoof Tuck": the first choice of the program. */
private fun cleanName(name: String) = name.replace(PARENTHESES, "").substringBefore(" or ").trim()

/**
 * The program gives two values, for men and women: [women] tells which one was done. For a range of
 * reps, the lower end: the app doesn't know how many were done.
 */
private fun Move.shared(women: Boolean): SharedSet {
    fun Pair2.mine() = if (women) female else male
    // "20-16-12" of "Cal Bike" counts calories.
    val calories = calories?.mine() ?: reps?.min?.takeIf { name.startsWith("Cal ", ignoreCase = true) }
    val (amount, unit) = when {
        calories != null -> calories to ShareUnit.CALORIES
        reps != null -> reps.min to ShareUnit.REPS
        seconds != null -> seconds.min to ShareUnit.SECONDS
        meters != null -> meters.min to ShareUnit.METERS
        feet != null -> (feet * METERS_PER_FOOT).roundToInt() to ShareUnit.METERS
        else -> null to ShareUnit.REPS
    }
    val plain = cleanName(name).let { if (it.startsWith("Cal ", ignoreCase = true)) it.drop(4) else it }
    return SharedSet(plain, amount, unit, loadLb?.let { kilos(it.mine()) })
}

/** Exercises that never carry a load. */
private val UNLOADED = setOf(Movement.BIKE, Movement.ROWING_MACHINE, Movement.RUNNING, Movement.JUMP_ROPE, Movement.BURPEE)

/** The exercises of a conditioning block that may be loaded, each once, with the load the program gives if any. */
fun ProgramSection.loadable(women: Boolean): List<SharedSet> =
    if (parse().content !is SectionContent.Conditioning) emptyList()
    else timer()?.guide.orEmpty().flatMap { it.steps }.flatten().mapNotNull { it.move?.shared(women) }
        .distinctBy { exerciseKey(it.exercise) }
        .filter { it.unit != ShareUnit.CALORIES && it.movement() !in UNLOADED }

/** What was done in each round, in order. Rounds of an AMRAP that weren't counted are unknown, so left out. */
fun ConditioningRun.rounds(women: Boolean): List<List<SharedSet>> {
    val guide = section.timer()?.guide ?: return emptyList()
    return blocks.flatMapIndexed { index, block ->
        val steps = guide.getOrNull(index)?.steps.orEmpty()
        val counted = times.count { it.block == index }
        fun step(i: Int) = steps[i].mapNotNull { it.move?.shared(women) }.map { s ->
            loads[exerciseKey(s.exercise)]?.let { kg -> s.copy(loadKg = kg.toDouble().takeIf { it > 0 }) } ?: s
        }
        if (steps.isEmpty()) return@flatMapIndexed emptyList()
        when (block) {
            is Block.Sets -> (0 until counted).map { r -> block.restSeconds.indices.flatMap { s -> step((r * block.restSeconds.size + s) % steps.size) } }
            is Block.ForTime -> {
                // Without a known number of rounds, finishing means everything was done once.
                val n = if (block.rounds == 0) counted.coerceAtLeast(1) else counted
                (0 until n).map { step(it.coerceAtMost(steps.lastIndex)) }
            }
            is Block.Amrap -> (0 until counted).map { step(it.coerceAtMost(steps.lastIndex)) }
            is Block.Emom -> {
                val n = if (completed) block.rounds else (workMs / (block.intervalSeconds * 1000L)).toInt().coerceAtMost(block.rounds)
                (0 until n).map { step(it % steps.size) }
            }
            else -> emptyList()
        }
    }
}

private fun LoggedSet.shared() = SharedSet(
    cleanName(exercise), entry.amount,
    when (unit) {
        AmountUnit.REPS -> ShareUnit.REPS
        AmountUnit.SECONDS -> ShareUnit.SECONDS
        AmountUnit.METERS -> ShareUnit.METERS
    },
    entry.loadKg?.toDouble(), entry.rpe,
)

/** Sets ending together at [endMs], and the time they are thought to take. */
private class Chunk(val letter: String, val endMs: Long, val estimatedMs: Long, val sets: List<SharedSet>)

/**
 * Puts a day together from its logged sets and its conditioning. [startMs] and [endMs] are the bounds
 * of its timers, used only when there is neither set nor conditioning: a timer opened again later, just
 * to look, must not make the session last until then. Null when nothing at all was done.
 *
 * A logged set ends when it was logged, and conditioning rounds share the time of their block. Starts
 * aren't measured: they are estimated, and never overlap the set before.
 */
fun sharedSession(
    date: String, track: String, logged: List<LoggedSet>, runs: List<ConditioningRun>, women: Boolean, startMs: Long?, endMs: Long?,
    french: Boolean = false,
): SharedSession? {
    val lifted = logged.filter { it.key.section.date == date && it.key.section.track == track }
        .sortedWith(compareBy({ it.key.section.letter }, { it.key.round }, { it.key.step }, { it.key.move }))
        // Exercises done back to back are logged together.
        .groupBy { it.key.section.letter to it.loggedAtEpochMs }
        .map { (key, sets) -> Chunk(key.first, key.second, sets.sumOf { it.estimatedMs() }, sets.map { it.shared() }) }
    // A round of less than a second is a button tapped by mistake.
    val done = runs.map { run -> run.copy(times = run.times.filter { it.ms >= 1000 }) }
    val conditioning = done.flatMap { run ->
        val rounds = run.rounds(women).filter { it.isNotEmpty() }
        val each = if (rounds.isEmpty()) 0 else run.workMs / rounds.size
        rounds.mapIndexed { i, sets -> Chunk(run.section.letter, run.startMs + (i + 1) * each, each, sets) }
    }
    val seen = mutableMapOf<String, Int>()
    val chunks = (lifted + conditioning).sortedWith(compareBy({ it.letter }, { it.endMs })).map { c ->
        Chunk(c.letter, c.endMs, c.estimatedMs, c.sets.map { s ->
            val n = (seen[exerciseKey(s.exercise)] ?: 0) + 1
            seen[exerciseKey(s.exercise)] = n
            s.copy(set = n)
        })
    }

    val placed = mutableListOf<TimedSet>()
    var free = Long.MIN_VALUE
    for (c in chunks.sortedBy { it.endMs }) {
        val start = maxOf(free, c.endMs - c.estimatedMs)
        val share = (c.endMs - start) / c.sets.size
        if (share > 0) c.sets.forEachIndexed { i, s -> placed += TimedSet(s, start + i * share, start + (i + 1) * share) }
        free = maxOf(free, c.endMs)
    }
    val from = (placed.map { it.startMs } + done.map { it.startMs }).minOrNull() ?: startMs ?: return null
    val to = (placed.map { it.endMs } + done.map { it.startMs + it.workMs }).maxOrNull() ?: endMs ?: return null
    if (to <= from) return null

    val titles = done.associate { it.section.letter to it.section.title }
    val lines = chunks.groupBy { it.letter }.flatMap { (letter, c) ->
        val run = done.find { it.section.letter == letter }
        listOfNotNull(titles[letter]) + noteLines(c.flatMap { it.sets }, french, letter.takeIf { run == null }) + run?.let { timeLines(it, french) }.orEmpty()
    } + done.filter { r -> chunks.none { it.letter == r.section.letter } && r.times.isNotEmpty() }.flatMap { listOf(it.section.title) + timeLines(it, french) }
    return SharedSession(shareText(chunks.flatMap { it.sets }), lines.joinToString("\n"), from, to, placed)
}

/**
 * "Zebra Press: 10x60 kg, 2x10x62 kg": every set of an exercise on one line. Health Connect names no
 * exercise on its cards, so those of a circuit are numbered, with the order they were done in:
 * "In turn: D1, D2, D1, D2", then "D1 Zebra Press: ...".
 */
private fun noteLines(sets: List<SharedSet>, french: Boolean, circuit: String?): List<String> {
    val exercises = sets.groupBy { exerciseKey(it.exercise) }
    val numbers = if (circuit == null || exercises.size < 2) emptyMap() else exercises.keys.withIndex().associate { (i, key) -> key to "$circuit${i + 1}" }
    val order = if (numbers.isEmpty()) emptyList() else
        listOf((if (french) "En alternance" else "In turn") + colon(french) + sets.joinToString(", ") { numbers.getValue(exerciseKey(it.exercise)) })
    return order + exercises.map { (key, same) ->
        val meaning = if (same.any { it.loadKg != null }) loadMeaning(same.first().exercise) else LoadMeaning.TOTAL
        val each = when (meaning) {
            LoadMeaning.PER_DUMBBELL -> if (french) " (charge par haltère)" else " (load per dumbbell)"
            LoadMeaning.PER_KETTLEBELL -> if (french) " (charge par kettlebell)" else " (load per kettlebell)"
            else -> ""
        }
        listOfNotNull(numbers[key], same.first().exercise).joinToString(" ") + each + colon(french) + plainReps(same, meaning, french).ifEmpty { equalRuns(same).joinToString(", ") { run ->
            val s = run.first()
            val load = s.loadKg?.let { loadText(it, meaning, french) }
            val amount = s.amount?.let {
                when (s.unit) {
                    ShareUnit.REPS -> if (load == null) "$it reps" else "$it"
                    ShareUnit.SECONDS -> "$it s"
                    ShareUnit.METERS -> "$it m"
                    ShareUnit.CALORIES -> "$it cal"
                }
            }
            // "2x10x60 kg", but "2x40 s x 20 kg": a unit in the middle needs air.
            val done = listOfNotNull(amount, load).joinToString(if (s.unit == ShareUnit.REPS) "x" else " x ").ifEmpty { "1 set" }
            (if (run.size > 1) "${run.size}x$done" else done) + rpeText(run)
        } }
    }
}

/** " (RPE 8)", or " (RPE 7, 8)" for equal sets that felt harder and harder. */
private fun rpeText(run: List<SharedSet>): String {
    val felt = run.mapNotNull { it.rpe }
    return when {
        felt.isEmpty() -> ""
        felt.distinct().size == 1 -> " (RPE ${felt.first()})"
        else -> " (RPE ${felt.joinToString(", ")})"
    }
}

/** "+6 kg" on top of the body, "22,5 kg" in French. */
private fun loadText(kg: Double, meaning: LoadMeaning, french: Boolean): String =
    (if (meaning == LoadMeaning.ADDED) "+" else "") + kiloText(kg).let { if (french) it.replace('.', ',') else it } + " kg"

/** "2, 4, 6, 8 reps at +6 kg" for a ladder with one load, or none; empty when the sets need more than that. */
private fun plainReps(sets: List<SharedSet>, meaning: LoadMeaning, french: Boolean): String {
    val oneLoad = sets.map { it.loadKg }.distinct().size == 1
    if (sets.size < 2 || !oneLoad || equalRuns(sets).any { it.size > 1 } || sets.any { it.unit != ShareUnit.REPS || it.amount == null || it.rpe != null }) return ""
    val load = sets.first().loadKg?.let { (if (french) " à " else " at ") + loadText(it, meaning, french) }.orEmpty()
    return sets.joinToString(", ") { "${it.amount}" } + " reps" + load
}

/** "Round times: 2:36, 2:40", for each part when the block has several. */
private fun timeLines(run: ConditioningRun, french: Boolean): List<String> {
    val parts = run.times.groupBy { it.block }.toSortedMap()
    val several = run.blocks.count { it !is Block.Rest } > 1
    return parts.map { (block, times) ->
        val number = run.blocks.take(block + 1).count { it !is Block.Rest }
        val part = if (!several) "" else if (french) ", partie $number" else ", part $number"
        (if (french) "Temps par tour" else "Round times") + part + colon(french) + times.sortedBy { it.round }.joinToString(", ") { formatClock(it.ms) }
    }
}

private fun colon(french: Boolean) = if (french) " : " else ": "

/** Sets that follow one another with the same amount and load. */
private fun equalRuns(sets: List<SharedSet>): List<List<SharedSet>> {
    val runs = mutableListOf<MutableList<SharedSet>>()
    for (s in sets) {
        val last = runs.lastOrNull()?.last()
        if (last != null && last.unit == s.unit && last.amount == s.amount && last.loadKg == s.loadKg) runs.last() += s else runs += mutableListOf(s)
    }
    return runs
}

private fun shareText(sets: List<SharedSet>): String =
    sets.groupBy { exerciseKey(it.exercise) }.values.flatMap { same ->
        equalRuns(same).map { run ->
            val s = run.first()
            val unit = when (s.unit) {
                ShareUnit.REPS -> ""
                ShareUnit.SECONDS -> " sec"
                ShareUnit.METERS -> " m"
                ShareUnit.CALORIES -> " cal"
            }
            val count = s.amount?.let { "${run.size}x$it$unit" } ?: "${run.size} ${if (run.size == 1) "set" else "sets"}"
            listOfNotNull(count, s.exercise, s.loadKg?.let { "${kiloText(it)}kg" }).joinToString(" ")
        }
    }.joinToString("\n")

private fun LoggedSet.estimatedMs(): Long {
    val amount = (entry.amount ?: 10).coerceAtLeast(1)
    return when (unit) {
        AmountUnit.REPS -> amount * 4_000L
        AmountUnit.SECONDS, AmountUnit.METERS -> amount * 1_000L
    }
}

/** The movements Health Connect knows, among those met in strength work and conditioning. */
enum class Movement {
    ARM_CURL, BALL_SLAM, BENCH_PRESS, BIKE, BURPEE, CRUNCH, DEADLIFT, DUMBBELL_FRONT_RAISE, DUMBBELL_LATERAL_RAISE, DUMBBELL_ROW,
    FRONT_RAISE, HIP_THRUST, JUMP_ROPE, KETTLEBELL_SWING, LATERAL_RAISE, LEG_CURL, LUNGE, PLANK, PULL_UP,
    ROWING_MACHINE, RUNNING, SHOULDER_PRESS, SIT_UP, SQUAT, TRICEPS_EXTENSION, WEIGHTLIFTING, OTHER,
}

/** The closest movement; the exact name goes in the notes. */
fun SharedSet.movement(): Movement {
    val key = exerciseKey(exercise)
    val words = key.split(' ', '-')
    val dumbbell = "dumbbell" in words
    fun has(vararg phrases: String) = phrases.any { it in key }
    return when {
        has("plank") -> Movement.PLANK
        has("sit up", "sit-up") -> Movement.SIT_UP
        has("burpee") -> Movement.BURPEE
        has("pull up", "pull-up", "chin up", "chin-up") -> Movement.PULL_UP
        has("deadlift") || "rdl" in words -> Movement.DEADLIFT
        has("hip thrust") -> Movement.HIP_THRUST
        has("split squat", "lunge", "step up", "step down") -> Movement.LUNGE
        has("thruster") -> Movement.WEIGHTLIFTING
        has("squat") -> Movement.SQUAT
        has("bench press") -> Movement.BENCH_PRESS
        has("strict press", "push press", "shoulder press", "overhead press", "bradford press") || (has("back supported") && "press" in words) -> Movement.SHOULDER_PRESS
        has("lateral raise") -> if (dumbbell) Movement.DUMBBELL_LATERAL_RAISE else Movement.LATERAL_RAISE
        has("front raise") -> if (dumbbell) Movement.DUMBBELL_FRONT_RAISE else Movement.FRONT_RAISE
        // In French, Health Connect calls a leg raise a hip abduction: another exercise altogether.
        has("leg raise", "knee raise", "knee tuck", "leg lower") -> Movement.CRUNCH
        has("leg curl", "hamstring curl") -> Movement.LEG_CURL
        "curl" in words -> Movement.ARM_CURL
        has("skullcrusher", "jm press", "tricep extension", "triceps extension") -> Movement.TRICEPS_EXTENSION
        has("swing") && "kettlebell" in words -> Movement.KETTLEBELL_SWING
        has("slam") -> Movement.BALL_SLAM
        has("double under", "single under", "jump rope") -> Movement.JUMP_ROPE
        "bike" in words -> Movement.BIKE
        "run" in words -> Movement.RUNNING
        "row" in words && (unit == ShareUnit.CALORIES || key == "row") -> Movement.ROWING_MACHINE
        "row" in words && dumbbell -> Movement.DUMBBELL_ROW
        // A dip or a push up isn't weightlifting, even with a belt; Health Connect has no type for them.
        loadMeaning(exercise) == LoadMeaning.ADDED -> Movement.OTHER
        loadKg != null -> Movement.WEIGHTLIFTING
        else -> Movement.OTHER
    }
}

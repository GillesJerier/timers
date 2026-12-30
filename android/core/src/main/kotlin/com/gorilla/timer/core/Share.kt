package com.gorilla.timer.core

private fun List<LoggedSet>.ofDay(date: String, track: String) =
    filter { it.key.section.date == date && it.key.section.track == track }
        .sortedWith(compareBy({ it.key.section.letter }, { it.key.round }, { it.key.step }, { it.key.move }))

private val PARENTHESES = Regex("""\s*\([^)]*\)""")

/**
 * The sets of a day as Strava's text import reads them: "3x10 Zebra Press 60kg", one line for each
 * run of equal sets. Only what was logged: nothing is taken from the plan.
 */
fun workoutText(date: String, track: String, sets: List<LoggedSet>): String =
    sets.ofDay(date, track).groupBy { exerciseKey(it.exercise) }.values.flatMap { same ->
        val runs = mutableListOf<MutableList<LoggedSet>>()
        for (s in same) {
            val last = runs.lastOrNull()?.last()
            if (last != null && last.unit == s.unit && last.entry.copy(rpe = null) == s.entry.copy(rpe = null)) runs.last() += s else runs += mutableListOf(s)
        }
        runs.map { run ->
            val s = run.first()
            val unit = when (s.unit) {
                AmountUnit.REPS -> ""
                AmountUnit.SECONDS -> " sec"
                AmountUnit.METERS -> " m"
            }
            val count = s.entry.amount?.let { "${run.size}x$it$unit" } ?: "${run.size} ${if (run.size == 1) "set" else "sets"}"
            listOfNotNull(count, s.exercise.replace(PARENTHESES, ""), s.entry.loadKg?.let { "${it}kg" }).joinToString(" ")
        }
    }.joinToString("\n")

/** The same, with the conditioning times, to go along with the session in Health Connect. */
fun sessionNotes(date: String, track: String, sets: List<LoggedSet>, times: List<RoundTime>): String {
    val rounds = times.filter { it.section.date == date && it.section.track == track }.sortedWith(compareBy({ it.section.letter }, { it.block }, { it.round }))
    val conditioning = if (rounds.isEmpty()) "" else "Conditioning: " + rounds.joinToString(", ") { formatClock(it.ms) }
    return listOf(workoutText(date, track, sets), conditioning).filter { it.isNotEmpty() }.joinToString("\n")
}

/** One set placed in time. Health Connect wants a start and an end for each. */
data class TimedSet(val set: LoggedSet, val startMs: Long, val endMs: Long)

data class SessionTimeline(val startMs: Long, val endMs: Long, val sets: List<TimedSet>)

/**
 * Places the sets of a day between [startMs] and [endMs], the bounds of its timers. A set ends when
 * it was logged; its start isn't measured, so it is estimated from the reps, and never overlaps the
 * set before. The session grows if a set falls out of it. Null when nothing at all was done.
 */
fun sessionTimeline(date: String, track: String, sets: List<LoggedSet>, startMs: Long?, endMs: Long?): SessionTimeline? {
    // Exercises done back to back are logged together.
    val groups = sets.ofDay(date, track).groupBy { it.loggedAtEpochMs }.toSortedMap()
    val placed = mutableListOf<TimedSet>()
    var free = Long.MIN_VALUE
    for ((end, together) in groups) {
        val start = maxOf(free, end - together.sumOf { it.estimatedMs() })
        val share = (end - start) / together.size
        if (share > 0) together.forEachIndexed { i, s -> placed += TimedSet(s, start + i * share, start + (i + 1) * share) }
        free = end
    }
    val from = listOfNotNull(startMs, placed.firstOrNull()?.startMs).minOrNull() ?: return null
    val to = listOfNotNull(endMs, placed.lastOrNull()?.endMs).maxOrNull() ?: return null
    return if (to > from) SessionTimeline(from, to, placed) else null
}

private fun LoggedSet.estimatedMs(): Long {
    val amount = (entry.amount ?: 10).coerceAtLeast(1)
    return when (unit) {
        AmountUnit.REPS -> amount * 4_000L
        AmountUnit.SECONDS, AmountUnit.METERS -> amount * 1_000L
    }
}

/** The movements Health Connect knows, among those met in strength work. */
enum class Movement {
    ARM_CURL, BALL_SLAM, BENCH_PRESS, BURPEE, DEADLIFT, DUMBBELL_FRONT_RAISE, DUMBBELL_LATERAL_RAISE, DUMBBELL_ROW,
    FRONT_RAISE, HIP_THRUST, KETTLEBELL_SWING, LATERAL_RAISE, LEG_CURL, LEG_RAISE, LUNGE, PLANK, PULL_UP, SHOULDER_PRESS,
    SIT_UP, SQUAT, TRICEPS_EXTENSION, WEIGHTLIFTING, OTHER,
}

/** The closest movement; the exact name goes in the notes. */
fun LoggedSet.movement(): Movement {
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
        has("strict press", "push press", "shoulder press", "overhead press", "bradford press") -> Movement.SHOULDER_PRESS
        has("lateral raise") -> if (dumbbell) Movement.DUMBBELL_LATERAL_RAISE else Movement.LATERAL_RAISE
        has("front raise") -> if (dumbbell) Movement.DUMBBELL_FRONT_RAISE else Movement.FRONT_RAISE
        has("leg raise", "knee raise", "leg lower") -> Movement.LEG_RAISE
        has("leg curl", "hamstring curl") -> Movement.LEG_CURL
        "curl" in words -> Movement.ARM_CURL
        has("skullcrusher", "tricep extension", "triceps extension") -> Movement.TRICEPS_EXTENSION
        has("swing") && "kettlebell" in words -> Movement.KETTLEBELL_SWING
        has("slam") -> Movement.BALL_SLAM
        "row" in words && dumbbell -> Movement.DUMBBELL_ROW
        entry.loadKg != null -> Movement.WEIGHTLIFTING
        else -> Movement.OTHER
    }
}

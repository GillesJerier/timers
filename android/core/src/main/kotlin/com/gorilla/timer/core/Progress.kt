package com.gorilla.timer.core

import kotlin.math.roundToInt

/** One exercise over time. */
data class ExerciseProgress(
    val key: String,
    /** As printed the last time it was done. */
    val name: String,
    /** Oldest first. */
    val sessions: List<ExerciseSession>,
) {
    val best: LoggedSet get() = sessions.map { it.best }.maxWith(BY_STRENGTH)
    val lastDate: String get() = sessions.last().date
}

data class ExerciseSession(val date: String, val sets: List<LoggedSet>) {
    val best: LoggedSet get() = sets.maxWith(BY_STRENGTH)

    /** The best estimate of the day; null when no set allows one. */
    val oneRepMax: Int? get() = sets.mapNotNull { it.oneRepMax() }.maxOrNull()
}

private const val MAX_REPS_FOR_ESTIMATE = 10
private const val MIN_RPE_FOR_ESTIMATE = 8

/** Epley's formula. One rep is its own maximum. */
private fun epley(loadKg: Int, reps: Int): Double = if (reps <= 1) loadKg.toDouble() else loadKg * (1 + reps / 30.0)

/**
 * The load this set suggests for a single rep, in kg. Only for sets of 10 reps or less, at RPE 8 or
 * more: a longer or easier set says too little.
 */
fun LoggedSet.oneRepMax(): Int? {
    val load = entry.loadKg ?: return null
    val reps = entry.amount ?: return null
    if (unit != AmountUnit.REPS || reps !in 1..MAX_REPS_FOR_ESTIMATE || (entry.rpe ?: 0) < MIN_RPE_FOR_ESTIMATE) return null
    return epley(load, reps).roundToInt()
}

/** Compares two sets of one exercise: 65 kg × 10 beats 70 kg × 6. Without load, the most reps win. */
private val BY_STRENGTH: Comparator<LoggedSet> = compareBy<LoggedSet>(
    { s ->
        val load = s.entry.loadKg ?: 0
        val amount = s.entry.amount ?: 0
        // Beyond 10 reps the formula would put a light, long set above a heavy one.
        if (s.unit == AmountUnit.REPS && amount > 0) epley(load, amount.coerceAtMost(MAX_REPS_FOR_ESTIMATE)) else load.toDouble()
    },
    { it.entry.amount ?: 0 },
)

/** Every exercise logged, the last done first. */
fun List<LoggedSet>.byExercise(): List<ExerciseProgress> =
    groupBy { exerciseKey(it.exercise) }.map { (key, sets) ->
        val sessions = sets.groupBy { it.key.section.date }.toSortedMap().map { (date, s) ->
            ExerciseSession(date, s.sortedWith(compareBy({ it.key.section.letter }, { it.key.round }, { it.key.step }, { it.key.move })))
        }
        ExerciseProgress(key, sessions.last().sets.last().exercise, sessions)
    }.sortedWith(compareByDescending<ExerciseProgress> { it.lastDate }.thenBy { it.name })

/** Exercises holding every word typed, in any order; "db" also finds "Dumbbell". */
fun List<ExerciseProgress>.search(query: String): List<ExerciseProgress> {
    val words = query.lowercase().split(' ', '\t').filter { it.isNotEmpty() }
    return filter { e ->
        words.all { w -> w in e.key || w in e.name.lowercase() || (w.length > 1 && exerciseKey(w) in e.key) }
    }
}

/** What the chart shows: the estimated 1RM when there is one, else the best load, else the best amount. */
data class ProgressCurve(val title: String, val points: List<CurvePoint>)

data class CurvePoint(val date: String, val value: Int)

fun ExerciseProgress.curve(): ProgressCurve {
    fun curve(title: String, value: (ExerciseSession) -> Int?) =
        ProgressCurve(title, sessions.mapNotNull { s -> value(s)?.let { CurvePoint(s.date, it) } })
    val candidates = listOf(
        curve("Estimated 1RM, kg") { it.oneRepMax },
        curve("Heaviest set, kg") { s -> s.sets.mapNotNull { it.entry.loadKg }.maxOrNull() },
        curve(
            when (best.unit) {
                AmountUnit.REPS -> "Most reps"
                AmountUnit.SECONDS -> "Longest set, seconds"
                AmountUnit.METERS -> "Longest set, metres"
            },
        ) { s -> s.sets.mapNotNull { it.entry.amount }.maxOrNull() },
    )
    return candidates.first { it.points.isNotEmpty() || it === candidates.last() }
}

/** The figures of one training day. */
data class SessionSummary(
    /** Rounds of an exercise logged; an exercise of a superset counts on its own. */
    val setsLogged: Int,
    /** Load × reps of every set, in kg. */
    val volumeKg: Int,
    /** Time of the conditioning rounds; null when there are none. */
    val conditioningMs: Long?,
    /** The best set of the main lift, or of the first exercise logged. */
    val best: LoggedSet?,
    /** True when it beats everything done before on this exercise. */
    val isRecord: Boolean,
)

fun sessionSummary(date: String, track: String, sets: List<LoggedSet>, times: List<RoundTime>): SessionSummary {
    fun SectionRef.isToday() = this.date == date && this.track == track
    val today = sets.filter { it.key.section.isToday() }
    val conditioning = times.filter { it.section.isToday() }
    val main = today.minWithOrNull(compareBy({ it.key.section.letter }, { it.key.round }, { it.key.step }, { it.key.move }))
    val lift = main?.let { m -> today.filter { exerciseKey(it.exercise) == exerciseKey(m.exercise) } }.orEmpty()
    val best = lift.maxWithOrNull(BY_STRENGTH)
    val before = best?.let { b -> sets.filter { it.key.section.date < date && exerciseKey(it.exercise) == exerciseKey(b.exercise) } }.orEmpty()
    return SessionSummary(
        setsLogged = today.size,
        volumeKg = today.sumOf { s -> if (s.unit == AmountUnit.REPS) (s.entry.loadKg ?: 0) * (s.entry.amount ?: 0) else 0 },
        conditioningMs = conditioning.takeIf { it.isNotEmpty() }?.sumOf { it.ms },
        best = best,
        // The first time is no record: there is nothing to beat.
        isRecord = best != null && before.isNotEmpty() && before.all { BY_STRENGTH.compare(best, it) > 0 },
    )
}

/** Every set, and every round of conditioning, one per line, for a spreadsheet. */
fun trainingCsv(sets: List<LoggedSet>, times: List<RoundTime> = emptyList()): String {
    val header = listOf("Date", "Program", "Block", "Exercise", "Set", "Load (kg)", "Reps", "Seconds", "Meters", "RPE", "Estimated 1RM (kg)", "Round time (s)")
    class Line(val section: SectionRef, val order: Int, val cells: List<Any?>)
    val lines = sets.map { s ->
        val e = s.entry
        fun amount(unit: AmountUnit) = e.amount.takeIf { s.unit == unit }
        Line(
            s.key.section, s.key.round * 100 + s.key.step * 10 + s.key.move,
            listOf(s.exercise, s.key.round, e.loadKg, amount(AmountUnit.REPS), amount(AmountUnit.SECONDS), amount(AmountUnit.METERS), e.rpe, s.oneRepMax(), null),
        )
    } + times.map { t ->
        val name = "Conditioning" + if (t.block > 0) ", part ${t.block + 1}" else ""
        Line(t.section, t.block * 1000 + t.round, listOf(name, t.round, null, null, null, null, null, null, (t.ms / 1000.0).roundToInt()))
    }
    return (listOf(header) + lines
        .sortedWith(compareBy({ it.section.date }, { it.section.letter }, { it.order }))
        .map { listOf(it.section.date, it.section.track, it.section.letter) + it.cells })
        .joinToString("\r\n", postfix = "\r\n") { row -> row.joinToString(",") { csvCell(it) } }
}

/**
 * A spreadsheet reads a cell starting with =, +, - or @ as a formula: a text (never a number) is
 * then preceded by an apostrophe, which the spreadsheet hides and which keeps it as plain text.
 */
private fun csvCell(value: Any?): String {
    val raw = value?.toString().orEmpty()
    val text = if (value !is Number && raw.firstOrNull() in FORMULA_STARTS) "'$raw" else raw
    return if (text.any { it in ",\"\r\n" }) "\"" + text.replace("\"", "\"\"") + "\"" else text
}

private val FORMULA_STARTS = setOf('=', '+', '-', '@')

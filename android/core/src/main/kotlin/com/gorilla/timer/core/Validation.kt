package com.gorilla.timer.core

import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Bounds for what comes from outside the app: a shared PDF, a backup file. They sit well above
 * anything the setup screens allow (6 hours, 999 rounds), so a real backup is never refused.
 */
object Limits {
    /** A backup or a PDF copied to the phone. */
    const val MAX_FILE_BYTES = 20L * 1024 * 1024
    const val MAX_PDF_PAGES = 300
    const val MAX_PDF_CHARS = 2_000_000

    /** Any number read from the weekly document. */
    const val MAX_NUMBER = 100_000
    const val MAX_SECONDS = 24 * 60 * 60
    const val MAX_ROUNDS = 9_999
    const val MAX_LIST = 1_000

    /** Phases of one workout: past this, the timer would fill the memory. */
    const val MAX_SEGMENTS = 50_000
    const val MAX_SESSION_MS = 7L * 24 * 60 * 60 * 1000
}

/** Thrown by [copyAtMost] and [readAtMost] when the input is longer than allowed. */
class TooLargeException(val limit: Long) : Exception("Longer than $limit bytes")

/** Copies [input] to [output], stopping with [TooLargeException] past [limit] bytes. @return bytes copied. */
fun copyAtMost(input: InputStream, output: OutputStream, limit: Long): Long {
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val n = input.read(buffer)
        if (n < 0) return total
        total += n
        if (total > limit) throw TooLargeException(limit)
        output.write(buffer, 0, n)
    }
}

/** All of [input], or [TooLargeException] past [limit] bytes. */
fun readAtMost(input: InputStream, limit: Long): ByteArray =
    java.io.ByteArrayOutputStream().also { copyAtMost(input, it, limit) }.toByteArray()

private fun isDate(text: String): Boolean =
    try { LocalDate.parse(text); true } catch (e: DateTimeParseException) { false }

private fun Int.within(max: Int) = this in 0..max
private fun Long.within(max: Long) = this in 0..max

/** What is wrong with this workout, or null when the timer can run it. */
fun Workout.problem(): String? {
    if (!prepSeconds.within(Limits.MAX_SECONDS)) return "get-ready time out of range"
    if (blocks.size > Limits.MAX_LIST || guide.size > Limits.MAX_LIST) return "too many blocks"
    if (guide.any { it.steps.size > Limits.MAX_LIST }) return "too many steps"
    section?.problem()?.let { return it }
    var segments = 0L
    for (b in blocks) {
        val ok = when (b) {
            is Block.ForTime -> b.capSeconds.within(Limits.MAX_SECONDS) && b.rounds.within(Limits.MAX_ROUNDS)
            is Block.Amrap -> b.durationSeconds.within(Limits.MAX_SECONDS)
            is Block.Emom -> b.intervalSeconds.within(Limits.MAX_SECONDS) && b.rounds.within(Limits.MAX_ROUNDS)
            is Block.Tabata -> b.workSeconds.within(Limits.MAX_SECONDS) && b.restSeconds.within(Limits.MAX_SECONDS) &&
                b.rounds.within(Limits.MAX_ROUNDS)
            is Block.Intervals -> b.rounds.within(Limits.MAX_ROUNDS) && b.items.size <= Limits.MAX_LIST &&
                b.items.all { it.seconds.within(Limits.MAX_SECONDS) }
            is Block.Sets -> b.rounds.within(Limits.MAX_ROUNDS) && b.restSeconds.size <= Limits.MAX_LIST &&
                b.restSeconds.all { it.within(Limits.MAX_SECONDS) }
            is Block.Rest -> b.seconds.within(Limits.MAX_SECONDS)
        }
        if (!ok) return "a block is out of range"
        segments += when (b) {
            is Block.ForTime, is Block.Amrap, is Block.Rest -> 1L
            is Block.Emom -> if (b.deathBy) Timeline.MAX_OPEN_ROUNDS.toLong() else b.rounds.toLong()
            is Block.Tabata -> 2L * b.rounds
            is Block.Intervals -> b.rounds.toLong() * b.items.size
            is Block.Sets -> 2L * b.rounds * b.restSeconds.size
        }
    }
    return if (segments > Limits.MAX_SEGMENTS) "too many phases" else null
}

fun SectionRef.problem(): String? = if (isDate(date)) null else "invalid date"

/** What is wrong with this week, or null when the home screen can show it. */
fun ProgramWeek.problem(): String? = when {
    days.isEmpty() -> "a week has no days"
    days.size > Limits.MAX_LIST -> "a week has too many days"
    !week.within(Limits.MAX_NUMBER) -> "a week number is out of range"
    days.any { !isDate(it.date) } -> "a week has an invalid date"
    days.any { it.day !in 1..Limits.MAX_LIST } -> "a day number is out of range"
    days.any { d -> d.sections.any { s -> (s.minMinutes ?: 0) !in 0..Limits.MAX_NUMBER || (s.maxMinutes ?: 0) !in 0..Limits.MAX_NUMBER } } ->
        "a section length is out of range"
    else -> null
}

/** The same weeks without those that would stop the app. */
fun ProgramWeeks.valid(): ProgramWeeks = copy(weeks = weeks.filter { it.problem() == null })

fun ProgramWeeks.problem(): String? = weeks.firstNotNullOfOrNull { it.problem() }

fun LoggedSet.problem(): String? {
    key.section.problem()?.let { return it }
    val numbers = listOf(key.round, key.step, key.move) + listOfNotNull(entry.loadKg, entry.amount, entry.rpe)
    return if (numbers.all { it.within(Limits.MAX_NUMBER) } && loggedAtEpochMs >= 0) null else "a logged set is out of range"
}

fun RoundTime.problem(): String? {
    section.problem()?.let { return it }
    return if (block.within(Limits.MAX_NUMBER) && round.within(Limits.MAX_NUMBER) && ms.within(Limits.MAX_SESSION_MS)) null
    else "a round time is out of range"
}

/** A finished session: its workout, its length and the rounds counted in each block. */
fun sessionProblem(workout: Workout, workMs: Long, rounds: Map<Int, Int>): String? {
    workout.problem()?.let { return it }
    if (!workMs.within(Limits.MAX_SESSION_MS)) return "a session length is out of range"
    if (rounds.any { (block, n) -> !block.within(Limits.MAX_LIST) || !n.within(Limits.MAX_NUMBER) }) return "a round count is out of range"
    return null
}

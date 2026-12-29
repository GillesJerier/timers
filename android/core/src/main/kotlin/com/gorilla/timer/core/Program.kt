package com.gorilla.timer.core

import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * One week of a training program, as printed in the weekly document. The lines are kept word for
 * word: [SectionParser] gives them a structure when needed, so a better parser also improves the
 * weeks already imported.
 */
@Serializable
data class ProgramWeek(val track: String, val week: Int, val days: List<ProgramDay>) {
    val start: LocalDate get() = days.first().localDate.minusDays(days.first().day - 1L)
    val end: LocalDate get() = start.plusDays(6)

    fun dayOn(date: LocalDate): ProgramDay? = days.find { it.localDate == date }
}

/** @param date ISO date, e.g. "2026-12-28". */
@Serializable
data class ProgramDay(val date: String, val day: Int, val sections: List<ProgramSection>) {
    val localDate: LocalDate get() = LocalDate.parse(date)
}

@Serializable
data class ProgramSection(
    val letter: String,
    val title: String,
    val minMinutes: Int? = null,
    val maxMinutes: Int? = null,
    val lines: List<String> = emptyList(),
)

enum class DayKind { TRAINING, RECOVERY, REST }

/** "8-10" or, for a single value, min == max. */
data class Span(val min: Int, val max: Int = min) {
    operator fun times(factor: Int) = Span(min * factor, max * factor)
    override fun toString() = if (min == max) "$min" else "$min-$max"
}

/** A value printed as "15/12" for male / female. */
data class Pair2(val male: Int, val female: Int)

/** One exercise of a circuit or a conditioning piece. */
data class Move(
    val name: String,
    val reps: Span? = null,
    val seconds: Span? = null,
    val meters: Span? = null,
    val feet: Int? = null,
    val calories: Pair2? = null,
    val perSide: Boolean = false,
    val holdSeconds: Int? = null,
    val tempo: String? = null,
    val loadLb: Pair2? = null,
    val restSeconds: Span? = null,
    val note: String? = null,
    val alternative: Move? = null,
    /** In an EMOM of several exercises, the minute this one is done in. */
    val minute: Int? = null,
)

/** @param reps null = as many unbroken reps as possible. */
data class PlannedSet(
    val reps: Span?,
    val perSide: Boolean = false,
    val tempo: String? = null,
    val rpe: Span? = null,
    /** Use the load of this working set (1-based). */
    val loadOfSet: Int? = null,
)

enum class PartFormat { SETS, FOR_TIME, LADDER, CONTINUOUS, EMOM, INTERVAL }

data class ConditioningPart(
    val format: PartFormat,
    val seconds: Span? = null,
    val rounds: Span? = null,
    val intervalSeconds: Int? = null,
    val repScheme: List<Int> = emptyList(),
    val repsAddedPerRound: Int? = null,
    val betweenRounds: Move? = null,
    val restSeconds: Span? = null,
    val moves: List<Move> = emptyList(),
)

sealed interface SectionContent {
    data class Focus(val movement: String, val cues: String, val shortVersion: String?) : SectionContent
    data class Recovery(val lines: List<String>) : SectionContent
    data class Strength(
        val exercise: String,
        val restSeconds: Span?,
        val warmups: List<PlannedSet>,
        val sets: List<PlannedSet>,
    ) : SectionContent
    data class Circuit(val rounds: Span?, val before: Move?, val moves: List<Move>) : SectionContent
    data class Conditioning(val parts: List<ConditioningPart>) : SectionContent
}

/** @param unread what the parser did not understand: shown word for word, never guessed. */
data class ParsedSection(val content: SectionContent, val note: String?, val unread: List<String>)

val ProgramDay.kind: DayKind
    get() = when {
        sections.any { it.parse().content is SectionContent.Strength } -> DayKind.TRAINING
        sections.isNotEmpty() -> DayKind.RECOVERY
        else -> DayKind.REST
    }

/** The movement of the day, or what kind of day it is. */
val ProgramDay.title: String
    get() = sections.firstNotNullOfOrNull { (it.parse().content as? SectionContent.Focus)?.movement }
        ?: if (sections.isEmpty()) "Rest day" else "Recovery"

/** The blocks between the main lift and the cooldown: "Strength Balance", "Fatigued Abdominals". */
val ProgramDay.otherBlocks: List<ProgramSection>
    get() = sections.filter {
        val c = it.parse().content
        (c is SectionContent.Circuit || c is SectionContent.Conditioning) && it.title != "Warmup" && it.title != "Cooldown"
    }

/** Sum of the lengths printed next to the sections, in minutes; null when none is printed. */
val ProgramDay.minutes: Span?
    get() {
        val timed = sections.filter { it.minMinutes != null }
        if (timed.isEmpty()) return null
        return Span(timed.sumOf { it.minMinutes ?: 0 }, timed.sumOf { it.maxMinutes ?: it.minMinutes ?: 0 })
    }

fun ProgramSection.parse(): ParsedSection = SectionParser.parse(this)

/** One line under the section's title, e.g. "4 sets · 20X1 · rest 2:00". */
fun ProgramSection.summary(): String = when (val c = parse().content) {
    is SectionContent.Focus -> "Today's coaching cues"
    is SectionContent.Recovery -> c.lines.firstOrNull().orEmpty()
    is SectionContent.Strength -> listOfNotNull(
        if (c.sets.size == 1) "1 set" else "${c.sets.size} sets",
        c.sets.mapNotNull { it.tempo }.distinct().singleOrNull(),
        c.restSeconds?.let { "rest ${it.clock()}" },
    ).joinToString(" · ")
    is SectionContent.Circuit -> c.moves.joinToString(" + ") { it.name }
    is SectionContent.Conditioning -> c.parts.joinToString(", then ") { it.summary() }
}

private fun ConditioningPart.movesCount() = if (moves.size == 1) "1 move" else "${moves.size} moves"

private fun ConditioningPart.summary(): String = when (format) {
    PartFormat.SETS -> listOfNotNull(rounds?.let { "$it sets" }, movesCount(), restSeconds?.let { "rest ${it.clock()}" }).joinToString(" · ")
    PartFormat.FOR_TIME -> listOfNotNull(
        rounds?.let { "$it rounds" }, "for time", repScheme.takeIf { it.isNotEmpty() }?.joinToString("-"),
    ).joinToString(" ").replaceFirstChar(Char::uppercase)
    PartFormat.LADDER -> "${seconds?.clock().orEmpty()} ladder"
    PartFormat.CONTINUOUS -> "${seconds?.clock().orEmpty()} continuous"
    PartFormat.EMOM -> "EMOM ${seconds?.let { Span(it.min / 60, it.max / 60) }} min · ${movesCount()}"
    PartFormat.INTERVAL -> "Every ${formatClock((intervalSeconds ?: 0) * 1000L)} × $rounds"
}

/** Seconds as "1:30", or "2:00-3:00" for a range. */
fun Span.clock(): String =
    if (min == max) formatClock(min * 1000L) else "${formatClock(min * 1000L)}-${formatClock(max * 1000L)}"

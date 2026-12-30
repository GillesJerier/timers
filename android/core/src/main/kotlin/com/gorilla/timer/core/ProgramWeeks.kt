package com.gorilla.timer.core

import kotlinx.serialization.Serializable
import java.time.LocalDate

/** The imported weeks, one per calendar week, oldest first, and the track last chosen. */
@Serializable
data class ProgramWeeks(val weeks: List<ProgramWeek> = emptyList(), val track: String? = null) {
    fun weekOf(date: LocalDate): ProgramWeek? = weeks.find { date >= it.start && date <= it.end }

    /** Adds the week, in place of the one already there for the same dates. */
    fun with(week: ProgramWeek) = ProgramWeeks(
        weeks = (weeks.filterNot { it.start == week.start } + week).sortedBy { it.start },
        track = week.track,
    )

    /** The track to propose first: the last one chosen, then [DEFAULT_TRACK], then the first found. */
    fun preferred(found: List<ProgramWeek>): ProgramWeek? =
        found.find { it.track == track } ?: found.find { it.track == DEFAULT_TRACK } ?: found.firstOrNull()

    companion object {
        const val DEFAULT_TRACK = "Pump Condition 3x"
    }
}

/** The same week without its recovery days. */
fun ProgramWeek.withoutRecovery(): ProgramWeek = copy(days = days.filter { it.kind != DayKind.RECOVERY }.ifEmpty { days })

/** The few words next to a block on the home screen: "4 sets", "3 rounds", "EMOM 15-18 min · 3 moves". */
fun ProgramSection.shortSummary(): String = when (val c = parse().content) {
    is SectionContent.Strength -> if (c.sets.size == 1) "1 set" else "${c.sets.size} sets"
    is SectionContent.Circuit -> c.rounds?.let { "$it ${if (it.max == 1) "round" else "rounds"}" }.orEmpty()
    else -> summary()
}

/** The printed lines are about this long before the document wraps them. */
private const val WRAPPED_FROM = 75

/** The section's text, with the sentences cut by the page width put back together and the loads in kilos. */
fun ProgramSection.readableLines(): List<String> {
    val out = mutableListOf<String>()
    var previousLength = 0
    for (line in lines) {
        if (previousLength >= WRAPPED_FROM) out[out.lastIndex] = "${out.last()} $line" else out += line
        previousLength = line.length
    }
    return out.map(::inKilos)
}

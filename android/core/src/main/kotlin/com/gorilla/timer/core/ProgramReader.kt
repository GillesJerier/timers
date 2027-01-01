package com.gorilla.timer.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/** What [ProgramReader] could not make sense of, shown before the week is imported. */
data class ReadIssue(val date: String?, val section: String?, val text: String)

/** Splits the text of the weekly document into one [ProgramWeek] per track. */
object ProgramReader {
    private val DATE = Regex("""^(?:Mon|Tues|Wednes|Thurs|Fri|Satur|Sun)day, (\w+ \d+)(?:st|nd|rd|th), (\d{4})$""")
    private val DAY = Regex("""^Week (\d+) Day (\d+) - Persist (.+)$""")
    private val SECTION = Regex("""^([A-Z])\) (.+?)(?: \((\d+)(?:-(\d+))? min\))?:$""")
    private val DATE_FORMAT = DateTimeFormatter.ofPattern("MMMM d yyyy", Locale.ENGLISH)

    private class OpenSection(val letter: String, val title: String, val min: Int?, val max: Int?, val lines: MutableList<String> = mutableListOf())
    private class OpenDay(val date: LocalDate, val week: Int, val day: Int, val sections: MutableList<OpenSection> = mutableListOf())

    /** @return the weeks in the order of the document; empty when the layout is not the expected one. */
    fun read(text: String): List<ProgramWeek> {
        val tracks = LinkedHashMap<String, MutableList<OpenDay>>()
        var date: LocalDate? = null
        var day: OpenDay? = null
        var section: OpenSection? = null
        for (line in lines(text)) {
            val dateMatch = DATE.find(line)
            val dayMatch = DAY.find(line)
            val sectionMatch = SECTION.find(line)
            if (dateMatch != null) {
                date = parseDate("${dateMatch.groupValues[1]} ${dateMatch.groupValues[2]}") ?: date
                day = null
                section = null
            } else if (dayMatch != null && date != null) {
                val (week, number, track) = dayMatch.destructured
                val w = bounded(week)
                val n = bounded(number)
                // A day whose numbers make no sense is left out: [check] then tells which days are missing.
                day = if (w != null && n != null) OpenDay(date, w, n) else null
                if (day != null) tracks.getOrPut(trackName(track)) { mutableListOf() } += day
                section = null
            } else if (sectionMatch != null && day != null) {
                val (letter, title, min, max) = sectionMatch.destructured
                section = OpenSection(letter, title, bounded(min), bounded(max) ?: bounded(min))
                day.sections += section
            } else {
                section?.lines?.add(line)
            }
        }
        return tracks.map { (track, days) ->
            ProgramWeek(
                track = track,
                week = days.first().week,
                days = days.map { d ->
                    ProgramDay(d.date.toString(), d.day, d.sections.map { ProgramSection(it.letter, it.title, it.min, it.max, it.lines.toList()) })
                },
            )
        }
    }

    /** Everything in [week] that was not understood, or that does not add up. */
    fun check(week: ProgramWeek): List<ReadIssue> = buildList {
        val numbers = week.days.map { it.day }
        if (numbers != (1..7).toList()) add(ReadIssue(null, null, "Days found: ${numbers.joinToString()}"))
        for (d in week.days) {
            if (d.localDate != week.start.plusDays(d.day - 1L)) add(ReadIssue(d.date, null, "Unexpected date for day ${d.day}"))
            val letters = d.sections.map { it.letter }
            if (letters != List(letters.size) { ('A' + it).toString() }) add(ReadIssue(d.date, null, "Sections found: ${letters.joinToString()}"))
            for (s in d.sections) s.parse().unread.forEach { add(ReadIssue(d.date, s.letter, it)) }
        }
    }

    /** PDF readers differ on line ends, spaces, apostrophes and invisible characters: make them alike. */
    private fun lines(text: String): List<String> = text
        .replace('\u2019', '\'')
        // PDFium, the reader built into Android, prints a hyphen at the end of a line this way
        // and glues the next line to it.
        .replace(Regex("[\uFFFE\u0002]"), "-\n")
        .replace(Regex("(?<=[a-z-])(?=[A-Z][a-z]+ Note:)"), "\n")
        .replace(Regex("[\u200B\uFEFF]"), "")
        .split(Regex("[\r\n\u000C\u2028]+"))
        .map { it.replace(Regex("""[\s\u00A0]+"""), " ").trim() }
        .filter { it.isNotEmpty() }

    /** The digits matched by `\d+`, or null when empty or too large to mean anything. */
    private fun bounded(digits: String): Int? = digits.toIntOrNull()?.takeIf { it <= Limits.MAX_NUMBER }

    private fun parseDate(text: String): LocalDate? =
        try { LocalDate.parse(text, DATE_FORMAT) } catch (e: DateTimeParseException) { null }

    /** "PUMP CONDITION 3x" -> "Pump Condition 3x". The document names Minimalist in two ways in one week. */
    private fun trackName(raw: String): String {
        val name = raw.split(" ").joinToString(" ") { w ->
            if (w.any(Char::isDigit)) w else w.lowercase().replaceFirstChar(Char::uppercase)
        }
        return if (name.startsWith("Minimalist")) "Minimalist" else name
    }
}

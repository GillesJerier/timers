package com.gorilla.timer.core

/**
 * Gives a structure to the lines of a section. It knows a fixed set of line shapes and never
 * guesses: any other line ends up in [ParsedSection.unread].
 */
object SectionParser {
    private const val RANGE = """(\d+)(?:-(\d+))?"""
    private val IC = RegexOption.IGNORE_CASE

    private val NOTE = Regex("""^(\w+) Note:\s*(.*)$""")
    private val TEMPO = Regex("""\s*@([0-9X]{4}) Tempo""", IC)
    private val SET = Regex("""^(Warm-Up Set|Working Set)\s*\d*\s*-\s*(.+)$""")
    private val SET_REPS = Regex("""^(?:$RANGE|(Max Unbroken)) reps(/side)?""")
    private val SET_RPE = Regex("""RPE $RANGE""")
    private val SET_LOAD = Regex("""Set (\d+) weight""")
    private val WORKING_SETS = Regex("""^(\d+) Working Sets; rest $RANGE (sec|min)(?: between sets)?$""")
    private val REST = Regex("""^-?rest (?:walk )?$RANGE (seconds|sec|minutes|min)\b(.*)$""", IC)
    private val ROUNDS = Regex("""^$RANGE (sets?|rounds?)$""", IC)
    private val NUMBERED = Regex("""^\d+\. (.+)$""")
    private val WITH_HOLD = Regex("""^(.+?) with (\d+) sec (?:hold|stretch)$""")
    private val DOSE = Regex("""^$RANGE (?:SLOW )?(reps?|sec|min)(/side)?(?: \((.+)\))?$""", IC)
    private val DOSE_DISTANCE = Regex("""^(\d+) ?(ft|m)(/side)?$""")
    private val TIMED_MOVE = Regex("""^$RANGE (sec|min) (.+)$""")
    private val LOAD = Regex("""\s*\(?(\d+)/(\d+)#?\)?(?: \(Male/Female\))?$""")

    private val NAME_X_DOSE = Regex("""^(.+?) x $RANGE (reps?|sec|min)(/side)?$""", IC)
    private val NAME_SECONDS = Regex("""^(\w+) (\d+) sec(?: @ (.+))?$""")
    private val CALORIES = Regex("""^(?:(Row) )?(\d+)/(\d+) (?:Calories|Calorie|Cal)\b ?(\w+)?(?: \(Male/Female\))?(?: @ (.+))?$""")
    private val SECONDS_NAME = Regex("""^$RANGE sec ([A-Z].+)$""")
    private val METERS_NAME = Regex("""^${RANGE}m(/side)? (.+)$""")
    private val RUN_METERS = Regex("""^(Run) (\d+)m$""")
    private val EITHER = Regex("""^(\d+) (.+?) or (\d+) (.+)$""")
    private val REPS_NAME = Regex("""^$RANGE (?:\((\d+/\w+)\) )?([A-Z].+)$""")

    private val CLOCK = Regex("""^(\d+) min (running|continuous) clock$""", IC)
    private val SCHEME = Regex("""^(\d+(?:-\d+)+)(\.\.\.)?(?: \(add (\d+) reps per round\))?$""")
    private val BETWEEN = Regex("""^\*Between (?:every|each) round.*?, perform (?:an? )?(.+)$""")
    private val EMOM = Regex("""^EMOM(?: \(.+?\))? x $RANGE min$""")
    private val EMOM_MINUTE = Regex("""^(\d+)(?:st|nd|rd|th) - (.+)$""")
    private val ROUNDS_FOR_TIME = Regex("""^$RANGE rounds for time:?$""", IC)
    private val EVERY = Regex("""^Every (\d+):(\d\d) x (\d+)(?:-(\d+))? sets$""")
    private val FOR_TIME = Regex("""^For Time:?$""", IC)
    private val PER_SIDE_NOTE = Regex("""\((\d+/side)\)""")

    /** A number too large to mean anything: its line is left unread. */
    private class NumberTooLarge : RuntimeException()

    private fun MatchResult.at(i: Int): String? = groups[i]?.value?.takeIf { it.isNotEmpty() }

    /** The digits matched by `\d+`, or [NumberTooLarge] past [Limits.MAX_NUMBER]. */
    private fun int(digits: String?): Int =
        digits!!.toIntOrNull()?.takeIf { it <= Limits.MAX_NUMBER } ?: throw NumberTooLarge()

    private fun span(a: String?, b: String?, factor: Int = 1) = Span(int(a), int(b ?: a)) * factor
    private fun seconds(a: String?, b: String?, unit: String?) = span(a, b, if (unit!!.lowercase().startsWith("min")) 60 else 1)

    fun parse(section: ProgramSection): ParsedSection {
        val body = mutableListOf<String>()
        var note: MutableList<String>? = null
        for (l in section.lines) {
            val m = NOTE.find(l)
            when {
                m != null -> note = listOfNotNull(m.at(2)).toMutableList()
                note != null -> note.add(l)
                !l.startsWith("RPE = ") -> body += l
            }
        }
        val unread = mutableListOf<String>()
        val content = when {
            section.title == "Daily Focus Notes" && body.isNotEmpty() -> focus(body)
            section.title.contains("Active Recovery") || section.title.contains("mobility", true) -> SectionContent.Recovery(body)
            body.any { SET.containsMatchIn(it) } -> strength(body, unread)
            body.any { it.startsWith("1. ") } -> circuit(body, unread)
            else -> conditioning(body, unread)
        }
        return ParsedSection(content, note?.takeIf { it.isNotEmpty() }?.joinToString(" "), unread)
    }

    private fun focus(body: List<String>): SectionContent {
        val short = body.indexOfFirst { it.startsWith("Short on time?") }.let { if (it < 0) body.size else it }
        return SectionContent.Focus(
            movement = body[0],
            cues = body.subList(minOf(1, short), short).joinToString(" "),
            shortVersion = body.drop(short).joinToString(" ").removePrefix("Short on time? ").takeIf { it.isNotEmpty() },
        )
    }

    private fun strength(body: List<String>, unread: MutableList<String>): SectionContent {
        var planned: Int? = null
        var rest: Span? = null
        val warmups = mutableListOf<PlannedSet>()
        val sets = mutableListOf<PlannedSet>()
        for (l in body.drop(1)) {
            try {
                val head = WORKING_SETS.find(l)
                if (head != null) {
                    planned = int(head.at(1))
                    rest = seconds(head.at(2), head.at(3), head.at(4))
                    continue
                }
                val m = SET.find(l)
                val text = m?.at(2)
                val reps = text?.let { SET_REPS.find(it) }
                if (m == null || text == null || reps == null) {
                    unread += l
                    continue
                }
                val set = PlannedSet(
                    reps = if (reps.at(3) != null) null else span(reps.at(1), reps.at(2)),
                    perSide = reps.at(4) != null,
                    tempo = TEMPO.find(text)?.at(1),
                    rpe = SET_RPE.find(text)?.let { span(it.at(1), it.at(2)) },
                    loadOfSet = SET_LOAD.find(text)?.at(1)?.let(::int),
                )
                if (m.at(1)!!.startsWith("Warm")) warmups += set else sets += set
            } catch (e: NumberTooLarge) {
                unread += l
            }
        }
        if (planned != sets.size) unread += "${sets.size} sets read, ${planned ?: "none"} announced"
        return SectionContent.Strength(body[0], rest, warmups, sets)
    }

    private fun circuit(body: List<String>, unread: MutableList<String>): SectionContent {
        var rounds: Span? = null
        var before: Move? = null
        val moves = mutableListOf<Move>()
        for (l in body) {
            try {
                val rest = REST.find(l)
                val count = ROUNDS.find(l)
                val numbered = NUMBERED.find(l)
                when {
                    count != null -> rounds = span(count.at(1), count.at(2))
                    numbered != null -> dosedMove(numbered.at(1)!!)?.let { moves += it } ?: run { unread += l }
                    l == "+" -> Unit
                    l == "directly into" && moves.isNotEmpty() -> moves.changeLast { it.copy(restSeconds = Span(0)) }
                    rest != null && moves.isNotEmpty() ->
                        moves.changeLast { it.copy(restSeconds = seconds(rest.at(1), rest.at(2), rest.at(3))) }
                    moves.isEmpty() && dosedMove(l) != null -> before = dosedMove(l)
                    else -> unread += l
                }
            } catch (e: NumberTooLarge) {
                unread += l
            }
        }
        return SectionContent.Circuit(rounds, before, moves)
    }

    private fun conditioning(body: List<String>, unread: MutableList<String>): SectionContent {
        val parts = mutableListOf<ConditioningPart>()
        for (l in body) {
            try {
                val rest = REST.find(l)
                val sets = ROUNDS.find(l)
                val part = parts.lastOrNull()
                fun change(f: (ConditioningPart) -> ConditioningPart) = parts.changeLast(f)
                fun add(move: Move?) = if (move != null) change { it.copy(moves = it.moves + move) } else unread += l

                val emom = EMOM.find(l)
                val roundsForTime = ROUNDS_FOR_TIME.find(l)
                val every = EVERY.find(l)
                val minute = EMOM_MINUTE.find(l)
                val clock = CLOCK.find(l)
                val scheme = SCHEME.find(l)
                val between = BETWEEN.find(l)
                when {
                    clock != null -> parts += ConditioningPart(
                        if (clock.at(2)!!.lowercase() == "running") PartFormat.LADDER else PartFormat.CONTINUOUS,
                        seconds = span(clock.at(1), null, 60),
                    )
                    emom != null -> parts += ConditioningPart(PartFormat.EMOM, span(emom.at(1), emom.at(2), 60), intervalSeconds = 60)
                    roundsForTime != null ->
                        parts += ConditioningPart(PartFormat.FOR_TIME, rounds = span(roundsForTime.at(1), roundsForTime.at(2)))
                    every != null -> parts += ConditioningPart(
                        PartFormat.INTERVAL,
                        rounds = span(every.at(3), every.at(4)),
                        intervalSeconds = int(every.at(1)) * 60 + int(every.at(2)),
                    )
                    minute != null && part?.format == PartFormat.EMOM ->
                        add(freeMove(minute.at(2)!!)?.copy(minute = int(minute.at(1))))
                    FOR_TIME.matches(l) -> parts += ConditioningPart(PartFormat.FOR_TIME)
                    sets != null -> parts += ConditioningPart(PartFormat.SETS, rounds = span(sets.at(1), sets.at(2)))
                    l == "Right into" || (rest == null && l == l.uppercase() && l.any(Char::isLetter)) -> Unit
                    part == null -> unread += l
                    rest != null -> {
                        val r = seconds(rest.at(1), rest.at(2), rest.at(3))
                        when {
                            rest.at(4).orEmpty().contains("between sets", true) || part.format == PartFormat.FOR_TIME ->
                                change { it.copy(restSeconds = r) }
                            part.moves.isNotEmpty() ->
                                change { p -> p.copy(moves = p.moves.dropLast(1) + p.moves.last().copy(restSeconds = r)) }
                            else -> unread += l
                        }
                    }
                    scheme != null -> change {
                        it.copy(
                            repScheme = scheme.at(1)!!.split("-").map(::int),
                            repsAddedPerRound = scheme.at(3)?.let(::int) ?: it.repsAddedPerRound,
                        )
                    }
                    between != null -> {
                        val text = between.at(1)!!
                        val move = freeMove(text.replace(Regex(""" \((\d+/side)\)"""), "").trim())
                        if (move == null) unread += l
                        else change { it.copy(betweenRounds = move.copy(note = PER_SIDE_NOTE.find(text)?.at(1) ?: move.note)) }
                    }
                    part.repScheme.isNotEmpty() -> add(Move(TEMPO.replaceFirst(l, "").trim(), tempo = TEMPO.find(l)?.at(1)))
                    else -> add(freeMove(l))
                }
            } catch (e: NumberTooLarge) {
                unread += l
            }
        }
        if (parts.isEmpty() || parts.any { it.moves.isEmpty() }) unread += "No exercise found in this part"
        return SectionContent.Conditioning(parts)
    }

    /** "Strict Bar Dip; 10 reps @30X0 Tempo" or "90 sec Cardio of Choice". */
    private fun dosedMove(line: String): Move? {
        val tempo = TEMPO.find(line)?.at(1)
        val base = TEMPO.replaceFirst(line, "").trim()
        if (";" in base) return dose(base.substringAfter(";"))?.copy(name = base.substringBefore(";").trim(), tempo = tempo)
        val m = TIMED_MOVE.find(base) ?: return null
        return Move(m.at(4)!!, seconds = seconds(m.at(1), m.at(2), m.at(3)), tempo = tempo)
    }

    /** "10-15 reps", "30 sec/side", "3 reps/side with 5 sec stretch": a move still without a name. */
    private fun dose(text: String): Move? {
        val t = text.trim().trimEnd('.')
        WITH_HOLD.find(t)?.let { return dose(it.at(1)!!)?.copy(holdSeconds = int(it.at(2))) }
        DOSE.find(t)?.let { m ->
            val isReps = m.at(3)!!.lowercase().startsWith("rep")
            return Move(
                name = "",
                reps = if (isReps) span(m.at(1), m.at(2)) else null,
                seconds = if (isReps) null else seconds(m.at(1), m.at(2), m.at(3)),
                perSide = m.at(4) != null,
                note = m.at(5),
            )
        }
        val m = DOSE_DISTANCE.find(t) ?: return null
        val n = int(m.at(1))
        return if (m.at(2) == "m") Move("", meters = Span(n), perSide = m.at(3) != null)
        else Move("", feet = n, perSide = m.at(3) != null)
    }

    /** The free lines of a conditioning piece: "15/12 Cal Bike", "5 DB Thruster 50/35". */
    private fun freeMove(line: String): Move? {
        val tempo = TEMPO.find(line)?.at(1)
        val t = TEMPO.replaceFirst(line, "").trim()
        NAME_X_DOSE.find(t)?.let { m ->
            val range = m.at(2) + (m.at(3)?.let { "-$it" } ?: "")
            return dose("$range ${m.at(4)}${m.at(5).orEmpty()}")?.copy(name = m.at(1)!!, tempo = tempo)
        }
        NAME_SECONDS.find(t)?.let { return Move(it.at(1)!!, seconds = span(it.at(2), null), note = it.at(3), tempo = tempo) }
        CALORIES.find(t)?.let { m ->
            val name = m.at(1) ?: m.at(4) ?: return null
            return Move(name, calories = Pair2(int(m.at(2)), int(m.at(3))), note = m.at(5), tempo = tempo)
        }
        SECONDS_NAME.find(t)?.let { return Move(it.at(3)!!, seconds = span(it.at(1), it.at(2)), tempo = tempo) }
        METERS_NAME.find(t)?.let { return Move(it.at(4)!!, meters = span(it.at(1), it.at(2)), perSide = it.at(3) != null, tempo = tempo) }
        RUN_METERS.find(t)?.let { return Move("Run", meters = span(it.at(2), null), tempo = tempo) }
        EITHER.find(t)?.let {
            return Move(it.at(2)!!, reps = span(it.at(1), null), alternative = Move(it.at(4)!!, reps = span(it.at(3), null)), tempo = tempo)
        }
        val m = REPS_NAME.find(t) ?: return null
        val load = LOAD.find(m.at(4)!!)
        return Move(
            name = (if (load != null) m.at(4)!!.substring(0, load.range.first) else m.at(4)!!).trim(),
            reps = span(m.at(1), m.at(2)),
            loadLb = load?.let { Pair2(int(it.at(1)), int(it.at(2))) },
            note = m.at(3),
            tempo = tempo,
        )
    }

    private fun <T> MutableList<T>.changeLast(f: (T) -> T) { this[lastIndex] = f(last()) }
}

package com.gorilla.timer.ui

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WEEKDAY = DateTimeFormatter.ofPattern("EEE", Locale.US)
private val SHORT = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val LONG = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

/** "Mon" */
fun LocalDate.weekday(): String = format(WEEKDAY)

/** "Dec 28" */
fun LocalDate.short(): String = format(SHORT)

/** "Mon, Dec 28" */
fun LocalDate.long(): String = format(LONG)

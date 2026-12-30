package com.gorilla.timer.core

import kotlin.math.roundToInt

private const val KG_PER_LB = 0.45359237

/** Pounds to kilos, to the nearest half kilo: 50 lb is 22.5 kg. */
fun kilos(lb: Int): Double = (lb * KG_PER_LB * 2).roundToInt() / 2.0

/** "22.5", "16". */
fun kiloText(kg: Double): String = if (kg == kg.toInt().toDouble()) "${kg.toInt()}" else "$kg"

private fun kiloPair(male: Int, female: Int): String =
    listOf(male, female).map { kiloText(kilos(it)) }.distinct().joinToString("/") + " kg"

internal fun Pair2.kilos(): String = kiloPair(male, female)

/**
 * "50/35", "(35/20)", "53/35#", "70#/53#": the program's loads, for men and women, in pounds. They come
 * after an exercise; "15/12 Cal Bike", "12/10 Pull Up", "24/20\"" and "5/side" aren't loads.
 */
private val POUNDS = Regex("""(?<=\(|@ |[A-Za-z)] )(\d{2,3})#?/(\d{2,3})#?(?=$|[),]| \(| or | Male)""")

/** The same line with its loads in kilos; the rest is untouched. */
fun inKilos(line: String): String = POUNDS.replace(line) { m ->
    val (male, female) = m.destructured
    if (male.toInt() > female.toInt()) kiloPair(male.toInt(), female.toInt()) else m.value
}

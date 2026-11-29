package com.hustlecorex.workout.domain

/**
 * Typing a run in. Pure text rules, so the sheet cannot hold a value that needs
 * an error message and the rules can be tested without a screen.
 *
 * Distance is typed, never stepped: 1.78 km on a treadmill is a number you read
 * off the display, not one you reach with a plus button. The phone's decimal
 * keypad gives a comma in some locales, so a comma is a dot.
 */

const val MAX_RUN_KM = 500.0
const val MAX_RUN_SEC = 24 * 3600

/** "1,78" -> "1.78". Digits and one separator, two decimals at most, three whole digits. */
fun cleanKmText(raw: String): String {
    val out = StringBuilder()
    var dot = false
    var decimals = 0
    var whole = 0
    for (ch in raw) {
        when {
            ch in '0'..'9' -> {
                if (dot) {
                    if (decimals < 2) { out.append(ch); decimals++ }
                } else if (whole < 3) {
                    out.append(ch); whole++
                }
            }
            (ch == '.' || ch == ',') && !dot -> {
                dot = true
                if (out.isEmpty()) out.append('0')
                out.append('.')
            }
        }
    }
    return out.toString()
}

/** Blank or a lone separator is zero. */
fun parseKm(text: String): Double = cleanKmText(text).toDoubleOrNull() ?: 0.0

/** Whole numbers only (minutes, seconds, heart rate, metres). */
fun cleanWholeText(raw: String, maxDigits: Int): String =
    raw.filter { it in '0'..'9' }.take(maxDigits)

fun parseWhole(text: String): Int = text.toIntOrNull() ?: 0

/** Seconds typed past 59 are fine, 90 s is a minute and a half. Nothing is clamped, so nothing is lost. */
fun runDurationSec(hours: Int, minutes: Int, seconds: Int): Int = hours * 3600 + minutes * 60 + seconds

/** A run needs a real distance and a real time. */
fun runInputValid(km: Double, durationSec: Int): Boolean =
    km >= 0.01 && km <= MAX_RUN_KM && durationSec in 1..MAX_RUN_SEC

/** Zero shows as an empty box with a hint, so typing starts clean. */
fun wholeToText(v: Int): String = if (v <= 0) "" else v.toString()

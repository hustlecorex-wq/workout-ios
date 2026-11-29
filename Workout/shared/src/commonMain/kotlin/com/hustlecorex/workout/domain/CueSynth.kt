package com.hustlecorex.workout.domain

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * THE TIMER SOUNDS AS NUMBERS (v25). 16-bit mono PCM, generated in code so the
 * app carries no audio files and nothing to licence. ui/session/Cues.kt plays
 * these; they live here, with no Android in them, so a JVM test can check that a
 * tick is a tick and a bell is a bell.
 *
 *   TICK  a short 1 kHz blip. Played at 3, 2, 1.
 *   GO    a longer, higher 1.5 kHz tone. Starts the timer, starts the next block.
 *   BELL  a struck bell: five inharmonic partials with their own decay, which is
 *         what makes it a bell and not a beep. About two seconds.
 *   WARN  (v26) two rising notes, 880 then 1320 Hz: "10 seconds of rest left".
 *         Two notes so it never passes for a tick.
 */
object CueSynth {
    const val RATE: Int = 22050

    const val TICK_HZ: Double = 1000.0
    const val GO_HZ: Double = 1500.0
    const val BELL_BASE_HZ: Double = 660.0
    const val WARN_LOW_HZ: Double = 880.0
    const val WARN_HIGH_HZ: Double = 1320.0

    val tick: ShortArray by lazy { tone(TICK_HZ, 0.09, 0.9) }
    val go: ShortArray by lazy { tone(GO_HZ, 0.38, 0.9) }
    val bell: ShortArray by lazy { bellPcm() }
    val warn: ShortArray by lazy { tone(WARN_LOW_HZ, 0.13, 0.9) + ShortArray((0.07 * RATE).toInt()) + tone(WARN_HIGH_HZ, 0.18, 0.9) }

    fun pcmFor(cue: Cue): ShortArray? = when (cue) {
        Cue.TICK -> tick
        Cue.GO -> go
        Cue.BELL -> bell
        Cue.WARN -> warn
        Cue.NONE -> null
    }

    /** A sine with a 6 ms fade in and a 25 ms fade out, so it never clicks. */
    fun tone(hz: Double, seconds: Double, volume: Double): ShortArray {
        val n = (seconds * RATE).toInt()
        val fadeIn = (0.006 * RATE).toInt().coerceAtLeast(1)
        val fadeOut = (0.025 * RATE).toInt().coerceAtLeast(1)
        return ShortArray(n) { i ->
            val env = when {
                i < fadeIn -> i / fadeIn.toDouble()
                i > n - fadeOut -> (n - i) / fadeOut.toDouble()
                else -> 1.0
            }
            (sin(2 * PI * hz * i / RATE) * env * volume * Short.MAX_VALUE).toInt().toShort()
        }
    }

    /** A hand bell: partials at 1, 2, 2.76, 5.4 and 8.93 times 660 Hz, the higher ones dying first. */
    private fun bellPcm(): ShortArray {
        val seconds = 2.2
        val n = (seconds * RATE).toInt()
        // ratio, level, decay per second
        val partials = listOf(
            Triple(1.0, 0.50, 1.6),
            Triple(2.0, 0.32, 2.2),
            Triple(2.76, 0.28, 2.8),
            Triple(5.4, 0.16, 4.5),
            Triple(8.93, 0.08, 7.0),
        )
        val attack = (0.004 * RATE).toInt().coerceAtLeast(1)
        val raw = DoubleArray(n) { i ->
            val t = i / RATE.toDouble()
            var sum = 0.0
            for ((ratio, level, decay) in partials) {
                sum += sin(2 * PI * BELL_BASE_HZ * ratio * t) * level * exp(-decay * t)
            }
            sum * (if (i < attack) i / attack.toDouble() else 1.0)
        }
        // Scaled so the loudest sample sits at 90% of full scale: loud, never clipped.
        val top = raw.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-9)
        return ShortArray(n) { i -> (raw[i] / top * 0.9 * Short.MAX_VALUE).toInt().toShort() }
    }
}

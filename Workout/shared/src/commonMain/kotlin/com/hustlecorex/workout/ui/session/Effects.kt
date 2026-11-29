package com.hustlecorex.workout.ui.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.hustlecorex.workout.domain.CueSynth
import com.hustlecorex.workout.platform.playWav
import com.hustlecorex.workout.platform.setKeepScreenOn
import com.hustlecorex.workout.platform.wavOf

/**
 * THE BEEP, THE BUZZ AND THE SCREEN LOCK.
 *
 * All three exist for the same reason: the phone is on the floor, face up, two
 * metres away, and you are upside down on a set of rings. Anything that needs
 * to be watched to be noticed does not work in that position.
 */

/**
 * Android used ToneGenerator's TONE_PROP_BEEP on the music stream. Here it is a
 * synthesised 0.22 s tone through the same mixable player as the timer cues, so
 * Spotify keeps playing underneath. Two beeps distinguish "round over" from
 * "workout over" without looking at the screen.
 */
fun beep(times: Int = 1) {
    val one = CueSynth.tone(BEEP_HZ, 0.22, 0.9)
    val pcm = if (times > 1) one + ShortArray((0.06 * CueSynth.RATE).toInt()) + one else one
    runCatching { playWav(wavOf(pcm, CueSynth.RATE), pcm.size * 1000L / CueSynth.RATE) }
}

private const val BEEP_HZ = 1000.0

/** Pattern is off/on/off/on milliseconds, matching the web version's shapes. */
val REST_DONE = longArrayOf(0, 120, 60, 120)
val TICK = longArrayOf(0, 35)
val FINISHED = longArrayOf(0, 120, 80, 120)

/**
 * Holds the screen awake for as long as this composable is on screen.
 *
 * A 180 second rest between squat sets is longer than any sane auto-lock, so
 * without this the phone locks during every single rest and the next set starts
 * with a Face ID or a passcode. iPhone: UIApplication.idleTimerDisabled.
 *
 * Scoped to the screens that run a clock rather than the whole app on purpose:
 * leaving it on globally would hold the screen awake while you read last month's
 * charts on the sofa, and that is a flat battery for no reason.
 */
@Composable
fun KeepScreenOn() {
    DisposableEffect(Unit) {
        setKeepScreenOn(true)
        onDispose { setKeepScreenOn(false) }
    }
}

/**
 * The buzz. Android played the waveform patterns above on the vibrator. iOS has
 * no custom vibration patterns outside Core Haptics, so the Taptic Engine plays
 * the closest system feedback: a firm confirm for a rest or a session finished,
 * a light tick for a countdown second.
 */
@Composable
fun rememberHaptics(): (LongArray) -> Unit {
    val haptics = LocalHapticFeedback.current
    return { pattern ->
        val type = if (pattern.size > 2) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
        runCatching { haptics.performHapticFeedback(type) }
    }
}

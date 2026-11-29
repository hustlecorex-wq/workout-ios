package com.hustlecorex.workout.ui.session

import com.hustlecorex.workout.domain.Cue
import com.hustlecorex.workout.domain.CueSynth
import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.platform.playWav
import com.hustlecorex.workout.platform.wavOf

/**
 * PLAYS THE TIMER SOUNDS (v25): the tick, the go tone and the bell from
 * domain/CueSynth.kt.
 *
 * The waveforms are the Android ones, synthesised in common code and wrapped in a
 * WAV. iPhone: AVAudioPlayer in a MIXABLE audio session, so the sound plays over
 * Spotify and pauses nothing (v30: music never stops for a timer sound), and goes
 * to the earbuds when they are connected and to the speaker when they are not.
 *
 * Each sound plays on its own and returns at once, so a timer tick never blocks the
 * screen, and a two-second bell never holds up the ticks behind it.
 */
object Cues {
    /** Kept so the app root reads as it did on Android. The sounds need nothing from the context. */
    @Suppress("UNUSED_PARAMETER")
    fun init(context: Context) = Unit

    private val cache = HashMap<Cue, ByteArray>()

    fun play(cue: Cue) {
        val pcm = CueSynth.pcmFor(cue) ?: return
        val wav = cache.getOrPut(cue) { wavOf(pcm, CueSynth.RATE) }
        runCatching { playWav(wav, pcm.size * 1000L / CueSynth.RATE) }
    }
}

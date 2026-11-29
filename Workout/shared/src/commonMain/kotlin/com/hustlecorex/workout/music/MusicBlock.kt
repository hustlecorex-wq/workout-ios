package com.hustlecorex.workout.music

import com.hustlecorex.workout.data.AppScope
import com.hustlecorex.workout.domain.MusicHold
import com.hustlecorex.workout.domain.activeHold
import com.hustlecorex.workout.domain.decodeHold
import com.hustlecorex.workout.domain.encodeHold
import com.hustlecorex.workout.domain.renewHold
import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.platform.MusicSession
import com.hustlecorex.workout.platform.System
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * BLOCKS SPOTIFY WHILE A NO-MUSIC SESSION IS OPEN (v28), iPhone edition.
 *
 * ANDROID did it with Notification access: MediaSessionManager listed every
 * media session on the phone and the app pressed pause on any music app that
 * reported PLAYING, foreground or background.
 *
 * iOS has no such access for any app. What it has is the audio session: an app
 * that makes a NON-mixable playback session active interrupts every other app's
 * audio, the way a phone call does, and Spotify pauses. So while a hold is open
 * (MusicSession on iOS):
 *   - opening the hold, and every renewal (each logged set), interrupts others;
 *   - every few seconds, if another app is playing again, it is interrupted again;
 *   - releasing the hold deactivates the session with notifyOthersOnDeactivation,
 *     so Spotify may resume by itself.
 * The re-check only runs while the app is in front (iOS suspends it otherwise),
 * so music started with the app in the background plays until the app is opened.
 *
 * The holds, their keys, labels and safety ends are the Android ones (domain
 * Music.kt), stored the same way, so a block survives the app being closed.
 */
object MusicBlock {
    private const val PREFS = "music_block"
    private const val RECHECK_MS = 4_000L

    private val lock = SynchronizedObject()
    private var app: Context? = null
    private val holds = LinkedHashMap<String, MusicHold>()
    private var blocking = false
    private var enforcer: Job? = null

    private val _active = MutableStateFlow<MusicHold?>(null)
    /** The hold naming the block right now, null when music is free. */
    val active: StateFlow<MusicHold?> = _active

    private val _paused = MutableStateFlow(0)
    /** How many times music was interrupted during the current block. */
    val pausedCount: StateFlow<Int> = _paused

    /** App start, and every entry point below. Cheap after the first call. */
    fun init(context: Context) {
        synchronized(lock) {
            if (app != null) return
            val c = context.applicationContext
            app = c
            val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.all.forEach { (key, value) -> decodeHold(key, value as? String)?.let { holds[key] = it } }
        }
        refresh()
    }

    /** iOS needs no permission to interrupt other audio, so this is true there. */
    @Suppress("UNUSED_PARAMETER")
    fun hasAccess(context: Context): Boolean = MusicSession.canPause

    /**
     * Opens or renews a hold. [minutes] is the safety end: the caller releases it
     * when the session closes, this is only for a session that never does.
     */
    fun hold(context: Context, key: String, label: String, minutes: Int) {
        init(context)
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val next = renewHold(holds[key], key, label, minutes, now)
            if (activeHold(holds.values, now) == null) _paused.value = 0
            holds[key] = next
            save(context)
        }
        refresh()
        // A renewal is a logged set: if music crept back in, stop it now.
        if (blocking && MusicSession.otherAudioPlaying()) interrupt()
    }

    fun release(context: Context, key: String) {
        init(context)
        synchronized(lock) {
            if (holds.remove(key) == null) return
            save(context)
        }
        refresh()
    }

    fun isBlocking(now: Long = System.currentTimeMillis()): Boolean =
        synchronized(lock) { activeHold(holds.values, now) != null }

    /** Kept for the screens that call it on Android. Nothing to attach to on iOS. */
    fun attach() = Unit

    private fun save(context: Context) {
        val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear()
        holds.values.forEach { e.putString(it.key, encodeHold(it)) }
        e.apply()
    }

    private fun interrupt() {
        runCatching { MusicSession.interruptOthers() }
        _paused.value = _paused.value + 1
    }

    private fun refresh() {
        val now = System.currentTimeMillis()
        val a = synchronized(lock) {
            holds.values.filter { it.until <= now }.map { it.key }.forEach { holds.remove(it) }
            activeHold(holds.values, now)
        }
        _active.value = a
        if (a != null && !blocking) {
            blocking = true
            runCatching { MusicSession.interruptOthers() }
            enforcer?.cancel()
            enforcer = AppScope.io.launch {
                while (isActive) {
                    delay(RECHECK_MS)
                    refresh()
                    if (!blocking) break
                    if (runCatching { MusicSession.otherAudioPlaying() }.getOrDefault(false)) interrupt()
                }
            }
        } else if (a == null && blocking) {
            blocking = false
            enforcer?.cancel()
            enforcer = null
            runCatching { MusicSession.releaseOthers() }
        }
    }
}

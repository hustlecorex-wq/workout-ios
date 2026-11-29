package com.hustlecorex.workout.platform

import androidx.compose.runtime.Composable
import io.ktor.client.engine.HttpClientEngineFactory

/**
 * EVERYTHING THE COMMON CODE NEEDS FROM THE PHONE, in one place.
 *
 * Each `expect` here has an iOS actual (iosMain/.../platform) and a desktop stand-in
 * (desktopMain/.../platform). The Android app did these with Android APIs; the
 * comment on each says what it replaces.
 */

/** "iOS" or "Desktop". Goes into the User-Agent of the sync requests. */
expect val platformName: String

// ── Secrets (replaces EncryptedSharedPreferences) ───────────────────────────

/**
 * A secret by key, from the iOS Keychain (this app's own access group). Null when
 * absent or when the Keychain refused. The desktop keeps a plain file: it is a dev
 * stand-in, not a place real keys live.
 */
internal expect fun secureRead(key: String): String?

/** Stores the secret, or deletes it for null. False when the store refused. */
internal expect fun secureWrite(key: String, value: String?): Boolean

/**
 * Tick's device token, written by the Tick iPhone app into the shared Keychain group
 * `<TeamID>.com.mikolas.tick.shared` (service com.mikolas.tick, account token).
 * Null = no Tick on this phone, and the bridge stays off, the same as an Android
 * build with no tick.properties.
 */
expect fun tickDeviceToken(): String?

/**
 * A link value the build baked in: on the iPhone an Info.plist key that CI fills from
 * GitHub secrets (never from git), the counterpart of Android's BuildConfig tokens.
 * Null when the build has none, which is every local build. See BuildLinks.
 */
expect fun buildDefault(key: String): String?

// ── Network ─────────────────────────────────────────────────────────────────

/**
 * False on the desktop stand-in unless WORKOUT_DESKTOP_LIVE_WRITES=1: the dashboard
 * API needs no key, so a tick clicked on the PC would otherwise land in the live
 * dashboard tables. Reads still go through. Always true on the iPhone.
 */
internal expect val liveWritesAllowed: Boolean

/** Darwin (NSURLSession) on iOS, the JDK HttpClient on the desktop. */
internal expect fun httpEngine(): HttpClientEngineFactory<*>

/** What kind of failure a platform exception is, for the sync messages. */
enum class NetFailure { TIMEOUT, NO_HOST, TLS, REFUSED, OFFLINE, OTHER }

internal expect fun classifyNetworkFailure(t: Throwable): NetFailure

// ── Screen, sound, haptics ──────────────────────────────────────────────────

/** Replaces View.keepScreenOn: iOS idleTimerDisabled. */
expect fun setKeepScreenOn(on: Boolean)

/**
 * Plays a short mono 16-bit WAV (built from CueSynth's PCM) and returns at once.
 * Plays over whatever music is on and takes no audio focus, like Android's
 * USAGE_MEDIA AudioTrack.
 */
expect fun playWav(wav: ByteArray, durationMs: Long)

// ── The no-music block (replaces the NotificationListener + MediaSessionManager) ──

expect object MusicSession {
    /**
     * True when this platform can stop other apps' music at all. iOS needs no
     * permission for it, so there is nothing to ask for.
     */
    val canPause: Boolean

    /**
     * Interrupts other apps' audio: on iOS a NON-mixable playback session is made
     * active, which pauses Spotify the way a phone call does.
     */
    fun interruptOthers()

    /** Lets other apps play again, telling them they may resume. */
    fun releaseOthers()

    /** True while another app is playing audio right now. */
    fun otherAudioPlaying(): Boolean
}

// ── The daily reminder (replaces AlarmManager + receivers + WorkManager) ──────

/** One weekday's reminder: weekday 1 = Monday .. 7 = Sunday (ISO). */
data class WeeklyReminder(
    val isoWeekday: Int,
    val hour: Int,
    val minute: Int,
    val title: String,
    val body: String,
    val expanded: String,
    val trainable: Boolean,
)

expect object ReminderScheduler {
    /** Asks for notification permission once. Saying no costs the reminder and nothing else. */
    fun requestPermission()

    /** Replaces every pending reminder with these (repeating weekly). */
    fun schedule(items: List<WeeklyReminder>)

    fun cancelAll()
}

// ── Progress photos (replaces PickMultipleVisualMedia + BitmapFactory) ──────

/**
 * Returns a launcher. Each picked photo arrives as JPEG bytes already shrunk to
 * 1600 px on the long side, the same as the Android upload path.
 */
@Composable
expect fun rememberPhotoPicker(max: Int, onPicked: (List<ByteArray>) -> Unit): () -> Unit

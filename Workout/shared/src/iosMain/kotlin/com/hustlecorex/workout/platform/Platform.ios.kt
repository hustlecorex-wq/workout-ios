@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.hustlecorex.workout.platform

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.otherAudioPlaying
import platform.AVFAudio.setActive
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIApplication
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionForeground
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationCategoryOptionNone
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.Foundation.NSDateComponents
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual val platformName: String = "iOS"

internal actual val liveWritesAllowed: Boolean = true

// ── Prefs: one NSUserDefaults string per prefs file ─────────────────────────

internal actual fun readPrefsFile(name: String): String? =
    NSUserDefaults.standardUserDefaults.stringForKey("prefs.$name")

internal actual fun writePrefsFile(name: String, json: String) {
    NSUserDefaults.standardUserDefaults.setObject(json, forKey = "prefs.$name")
}

// ── Network ─────────────────────────────────────────────────────────────────

internal actual fun httpEngine(): HttpClientEngineFactory<*> = Darwin

/**
 * NSURLSession reports the reason as an NSURLErrorDomain code, carried in the
 * exception text Ktor builds from the NSError ("... Code=-1009 ..."). Read off the
 * text so this does not depend on the shape of Ktor's Darwin exception class.
 */
internal actual fun classifyNetworkFailure(t: Throwable): NetFailure {
    var c: Throwable? = t
    val codeRe = Regex("Code=(-?\\d+)")
    while (c != null) {
        val code = c.message?.let { codeRe.find(it)?.groupValues?.get(1)?.toIntOrNull() }
        if (code != null) {
            return when (code) {
                -1001 -> NetFailure.TIMEOUT // NSURLErrorTimedOut
                -1003, -1006 -> NetFailure.NO_HOST // CannotFindHost, DNSLookupFailed
                -1004 -> NetFailure.REFUSED // CannotConnectToHost
                -1009, -1005, -1020, -1018, -1019 -> NetFailure.OFFLINE // NotConnected, ConnectionLost, DataNotAllowed, roaming, call active
                -1200, -1201, -1202, -1203, -1204, -1205, -1206 -> NetFailure.TLS // SecureConnectionFailed, certificate errors
                else -> NetFailure.OTHER
            }
        }
        c = c.cause
    }
    return NetFailure.OTHER
}

// ── Screen ──────────────────────────────────────────────────────────────────

actual fun setKeepScreenOn(on: Boolean) {
    dispatch_async(dispatch_get_main_queue()) {
        UIApplication.sharedApplication.idleTimerDisabled = on
    }
}

// ── Sound and the no-music block: one AVAudioSession ────────────────────────

/**
 * The app's audio session has two states:
 *   - MIXABLE (the normal state): playback category with mixWithOthers. The timer
 *     cues play over Spotify and nothing pauses, as on Android (v30).
 *   - BLOCKING (a no-music hold is open): playback WITHOUT mixWithOthers, active.
 *     Activating it interrupts every other app's audio, as a call does.
 * Playback category rather than ambient so the cues still sound with the ring /
 * silent switch on silent, as Android's media stream did.
 */
private object AudioState {
    var blocking = false
    var configured = false

    fun mixable() {
        val s = AVAudioSession.sharedInstance()
        s.setCategory(AVAudioSessionCategoryPlayback, withOptions = AVAudioSessionCategoryOptionMixWithOthers, error = null)
        s.setActive(true, error = null)
        configured = true
    }

    fun ensure() {
        if (!configured && !blocking) mixable()
    }
}

/** The last few players, held so they are not freed while they play. */
private val players = ArrayDeque<AVAudioPlayer>()

actual fun playWav(wav: ByteArray, durationMs: Long) {
    val data = wav.toNSData()
    dispatch_async(dispatch_get_main_queue()) {
        runCatching {
            AudioState.ensure()
            val player = AVAudioPlayer(data = data, error = null)
            player.prepareToPlay()
            player.play()
            players.addLast(player)
            // A bell is 2.2 s and a countdown plays at most a few cues a second:
            // by the time a player is the 13th newest it has long finished.
            while (players.size > 12) players.removeFirst()
        }
    }
}

actual object MusicSession {
    actual val canPause: Boolean = true

    actual fun interruptOthers() {
        dispatch_async(dispatch_get_main_queue()) {
            runCatching {
                val s = AVAudioSession.sharedInstance()
                s.setCategory(AVAudioSessionCategoryPlayback, withOptions = 0uL, error = null)
                s.setActive(true, error = null)
                AudioState.blocking = true
            }
        }
    }

    actual fun releaseOthers() {
        dispatch_async(dispatch_get_main_queue()) {
            runCatching {
                AudioState.blocking = false
                val s = AVAudioSession.sharedInstance()
                // notifyOthersOnDeactivation is what lets Spotify resume by itself.
                s.setActive(false, withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, error = null)
                AudioState.mixable()
            }
        }
    }

    actual fun otherAudioPlaying(): Boolean =
        runCatching { AVAudioSession.sharedInstance().otherAudioPlaying }.getOrDefault(false)
}

// ── The daily reminder: seven repeating weekly calendar notifications ───────

actual object ReminderScheduler {
    /** The notification category with the Start button (AppDelegate.swift routes it). */
    const val CATEGORY = "WORKOUT_DAY"
    const val ACTION_START = "START_TODAY"
    private val ids: List<String> = (1..7).map { "workout.daily.$it" }

    private val center: UNUserNotificationCenter
        get() = UNUserNotificationCenter.currentNotificationCenter()

    actual fun requestPermission() {
        center.requestAuthorizationWithOptions(
            UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge,
        ) { _, _ -> }
    }

    actual fun schedule(items: List<WeeklyReminder>) {
        val start = UNNotificationAction.actionWithIdentifier(
            ACTION_START,
            title = "Start",
            options = UNNotificationActionOptionForeground,
        )
        val category = UNNotificationCategory.categoryWithIdentifier(
            CATEGORY,
            actions = listOf(start),
            intentIdentifiers = emptyList<String>(),
            options = UNNotificationCategoryOptionNone,
        )
        center.setNotificationCategories(setOf(category))
        center.removePendingNotificationRequestsWithIdentifiers(ids)
        items.forEach { r ->
            val content = UNMutableNotificationContent().apply {
                setTitle(r.title)
                setBody(r.expanded)
                setSound(UNNotificationSound.defaultSound)
                setThreadIdentifier("workout.daily")
                // No session on a rest day, so no Start button.
                if (r.trainable) setCategoryIdentifier(CATEGORY)
            }
            val at = NSDateComponents()
            // NSDateComponents.weekday is Sunday = 1 .. Saturday = 7.
            at.weekday = (r.isoWeekday % 7 + 1).toLong()
            at.hour = r.hour.toLong()
            at.minute = r.minute.toLong()
            val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(at, repeats = true)
            val request = UNNotificationRequest.requestWithIdentifier(
                "workout.daily.${r.isoWeekday}",
                content = content,
                trigger = trigger,
            )
            center.addNotificationRequest(request, withCompletionHandler = null)
        }
    }

    actual fun cancelAll() {
        center.removePendingNotificationRequestsWithIdentifiers(ids)
    }
}

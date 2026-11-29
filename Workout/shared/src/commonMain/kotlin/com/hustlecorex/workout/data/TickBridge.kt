package com.hustlecorex.workout.data

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.platform.Http
import com.hustlecorex.workout.platform.tickDeviceToken
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Tells Tick (the to-do app) how much of today's training is done, so its
 * "Training" non-negotiable ticks itself.
 *
 * "Done" here means every part of today's plan except the sauna: the lift (when
 * it is a lifting day) and each tracker item (rope, boxing, neck, mobility, the
 * runs). The weigh-in and the monthly photos are not training and do not count.
 * A day with nothing to do reports 0 of 0, which Tick shows as a rest day.
 *
 * iPhone port: Android read a build-time token from the gitignored
 * tick.properties. On the iPhone the token is the one the Tick app itself already
 * holds, read from the Keychain group the two apps share (platform
 * tickDeviceToken()). Tick accepts its own device tokens on /api/daily/signal.
 * No Tick app signed in on this phone = no token = the bridge does nothing at all.
 *
 * Sent after every tick, finished workout and app start, debounced. Not queued:
 * each send carries the whole current state, so the next one catches up.
 */
object TickBridge {
    const val TICK_URL = "https://mikolas-tick.vercel.app"
    private var pending: Job? = null

    private fun token(): String? = runCatching { tickDeviceToken() }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    fun push(context: Context, repo: WorkoutRepository) {
        val token = token() ?: return
        pending?.cancel()
        pending = AppScope.io.launch {
            // The tick that triggered this is written a moment after it starts the send.
            delay(700)
            runCatching { send(repo, token) }
        }
    }

    private suspend fun send(repo: WorkoutRepository, token: String) {
        val t = repo.trainingForTick()
        val body = buildJsonObject {
            put("key", "training")
            put("day", t.day)
            put("planned", t.planned)
            put("done", t.done)
            put("weekly", JsonArray(t.weekly.map { JsonPrimitive(it) }))
        }.toString()
        Http.request(
            "POST",
            "$TICK_URL/api/daily/signal",
            mapOf(
                "Content-Type" to "application/json",
                "Authorization" to "Bearer $token",
                "X-TZ" to TimeZone.currentSystemDefault().id,
            ),
            body,
            timeoutMs = 15_000,
        )
        // Android also woke Tick's widget with a broadcast here. iOS has no way for
        // one app to reload another app's widget; Tick's own refresh picks it up.
    }
}

/** Today's training in Tick's terms. weekly is Sunday-first, parts per weekday. */
data class TickTraining(val day: String, val planned: Int, val done: Int, val weekly: List<Int>)

package com.hustlecorex.workout.data

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.platform.Http
import com.hustlecorex.workout.platform.secureRead
import com.hustlecorex.workout.platform.secureWrite
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Sends the tape measurements and the smart-scale readings to the Body app
 * (mikolas-body.vercel.app), which draws them next to the weight and
 * the photos. Weights and photos already reach the dashboard tables the Body
 * app reads, so only these two travel here.
 *
 * Its own narrow token reaches only POST /api/body/sync. Without it this does
 * nothing.
 *
 * iPhone port: Android baked the address and token in at build time from the
 * gitignored body.properties. An iPhone build has no such file, so both are typed
 * once in Settings > Sync and kept in the Keychain, like the Supabase key. Nothing
 * is in the repo.
 *
 * Each send carries the whole history (a few dozen numbers a year), so there is
 * no queue: a send that fails is caught up by the next save or app start.
 */
object BodySync {
    const val DEFAULT_URL = "https://mikolas-body.vercel.app"
    private const val K_URL = "body_os_url"
    private const val K_TOKEN = "body_os_token"

    private var pending: Job? = null

    fun url(): String = secureRead(K_URL)?.takeIf { it.isNotBlank() } ?: DEFAULT_URL
    fun token(): String = secureRead(K_TOKEN).orEmpty()

    /** Saves the link. A blank token switches the sync off. */
    fun save(url: String, token: String) {
        secureWrite(K_URL, url.trim().trimEnd('/').ifEmpty { null })
        secureWrite(K_TOKEN, token.trim().ifEmpty { null })
    }

    val configured: Boolean get() = url().isNotEmpty() && token().isNotEmpty()

    fun push(context: Context) {
        if (!configured) return
        val app = context.applicationContext
        pending?.cancel()
        pending = AppScope.io.launch {
            delay(500)
            runCatching { send(app) }
        }
    }

    private suspend fun send(context: Context) {
        MeasureStore.load(context)
        val measurements = JsonObject(
            MeasureStore.sets.value.mapValues { (_, m) ->
                JsonObject(m.entries.associate { (site, cm) -> site.name to JsonPrimitive(cm) })
            },
        )
        val scale = JsonObject(
            MeasureStore.scale.value.mapValues { (_, s) ->
                buildJsonObject {
                    s.fatPct?.let { put("fat", JsonPrimitive(it)) }
                    s.muscleKg?.let { put("muscle", JsonPrimitive(it)) }
                }
            },
        )
        if (measurements.isEmpty() && scale.isEmpty()) return
        val body = buildJsonObject {
            put("measurements", measurements)
            put("scale", scale)
        }.toString()
        Http.request(
            "POST",
            url() + "/api/body/sync",
            mapOf("Content-Type" to "application/json", "Authorization" to "Bearer " + token()),
            body,
            timeoutMs = 15_000,
        )
    }
}

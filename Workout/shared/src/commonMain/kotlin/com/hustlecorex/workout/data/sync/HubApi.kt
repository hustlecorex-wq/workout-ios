package com.hustlecorex.workout.data.sync

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.platform.Http
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64

/**
 * THE PHONE'S LINE TO THE DASHBOARD API (app.hustlecorex.com), for everything
 * that is not a workout row: the morning weight, the week-tracker ticks, rope
 * skill statuses and the monthly progress photos.
 *
 * Why the API and not PostgREST like WorkoutSync: these writes land in real
 * column tables and a storage bucket, and the server already has the upsert
 * rules for them (one weight per day, one tick per item per day, one photo set
 * per day). Going through it keeps those rules in one place. The routes are the
 * same ones the PC dashboard calls.
 *
 * Small writes go through the OUTBOX: saved first, sent in the background, and
 * retried on the next launch if the phone had no signal. Photos are not queued
 * (too big to park in preferences); that flow reports failure on screen.
 *
 * iPhone port: the calls are suspend functions over platform/Http.kt instead of
 * blocking HttpURLConnection calls. Same routes, same bodies, same role marker.
 */
object HubApi {
    const val BASE = "https://app.hustlecorex.com"

    private val json = Json { ignoreUnknownKeys = true }

    /** One HTTP call. Returns the body, or throws with the status in the message. */
    suspend fun call(method: String, path: String, body: String? = null, timeoutMs: Int = 20_000): String {
        // role=admin is the dashboard's legacy admin marker (API_AUTH=legacy,
        // the production default), the same thing the web app sends. If the
        // server is ever switched to strict these answer 401, and the outbox
        // keeps them queued instead of dropping them.
        val withRole = path + (if (path.contains('?')) "&" else "?") + "role=admin"
        val headers = buildMap {
            put("Accept", "application/json")
            if (body != null) put("Content-Type", "application/json")
        }
        val r = Http.request(method, BASE + withRole, headers, body, timeoutMs.toLong())
        if (r.status !in 200..299) throw IllegalStateException("HTTP ${r.status}: " + r.body.take(200))
        return r.body
    }

    // ─── Weight ───────────────────────────────────────────────────────────

    const val WEIGHT_DAY = "/api/health/weight-day"

    fun weightBody(date: String, kg: Double): String =
        buildJsonObject { put("date", date); put("weight", kg); put("source", "phone") }.toString()

    /** date -> kg for everything since `since`, newest write per day wins on the server. */
    suspend fun fetchWeights(since: String): Map<String, Double> {
        val raw = call("GET", "/api/health/weight?since=$since")
        val entries = json.parseToJsonElement(raw).jsonObject["entries"]?.jsonArray ?: return emptyMap()
        val out = HashMap<String, Double>()
        entries.forEach { e ->
            val o = e.jsonObject
            val d = o["date"]?.jsonPrimitive?.content ?: return@forEach
            val w = o["weight"]?.jsonPrimitive?.doubleOrNull ?: return@forEach
            out[d] = w
        }
        return out
    }

    // ─── Photos ───────────────────────────────────────────────────────────

    /** True when this month already has a photo set on the server. */
    suspend fun photosDoneThisMonth(): Boolean {
        val raw = call("GET", "/api/training/photos/due")
        val due = json.parseToJsonElement(raw).jsonObject["due"]?.jsonPrimitive?.content
        return due == "false"
    }

    /**
     * Uploads up to five images and saves them as one dated set. Each image arrives
     * already shrunk to 1600px on the long side and re-encoded as JPEG by the photo
     * picker (platform code): a raw phone photo is 3-5 MB, over the server's body
     * limit once base64'd.
     */
    suspend fun uploadPhotoSet(
        jpegs: List<ByteArray>,
        date: String,
        weightKg: Double?,
        onProgress: (done: Int, total: Int) -> Unit,
    ) {
        val urls = ArrayList<String>()
        jpegs.take(5).forEachIndexed { i, bytes ->
            onProgress(i, jpegs.size)
            val b64 = Base64.Default.encode(bytes)
            val body = buildJsonObject { put("imageData", "data:image/jpeg;base64,$b64") }.toString()
            val raw = call("POST", "/api/training/photos/upload", body, timeoutMs = 60_000)
            val url = json.parseToJsonElement(raw).jsonObject["url"]?.jsonPrimitive?.content
                ?: throw IllegalStateException("The server did not return a photo address.")
            urls.add(url)
        }
        onProgress(jpegs.size, jpegs.size)
        val set = buildJsonObject {
            put("takenOn", date)
            put("urls", buildJsonArray { urls.forEach { add(JsonPrimitive(it)) } })
            if (weightKg != null) put("weightKg", weightKg)
        }.toString()
        call("POST", "/api/training/photos", set)
    }
}

/**
 * The outbox: small API writes that must reach the dashboard eventually.
 * Stored as a JSON array in preferences, oldest first. flush() sends in order
 * and stops at the first failure, so a later write never overtakes an earlier
 * one for the same row (tick then untick must arrive in that order).
 *
 * iPhone port: one flush at a time (a Mutex, since the sends suspend), and a job
 * added while a flush is sending is kept: the flush drops only the jobs it sent.
 */
object Outbox {
    private const val PREFS = "hub_outbox"
    private const val KEY = "jobs"
    private val lock = SynchronizedObject()
    private val flushing = Mutex()

    private fun read(context: Context): JsonArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return runCatching { Json.parseToJsonElement(prefs.getString(KEY, "[]") ?: "[]").jsonArray }
            .getOrDefault(JsonArray(emptyList()))
    }

    private fun write(context: Context, jobs: JsonArray) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, jobs.toString()).apply()
    }

    fun add(context: Context, method: String, path: String, body: String?) {
        synchronized(lock) {
            val job = buildJsonObject {
                put("m", method)
                put("p", path)
                if (body != null) put("b", body)
            }
            write(context, JsonArray(read(context) + job))
        }
    }

    /** The days with a weigh-in still waiting to be sent. For those the phone's copy is the newer one. */
    fun pendingWeightDates(context: Context): Set<String> =
        synchronized(lock) { read(context) }.mapNotNull { job ->
            runCatching {
                val o = job.jsonObject
                if (o["p"]?.jsonPrimitive?.content != HubApi.WEIGHT_DAY) return@runCatching null
                Json.parseToJsonElement(o["b"]!!.jsonPrimitive.content).jsonObject["date"]?.jsonPrimitive?.content
            }.getOrNull()
        }.toSet()

    /** Returns how many jobs are still waiting. */
    suspend fun flush(context: Context): Int = flushing.withLock {
        val jobs = synchronized(lock) { read(context) }
        var sent = 0
        for (j in jobs) {
            val o = j as? JsonObject
            if (o == null) { sent++; continue }
            val ok = runCatching {
                HubApi.call(
                    o["m"]!!.jsonPrimitive.content,
                    o["p"]!!.jsonPrimitive.content,
                    o["b"]?.jsonPrimitive?.content,
                )
            }
            if (ok.isFailure) {
                // A 4xx will never succeed on retry. Drop it rather than
                // block every write behind it forever - except 401/403,
                // which is an auth setting, not a bad row, and must wait.
                val msg = ok.exceptionOrNull()?.message ?: ""
                val auth = msg.startsWith("HTTP 401") || msg.startsWith("HTTP 403")
                if (!auth && Regex("^HTTP 4\\d\\d").containsMatchIn(msg)) { sent++; continue }
                break
            }
            sent++
        }
        synchronized(lock) {
            val left = JsonArray(read(context).drop(sent))
            write(context, left)
            left.size
        }
    }
}

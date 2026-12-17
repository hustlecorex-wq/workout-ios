package com.hustlecorex.workout.data

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.data.sync.HubApi
import com.hustlecorex.workout.data.sync.Outbox
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.hustlecorex.workout.platform.Calendar
import com.hustlecorex.workout.platform.System
import com.hustlecorex.workout.platform.format
import kotlin.concurrent.Volatile

/**
 * THE MORNING WEIGH-IN AND THE MONTHLY PHOTO SET, on the phone.
 *
 * Kept in preferences rather than Room on purpose: the database is version 1
 * with real history in it, and a new table means a real Migration. This is a
 * date -> kg map and a set of months, small enough that preferences are the
 * right size anyway.
 *
 * The PC dashboard is the other half. A weight saved here goes out through the
 * outbox to PUT /api/health/weight-day (one row per date, so fixing a typo
 * edits rather than duplicates), and a weight logged anywhere else (Morning
 * Focus, the PC) comes back through refresh(), on launch and every time the app
 * comes to the front.
 */
object BodyStore {
    private const val PREFS = "body_store"
    private const val K_WEIGHTS = "weights"
    private const val K_PHOTO_MONTHS = "photo_months"

    private val _weights = MutableStateFlow<Map<String, Double>>(emptyMap())
    val weights: StateFlow<Map<String, Double>> = _weights

    private val _photoMonths = MutableStateFlow<Set<String>>(emptySet())
    val photoMonths: StateFlow<Set<String>> = _photoMonths

    @Volatile private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _weights.value = runCatching {
            Json.parseToJsonElement(p.getString(K_WEIGHTS, "{}") ?: "{}").jsonObject
                .mapNotNull { (k, v) -> v.jsonPrimitive.doubleOrNull?.let { k to it } }.toMap()
        }.getOrDefault(emptyMap())
        _photoMonths.value = runCatching {
            Json.parseToJsonElement(p.getString(K_PHOTO_MONTHS, "[]") ?: "[]").jsonArray
                .map { it.jsonPrimitive.content }.toSet()
        }.getOrDefault(emptySet())
    }

    private fun persist(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit()
            .putString(K_WEIGHTS, JsonObject(_weights.value.mapValues { JsonPrimitive(it.value) }).toString())
            .putString(K_PHOTO_MONTHS, kotlinx.serialization.json.JsonArray(_photoMonths.value.map { JsonPrimitive(it) }).toString())
            .apply()
    }

    fun saveWeight(context: Context, date: String, kg: Double) {
        load(context)
        _weights.value = _weights.value + (date to kg)
        persist(context)
        Outbox.add(context, "PUT", HubApi.WEIGHT_DAY, HubApi.weightBody(date, kg))
        AppScope.io.launch { Outbox.flush(context) }
    }

    fun latestWeight(): Double? = _weights.value.maxByOrNull { it.key }?.value

    fun monthKey(ms: Long = System.currentTimeMillis()): String {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        return "%04d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
    }

    fun markPhotosDone(context: Context, month: String = monthKey()) {
        load(context)
        _photoMonths.value = _photoMonths.value + month
        persist(context)
    }

    /**
     * The server's copy wins, so a weight logged or fixed elsewhere replaces the one held here.
     * The phone's copy stays for a day still owed to the server (`pending`) and for a day saved
     * while the fetch was in flight (`now` differs from `before`).
     */
    internal fun mergeWeights(
        before: Map<String, Double>,
        now: Map<String, Double>,
        remote: Map<String, Double>,
        pending: Set<String>,
    ): Map<String, Double> = now + remote + now.filter { (day, kg) -> day in pending || before[day] != kg }

    /** Pulls weights logged elsewhere and whether this month's photos exist. */
    suspend fun refresh(context: Context) {
        load(context)
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_MONTH, -60)
        val since = "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        val before = _weights.value
        // Read on both sides of the fetch: a queued write can be sent while it is in flight.
        val owed = Outbox.pendingWeightDates(context)
        runCatching { HubApi.fetchWeights(since) }.onSuccess { remote ->
            if (remote.isNotEmpty()) {
                val pending = owed + Outbox.pendingWeightDates(context)
                _weights.value = mergeWeights(before, _weights.value, remote, pending)
                persist(context)
            }
        }
        runCatching { HubApi.photosDoneThisMonth() }.onSuccess { done ->
            if (done) markPhotosDone(context)
        }
    }
}

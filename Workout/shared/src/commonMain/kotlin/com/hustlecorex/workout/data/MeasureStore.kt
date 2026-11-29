package com.hustlecorex.workout.data

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.domain.Site
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.concurrent.Volatile

/** One smart-scale reading: body fat % and muscle mass in kg, either may be blank. */
data class ScaleReading(val fatPct: Double?, val muscleKg: Double?)

/**
 * THE TAPE NUMBERS AND THE SMART SCALE, on the phone: date -> site -> cm, and
 * date -> scale reading. Preferences rather than Room for the same reason as
 * BodyStore and VenuePrefs: the database is version 1 with real history in it,
 * and this is a few dozen numbers a year. Every change goes to Personal OS
 * through BodySync, where the Body page draws it.
 */
object MeasureStore {
    private const val PREFS = "measurements"
    private const val KEY = "sets"
    private const val KEY_SCALE = "scale"

    private val _sets = MutableStateFlow<Map<String, Map<Site, Double>>>(emptyMap())
    val sets: StateFlow<Map<String, Map<Site, Double>>> = _sets

    private val _scale = MutableStateFlow<Map<String, ScaleReading>>(emptyMap())
    val scale: StateFlow<Map<String, ScaleReading>> = _scale

    @Volatile private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _sets.value = runCatching {
            Json.parseToJsonElement(p.getString(KEY, "{}") ?: "{}").jsonObject.mapValues { (_, v) ->
                v.jsonObject.mapNotNull { (k, n) ->
                    val site = Site.entries.firstOrNull { it.name == k }
                    val cm = n.jsonPrimitive.doubleOrNull
                    if (site != null && cm != null) site to cm else null
                }.toMap()
            }
        }.getOrDefault(emptyMap())
        _scale.value = runCatching {
            Json.parseToJsonElement(p.getString(KEY_SCALE, "{}") ?: "{}").jsonObject.mapValues { (_, v) ->
                val o = v.jsonObject
                ScaleReading(o["fat"]?.jsonPrimitive?.doubleOrNull, o["muscle"]?.jsonPrimitive?.doubleOrNull)
            }
        }.getOrDefault(emptyMap())
    }

    /** Saves the scale numbers for a date. A blank pair is not saved. */
    fun saveScale(context: Context, date: String, reading: ScaleReading) {
        load(context)
        if (reading.fatPct == null && reading.muscleKg == null) return
        _scale.value = _scale.value + (date to reading)
        val json = JsonObject(
            _scale.value.mapValues { (_, r) ->
                JsonObject(
                    buildMap {
                        r.fatPct?.let { put("fat", JsonPrimitive(it)) }
                        r.muscleKg?.let { put("muscle", JsonPrimitive(it)) }
                    },
                )
            },
        )
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_SCALE, json.toString()).apply()
        BodySync.push(context)
    }

    /** Saves the numbers for a date. A date saved again replaces that date's set. */
    fun save(context: Context, date: String, values: Map<Site, Double>) {
        load(context)
        val clean = values.filterValues { it > 0.0 }
        if (clean.isEmpty()) return
        _sets.value = _sets.value + (date to clean)
        val json = JsonObject(_sets.value.mapValues { (_, m) -> JsonObject(m.mapKeys { it.key.name }.mapValues { JsonPrimitive(it.value) }) })
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json.toString()).apply()
        BodySync.push(context)
    }

    fun delete(context: Context, date: String) {
        load(context)
        _sets.value = _sets.value - date
        val json = JsonObject(_sets.value.mapValues { (_, m) -> JsonObject(m.mapKeys { it.key.name }.mapValues { JsonPrimitive(it.value) }) })
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json.toString()).apply()
    }
}

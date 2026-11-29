package com.hustlecorex.workout.platform

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * STANDS IN FOR android.content.Context, and only for the part this app used.
 *
 * Every prefs object on Android (BandPrefs, VenuePrefs, GamePrefs, SyncConfig...) takes
 * a Context and calls getSharedPreferences(name, MODE_PRIVATE). Keeping that exact
 * shape here means those files are the Android files with one import line changed,
 * so a change on Android copies over instead of being re-translated.
 *
 * There is one instance, [Context.app]. iOS and the desktop have no Activity or
 * Application objects to tell apart, so applicationContext is the same object.
 */
open class Context internal constructor() {
    val applicationContext: Context get() = this

    fun getSharedPreferences(name: String, @Suppress("UNUSED_PARAMETER") mode: Int): SharedPreferences =
        PrefsFiles.open(name)

    companion object {
        const val MODE_PRIVATE = 0

        val app: Context = Context()
    }
}

/** The subset of android.content.SharedPreferences the app calls. */
interface SharedPreferences {
    fun getString(key: String, defValue: String?): String?
    fun getStringSet(key: String, defValues: Set<String>?): Set<String>?
    fun getInt(key: String, defValue: Int): Int
    fun getLong(key: String, defValue: Long): Long
    fun getFloat(key: String, defValue: Float): Float
    fun getBoolean(key: String, defValue: Boolean): Boolean
    fun contains(key: String): Boolean
    val all: Map<String, Any?>
    fun edit(): Editor

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putStringSet(key: String, values: Set<String>?): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        fun apply()
        fun commit(): Boolean
    }
}

/**
 * Where a prefs file is kept, per platform: NSUserDefaults on iOS (one key per file),
 * a small JSON file per name on the desktop. The whole file is one JSON object.
 */
internal expect fun readPrefsFile(name: String): String?
internal expect fun writePrefsFile(name: String, json: String)

internal object PrefsFiles {
    private val lock = SynchronizedObject()
    private val open = HashMap<String, JsonPrefs>()

    fun open(name: String): SharedPreferences = synchronized(lock) {
        open.getOrPut(name) { JsonPrefs({ readPrefsFile(name) }, { writePrefsFile(name, it) }) }
    }
}

/**
 * A SharedPreferences over one JSON object, read once, then served from memory.
 * apply() and commit() both write through before they return: the files are a few
 * hundred bytes, and a write that is still queued when iOS suspends the app is lost.
 */
internal class JsonPrefs(
    private val load: () -> String?,
    private val store: (String) -> Unit,
) : SharedPreferences {
    private val lock = SynchronizedObject()
    private var cache: MutableMap<String, JsonElement>? = null

    private fun map(): MutableMap<String, JsonElement> {
        cache?.let { return it }
        val parsed = runCatching {
            (Json.parseToJsonElement(load() ?: "{}") as? JsonObject)?.toMutableMap()
        }.getOrNull() ?: HashMap()
        cache = parsed
        return parsed
    }

    private fun prim(key: String): JsonPrimitive? = synchronized(lock) { map()[key] as? JsonPrimitive }

    override fun getString(key: String, defValue: String?): String? {
        val p = prim(key) ?: return defValue
        return if (p.isString) p.content else defValue
    }

    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? {
        val a = synchronized(lock) { map()[key] as? JsonArray } ?: return defValues
        return a.mapNotNull { (it as? JsonPrimitive)?.content }.toSet()
    }

    override fun getInt(key: String, defValue: Int): Int = prim(key)?.longOrNull?.toInt() ?: defValue
    override fun getLong(key: String, defValue: Long): Long = prim(key)?.longOrNull ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = prim(key)?.doubleOrNull?.toFloat() ?: defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = prim(key)?.booleanOrNull ?: defValue
    override fun contains(key: String): Boolean = synchronized(lock) { map().containsKey(key) }

    override val all: Map<String, Any?>
        get() = synchronized(lock) {
            map().mapValues { (_, v) ->
                when (v) {
                    is JsonArray -> v.mapNotNull { (it as? JsonPrimitive)?.content }.toSet()
                    is JsonPrimitive -> if (v.isString) v.content else v.booleanOrNull ?: v.longOrNull ?: v.doubleOrNull
                    else -> null
                }
            }
        }

    override fun edit(): SharedPreferences.Editor = Edit()

    private inner class Edit : SharedPreferences.Editor {
        private val puts = LinkedHashMap<String, JsonElement?>()
        private var clearFirst = false

        override fun putString(key: String, value: String?) = also { puts[key] = value?.let { JsonPrimitive(it) } }
        override fun putStringSet(key: String, values: Set<String>?) =
            also { puts[key] = values?.let { JsonArray(it.map { s -> JsonPrimitive(s) }) } }
        override fun putInt(key: String, value: Int) = also { puts[key] = JsonPrimitive(value) }
        override fun putLong(key: String, value: Long) = also { puts[key] = JsonPrimitive(value) }
        override fun putFloat(key: String, value: Float) = also { puts[key] = JsonPrimitive(value.toDouble()) }
        override fun putBoolean(key: String, value: Boolean) = also { puts[key] = JsonPrimitive(value) }
        override fun remove(key: String) = also { puts[key] = null }
        override fun clear() = also { clearFirst = true }

        override fun apply() {
            commit()
        }

        override fun commit(): Boolean = synchronized(lock) {
            val m = map()
            if (clearFirst) m.clear()
            puts.forEach { (k, v) -> if (v == null) m.remove(k) else m[k] = v }
            runCatching { store(JsonObject(m).toString()) }.isSuccess
        }
    }
}

/**
 * A prefs file kept as ONE secret item (the iOS Keychain), for SyncConfig's
 * credentials. Throws when the store refuses a write, so the caller can fall back
 * to plain preferences and say so, as the Android code did when the keystore failed.
 */
fun secureSharedPreferences(name: String): SharedPreferences {
    val key = "prefs.$name"
    if (secureRead(key) == null && !secureWrite(key, "{}")) {
        throw IllegalStateException("Secure storage refused a write")
    }
    return JsonPrefs({ secureRead(key) }, { json ->
        if (!secureWrite(key, json)) throw IllegalStateException("Secure storage refused a write")
    })
}

package com.hustlecorex.workout.notify

import com.hustlecorex.workout.platform.Context

/**
 * The reminder's own settings, kept in SharedPreferences rather than DataStore.
 *
 * WHY NOT DATASTORE, which the rest of the app uses
 * BootReceiver and ReminderReceiver both need these values on a plain thread
 * with no coroutine scope and no guarantee the process survives past
 * onReceive. DataStore is suspend-only, so reading it there means runBlocking
 * inside a receiver - which is exactly the pattern that turns a permissions
 * dialog or a slow first read into an ANR at boot. SharedPreferences is
 * synchronous, backed by an already-loaded in-memory map after first access,
 * and is the correct tool for three scalars read from a receiver.
 */
object ReminderPrefs {
    private const val FILE = "reminder_prefs"
    private const val KEY_HOUR = "hour"
    private const val KEY_MINUTE = "minute"
    private const val KEY_ENABLED = "enabled"

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Returns (hour, minute). Defaults to 07:00. */
    fun read(context: Context): Pair<Int, Int> {
        val p = prefs(context)
        return p.getInt(KEY_HOUR, DailyReminder.DEFAULT_HOUR) to
            p.getInt(KEY_MINUTE, DailyReminder.DEFAULT_MINUTE)
    }

    /** On by default. A workout app whose reminder ships off is a to-do list. */
    fun enabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun write(context: Context, hour: Int, minute: Int, enabled: Boolean) {
        prefs(context).edit()
            .putInt(KEY_HOUR, hour)
            .putInt(KEY_MINUTE, minute)
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
        if (enabled) DailyReminder.schedule(context, hour, minute)
        else DailyReminder.cancel(context)
    }
}

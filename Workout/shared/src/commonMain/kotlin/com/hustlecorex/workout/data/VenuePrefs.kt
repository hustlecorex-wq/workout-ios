package com.hustlecorex.workout.data

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.domain.Venue
import com.hustlecorex.workout.domain.addDaysIso
import com.hustlecorex.workout.domain.todayISO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.concurrent.Volatile

/**
 * GYM OR HOME, PER DATE (v21).
 *
 * The gym is the default for every day, so only the dates he switched to home
 * are stored. One tap on Home's day card flips a date. Per date rather than one
 * global switch because he asked for exactly that ("with one click, switch
 * today"): a home day is the exception, and tomorrow should be the gym again
 * without a second tap.
 *
 * Preferences, not Room, for the same reason as BodyStore: the database is
 * version 1 with real history in it. Dates older than 60 days are dropped on
 * every write, so the set stays a handful of strings.
 */
object VenuePrefs {
    private const val PREFS = "venue"
    private const val K_HOME = "home_dates"
    private const val KEEP_DAYS = 60

    private val _homeDates = MutableStateFlow<Set<String>>(emptySet())
    val homeDates: StateFlow<Set<String>> = _homeDates

    @Volatile private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _homeDates.value = p.getStringSet(K_HOME, emptySet())?.toSet() ?: emptySet()
    }

    /** Where the session for this ISO date is trained. */
    fun venueOn(iso: String): Venue = if (iso in _homeDates.value) Venue.HOME else Venue.GYM

    fun set(context: Context, iso: String, venue: Venue) {
        load(context)
        val cutoff = addDaysIso(todayISO(), -KEEP_DAYS)
        val kept = _homeDates.value.filter { it >= cutoff }.toMutableSet()
        if (venue == Venue.HOME) kept.add(iso) else kept.remove(iso)
        _homeDates.value = kept
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(K_HOME, HashSet(kept))
            .apply()
    }
}

package com.hustlecorex.workout.data

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.domain.norm

/**
 * WHICH BAND HE USES ON WHICH LIFT (v25).
 *
 * One entry per lift, keyed by norm(name): the band's wire value ("thick:red"),
 * or an empty string when he deliberately chose no band. No entry at all means
 * he has never picked, and the session then falls back to the band of his last
 * logged session.
 *
 * SharedPreferences, not Room, for the same reason as VenuePrefs and MeasureStore:
 * the database is version 1 with real history in it. What is LOGGED is the band
 * on each set (LoggedSet.band); this is only the starting choice for the next
 * session, so a wiped preference loses nothing.
 */
object BandPrefs {
    private const val PREFS = "bands"

    /** null = never chosen, "" = chose no band, else the wire value. */
    fun choice(context: Context, name: String): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(norm(name), null)

    /** Pass null for no band. */
    fun set(context: Context, name: String, wire: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(norm(name), wire ?: "")
            .apply()
    }
}

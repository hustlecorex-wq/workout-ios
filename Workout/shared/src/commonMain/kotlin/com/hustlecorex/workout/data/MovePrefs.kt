package com.hustlecorex.workout.data

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.domain.addDaysIso
import com.hustlecorex.workout.domain.moveKey
import com.hustlecorex.workout.domain.todayISO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.concurrent.Volatile

/**
 * EXTRAS MOVED TO ANOTHER DAY (v33), see domain/Moves.kt.
 *
 * moveKey(template id, planned date) -> the date it goes to. Only moved
 * occurrences are stored, so the map stays a handful of entries. Preferences,
 * not Room, for the same reason as VenuePrefs: the database is version 1 with
 * real history in it. Moves older than 60 days are dropped on every write.
 */
object MovePrefs {
    private const val PREFS = "moves"
    private const val K_MOVES = "moves"
    private const val KEEP_DAYS = 60

    private val _moves = MutableStateFlow<Map<String, String>>(emptyMap())
    val moves: StateFlow<Map<String, String>> = _moves

    @Volatile private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _moves.value = (p.getStringSet(K_MOVES, emptySet()) ?: emptySet()).mapNotNull { e ->
            val cut = e.lastIndexOf('=')
            if (cut <= 0) null else e.substring(0, cut) to e.substring(cut + 1)
        }.toMap()
    }

    /** Puts the extra planned for [plannedOn] on [to]. Moving it back to its own date clears the move. */
    fun move(context: Context, refId: String, plannedOn: String, to: String) {
        load(context)
        val cutoff = addDaysIso(todayISO(), -KEEP_DAYS)
        val kept = _moves.value
            .filter { (k, v) -> v >= cutoff || k.substringAfterLast('|') >= cutoff }
            .toMutableMap()
        val key = moveKey(refId, plannedOn)
        if (to == plannedOn) kept.remove(key) else kept[key] = to
        _moves.value = kept
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(K_MOVES, HashSet(kept.map { (k, v) -> "$k=$v" }))
            .apply()
    }
}

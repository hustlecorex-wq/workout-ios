package com.hustlecorex.workout.domain

/**
 * MOVING AN EXTRA TO ANOTHER DAY (v33, 2026-11-20).
 *
 * His ask: when it is really needed, the extras around the lifting (neck,
 * sauna, mobility, rope, boxing, Muay Thai, the runs) can go to another day.
 * The lifting day itself never moves: the week is built around it (supersets,
 * the elbows' light day, the max test on Wednesday), so it has no move button.
 *
 * A move is ONE occurrence, never the plan. "Thursday's neck goes to Saturday
 * this week" is stored as (template id, the date it was planned for) -> the
 * date it goes to. Next Thursday the neck is back on Thursday. The weekly plan
 * itself stays in Seeds.kt.
 *
 * The tick keeps the template's id and is dated to the day it was really done,
 * so the dashboard keeps receiving the refId it always has. The game reads the
 * same moves, so the planned day does not count it as missed and the new day
 * does.
 */

/** The key of one planned occurrence: the template id and the date it was planned for. */
fun moveKey(refId: String, plannedOn: String): String = "$refId|$plannedOn"

/** One extra as it falls on a date once moves are applied. */
data class PlacedExtra<T>(val item: T, val plannedOn: String, val on: String) {
    val moved: Boolean get() = plannedOn != on
}

/**
 * The extras that fall on [date]: the weekday's own minus the ones moved away,
 * then the ones moved in from other dates. One template shows at most once a
 * day, because one tick (doneOn, refId) would clear both copies.
 */
fun <T> extrasOn(
    date: String,
    all: List<T>,
    moves: Map<String, String>,
    idOf: (T) -> String,
    weekdayOf: (T) -> Int,
): List<PlacedExtra<T>> {
    val sundayFirst = dayKeyOfIso(date).sundayFirstIndex
    val own = all
        .filter { weekdayOf(it) == sundayFirst && moveKey(idOf(it), date) !in moves }
        .map { PlacedExtra(it, date, date) }
    if (moves.isEmpty()) return own
    val byId = all.associateBy(idOf)
    val incoming = moves.entries
        .filter { it.value == date }
        .mapNotNull { (key, _) ->
            val cut = key.lastIndexOf('|')
            if (cut <= 0) return@mapNotNull null
            byId[key.substring(0, cut)]?.let { PlacedExtra<T>(it, key.substring(cut + 1), date) }
        }
        .sortedBy { it.plannedOn }
    return (own + incoming).distinctBy { idOf(it.item) }
}

/**
 * Where an extra may go: today and the six days after it. Never a day of its
 * own weekday (that date already has the same item, and one tick would clear
 * both) and never the date it sits on now. Once it has moved, its planned date
 * comes first, as the way back.
 */
fun moveTargets(weekday: Int, plannedOn: String, on: String, today: String): List<String> {
    val ahead = (0..6).map { addDaysIso(today, it) }
        .filter { it != on && dayKeyOfIso(it).sundayFirstIndex != weekday }
    return if (on != plannedOn) listOf(plannedOn) + ahead.filter { it != plannedOn } else ahead
}

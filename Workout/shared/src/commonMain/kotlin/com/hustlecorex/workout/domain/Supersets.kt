package com.hustlecorex.workout.domain

/**
 * HOW A SUPERSET RUNS IN THE SHEET (v26).
 *
 * The lifts of one superset share an `ssGroup` letter ("A", "B", "C") and are
 * labelled A1, A2 in sheet order. Logging a set goes ROUND BY ROUND: A1 set 1,
 * A2 set 1, A1 set 2, A2 set 2. The rest between them is the short superset
 * rest (`ssRest`). When one lift has an extra set, it is done alone at the end
 * with its own rest, and once the whole superset is logged the sheet moves on
 * to the next exercise like any straight lift.
 *
 * A pair is matched by its letter, not by sitting next to each other, so a
 * drag that splits A1 from A2 still runs them as a pair. A superset with one
 * lift left in the session (the max test week takes Wednesday's pull-up and
 * dip out) is a straight lift.
 *
 * No Android in here, so a JVM test pins it down. ui/session/SessionScreen.kt
 * calls it.
 */

/** One cell of the live sheet: exercise row, set column. */
data class SetRef(val ex: Int, val set: Int)

/** The rows of `ex`'s superset, in sheet order. Just `ex` for a straight lift. */
fun supersetRows(exs: List<SessionExercise>, ex: Int): List<Int> {
    val group = exs.getOrNull(ex)?.ssGroup ?: return listOf(ex)
    return exs.indices.filter { exs[it].ssGroup == group }
}

/** True when `ex` runs as part of a superset in this session. */
fun inSuperset(exs: List<SessionExercise>, ex: Int): Boolean = supersetRows(exs, ex).size > 1

/** "A1", "A2" for a superset lift, null for a straight one. */
fun supersetLabel(exs: List<SessionExercise>, ex: Int): String? {
    val rows = supersetRows(exs, ex)
    if (rows.size < 2) return null
    return exs[ex].ssGroup + (rows.indexOf(ex) + 1)
}

/**
 * The next set to do after `from` was logged, inside its superset: the
 * partner's set of the same round, then the next round. Wraps to a set
 * skipped earlier. Null when nothing in the superset is open, or `from` is a
 * straight lift; the caller then moves on as for any lift.
 */
fun nextInSuperset(exs: List<SessionExercise>, from: SetRef): SetRef? {
    val rows = supersetRows(exs, from.ex)
    if (rows.size < 2) return null
    val rounds = rows.maxOf { exs[it].sets.size }
    val order = (0 until rounds).flatMap { r -> rows.map { SetRef(it, r) } }
    val open = order.filter { exs[it.ex].sets.getOrNull(it.set)?.done == false }
    val here = order.indexOf(from)
    return open.firstOrNull { order.indexOf(it) > here } ?: open.firstOrNull()
}

/**
 * The rest after a set of `from` when `to` is next: the short superset rest
 * when the partner's set is next, the lift's own rest otherwise (an extra set
 * alone, or the next exercise). Null = the caller's default.
 */
fun restBefore(exs: List<SessionExercise>, from: SetRef, to: SetRef?): Int? {
    val ex = exs.getOrNull(from.ex) ?: return null
    val partnerNext = to != null && to.ex != from.ex && ex.ssGroup != null && exs.getOrNull(to.ex)?.ssGroup == ex.ssGroup
    return if (partnerNext) ex.ssRest ?: ex.rest else ex.rest
}

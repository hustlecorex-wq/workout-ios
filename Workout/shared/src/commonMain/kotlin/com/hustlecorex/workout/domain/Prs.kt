package com.hustlecorex.workout.domain

import kotlin.math.abs
import kotlin.math.max
import com.hustlecorex.workout.platform.Math
import com.hustlecorex.workout.platform.format

/**
 * PERSONAL-RECORD DETECTION.
 *
 * A straight transcription of client/src/pages/admin/workout/prs.ts. Pure
 * functions over session history that is already in memory - no network, no
 * storage. The server table is only the record of what has already been
 * CELEBRATED, which is what makes "you hit a PR" fire once after a session
 * instead of on every render of the board.
 *
 * A record belongs to an exercise AND a load mode, keyed `${norm(name)}|${mode}`.
 * Mode comes from loggedMode() - whether the sets actually carried weight -
 * never from the plan's `weighted` flag, which lies on any day a "weighted"
 * move was run on bodyweight alone.
 */

/**
 * Placeholders, not lifts. The warm-up is a 5-minute block logged as one set,
 * and Rings EVO / Flexibility are whole routines tracked as a single tick, so
 * every one of them would otherwise mint a "record" the first time it is done.
 */
private val NOT_A_LIFT = setOf("quickwarmup", "warmup", "ringsevo", "flexibility")

/** One completed set reduced to the two numbers a record is judged on. */
private data class RealSet(val reps: Int, val weight: Double)

/**
 * Completed sets with a usable number in them.
 *
 * The TS filters `completed !== false` to keep sets whose flag was never
 * written. LoggedSet.completed here is a non-null Boolean defaulting to true,
 * so a plain read is equivalent.
 */
private fun realSets(ex: LoggedExercise): List<RealSet> =
    ex.sets
        .filter { it.completed }
        .map { RealSet(reps = it.reps, weight = it.weight) }
        .filter { it.reps > 0 || it.weight > 0 }

/** The running best per exercise/mode, as at the START of the session being walked. */
private data class Track(
    val displayName: String,
    val timed: Boolean,
    /** Heaviest single set ever. Doubles as the load the reps record is held at. */
    val topLoad: Double = 0.0,
    val repsAtTopLoad: Int = 0,
    /** Bodyweight and timed work is chased on reps (or seconds) alone. */
    val maxReps: Int = 0,
    val best1rm: Double = 0.0,
    val bestVolume: Double = 0.0,
)

/**
 * Every record break in the history, NEWEST FIRST.
 *
 * Sessions are walked OLDEST TO NEWEST so each break knows what it beat, then
 * the list is reversed on the way out. Both halves of that are load-bearing:
 * currentBests() takes the first sighting of a key as the standing record, so
 * it is only correct on a newest-first list.
 *
 * The order the rows arrived in is not trusted: the server sorts on a
 * stringified epoch held in JSONB, and rows written before createdAt existed
 * have none at all, so `date` leads and createdAt only breaks ties inside a
 * day. (buildLastUsedMap sorts by createdAt alone. That asymmetry is
 * deliberate - see the comment there.)
 */
fun detectPRs(logs: List<ActivityLog>): List<PRRecord> {
    // String compare on YYYY-MM-DD, then createdAt. Kotlin's sortedWith is
    // stable, as Array.prototype.sort is, so equal rows keep their input order.
    val sessions = logs
        .filter { it.activityType == "Workout" }
        .sortedWith(compareBy<ActivityLog> { it.date }.thenBy { it.createdAt })

    val tracks = HashMap<String, Track>()
    val out = ArrayList<PRRecord>()

    sessions.forEach { log ->
        val date = log.date
        if (date.isEmpty()) return@forEach

        logExercises(log).forEach inner@{ ex ->
            val exercise = norm(ex.name)
            if (exercise.isEmpty() || exercise in NOT_A_LIFT) return@inner
            val sets = realSets(ex)
            if (sets.isEmpty()) return@inner

            val mode = loggedMode(ex)
            val timed = ex.timed
            val key = "$exercise|${mode.wire}"
            // SNAPSHOT BEFORE THE SESSION. Every comparison below is against
            // `before`, never against `after`, so several sets breaking the
            // same record produce ONE entry for the day rather than one per set.
            val before = tracks[key] ?: Track(displayName = ex.name, timed = timed)
            var after = before.copy(displayName = ex.name, timed = before.timed || timed)

            fun push(
                kind: PRKind,
                value: Double,
                previous: Double,
                reps: Int? = null,
                weight: Double? = null,
            ) {
                out.add(
                    PRRecord(
                        key = "$key|${kind.wire}",
                        id = "$key|${kind.wire}|$date",
                        exercise = exercise,
                        displayName = ex.name,
                        mode = mode,
                        kind = kind,
                        value = round2(value),
                        unit = when {
                            // A machine's top set is a stack number, not kilos.
                            kind == PRKind.MAX_WEIGHT && mode == LoadMode.MACHINE -> "#"
                            kind == PRKind.MAX_WEIGHT || kind == PRKind.EST_1RM -> "kg"
                            timed -> "s"
                            else -> "reps"
                        },
                        reps = reps,
                        weight = weight,
                        // Zero means "nothing to beat", which is a debut, not a
                        // previous value of 0. prsForSession leans on the null.
                        previousValue = if (previous > 0) round2(previous) else null,
                        date = date,
                        sessionId = log.id,
                        timed = timed,
                    )
                )
            }

            // A machine is chased like a load: the highest number, then the
            // most reps on it. It gets no 1RM, there are no kilos behind it.
            if (mode == LoadMode.WEIGHTED || mode == LoadMode.MACHINE) {
                val sessionTop = sets.maxOf { it.weight }
                // Most reps at the heaviest load, which is the only reading of
                // "most reps" that means anything once the bar keeps moving up.
                val newTop = max(before.topLoad, sessionTop)
                // EXACT float equality on purpose. An epsilon here would fold
                // 24.99 into 25 and change which sets count, so leave it alone.
                // The `.coerceAtLeast(0)` is the JS Math.max(0, ...spread) seed.
                val repsAtNewTop =
                    (sets.filter { it.weight == newTop }.maxOfOrNull { it.reps } ?: 0).coerceAtLeast(0)

                if (sessionTop > before.topLoad) {
                    push(
                        PRKind.MAX_WEIGHT,
                        sessionTop,
                        before.topLoad,
                        reps = if (repsAtNewTop != 0) repsAtNewTop else null,
                        weight = sessionTop,
                    )
                    // The reps baseline RESTARTS on a heavier bar: 3 reps at
                    // 25kg does not "beat" 8 reps at 20kg, it is a different
                    // lift. This is an assignment, not a running max.
                    after = after.copy(topLoad = sessionTop, repsAtTopLoad = repsAtNewTop)
                } else if (repsAtNewTop > before.repsAtTopLoad) {
                    // else-if, not a second if: max_weight and max_reps are
                    // mutually exclusive for one exercise in one session. A day
                    // that puts a heavier bar up is a weight PR and nothing else.
                    push(
                        PRKind.MAX_REPS,
                        repsAtNewTop.toDouble(),
                        before.repsAtTopLoad.toDouble(),
                        reps = repsAtNewTop,
                        weight = newTop,
                    )
                    after = after.copy(repsAtTopLoad = repsAtNewTop)
                }

                // STRICT > against a 0.0 seed, so the first set only wins when
                // its estimate is genuinely positive, and ties keep the earlier
                // set - which is the one that did it with less fatigue.
                var best1rm = 0.0
                var best1rmSet = sets[0]
                if (mode == LoadMode.WEIGHTED) sets.forEach { s ->
                    val e = epley(s.weight, s.reps)
                    if (e > best1rm) {
                        best1rm = e
                        best1rmSet = s
                    }
                }
                if (best1rm > before.best1rm) {
                    push(
                        PRKind.EST_1RM,
                        best1rm,
                        before.best1rm,
                        reps = best1rmSet.reps,
                        weight = best1rmSet.weight,
                    )
                    after = after.copy(best1rm = best1rm)
                }
            } else {
                val sessionReps = sets.maxOf { it.reps }
                if (sessionReps > before.maxReps) {
                    push(PRKind.MAX_REPS, sessionReps.toDouble(), before.maxReps.toDouble(), reps = sessionReps)
                    after = after.copy(maxReps = sessionReps)
                }
            }

            // Volume is kg moved when there is load on the bar, and total reps
            // (or seconds held) when there is not - the same unit the lift is
            // chased in.
            val volume =
                if (mode == LoadMode.WEIGHTED) sets.sumOf { it.weight * it.reps }
                else sets.sumOf { it.reps }.toDouble()
            if (volume > before.bestVolume) {
                push(PRKind.SESSION_VOLUME, volume, before.bestVolume)
                after = after.copy(bestVolume = volume)
            }

            tracks[key] = after
        }
    }

    return out.reversed()
}

/**
 * The records set in one session, trimmed for a celebration.
 *
 * The first time a lift is ever logged it breaks every record it has at once,
 * which is true but reads as spam, so a debut collapses to its single headline
 * number and everything else that day is a genuine beat.
 */
fun prsForSession(records: List<PRRecord>, sessionId: String): List<PRRecord> {
    val mine = records.filter { it.sessionId == sessionId }
    val debutSeen = HashSet<String>()
    val kept = ArrayList<PRRecord>()
    mine.forEach inner@{ r ->
        if (r.previousValue != null) {
            kept.add(r)
            return@inner
        }
        val ex = "${r.exercise}|${r.mode.wire}"
        val headline = if (r.mode == LoadMode.BODYWEIGHT) PRKind.MAX_REPS else PRKind.MAX_WEIGHT
        if (r.kind != headline || debutSeen.contains(ex)) return@inner
        debutSeen.add(ex)
        kept.add(r)
    }
    // PRKind.ORDER is the sort order. sortedBy is stable, matching JS.
    return kept.sortedBy { PRKind.ORDER.indexOf(it.kind) }
}

/**
 * The standing best per exercise/mode/kind - one row per record type.
 *
 * ONLY CORRECT ON A NEWEST-FIRST LIST, which is what detectPRs returns: the
 * first sighting of a key is the standing one. LinkedHashMap preserves that
 * order on the way out, the way JS Object.values does for string keys.
 */
fun currentBests(records: List<PRRecord>): List<PRRecord> {
    val best = LinkedHashMap<String, PRRecord>()
    records.forEach { r -> if (!best.containsKey(r.key)) best[r.key] = r }
    return best.values.toList()
}

/**
 * JS `String(n)` for the values this module produces: 20.0 prints "20", 22.5
 * prints "22.5". Kotlin's Double.toString would say "20.0", which reads as a
 * precision the number does not have.
 */
private fun jsNum(n: Double): String =
    if (n % 1.0 == 0.0 && abs(n) < 1e15) n.toLong().toString() else n.toString()

/** One decimal, forced US so no locale swaps the separator or the digits. */
private fun oneDp(n: Double): String = "%.1f".format(n)

fun fmtPRValue(r: PRRecord): String {
    val n = if (r.value % 1.0 == 0.0) jsNum(r.value) else oneDp(r.value)
    if (r.unit == "#") return "#$n"
    val suffix = when (r.unit) {
        "kg" -> "kg"
        "s" -> "s"
        else -> ""
    }
    return n + suffix
}

/** What prDelta returns. Null from prDelta means there was nothing to beat. */
data class PRDelta(val delta: Double, val pct: Double, val text: String)

/** "beat your last by X" - null when there was nothing to beat. */
fun prDelta(r: PRRecord): PRDelta? {
    val previous = r.previousValue ?: return null
    if (previous <= 0) return null
    val delta = round2(r.value - previous)
    if (delta <= 0) return null
    // Math.round to one decimal of a percent: jsRound is the half-up-toward-
    // positive-infinity rounding JS does, which kotlin.math.round is not.
    val pct = jsRound(delta / previous * 1000.0) / 10.0
    val n = if (delta % 1.0 == 0.0) jsNum(delta) else oneDp(delta)
    val unit = when {
        r.unit == "kg" -> "kg"
        r.unit == "s" -> "s"
        r.unit == "#" -> if (delta == 1.0) " number" else " numbers"
        delta == 1.0 -> " rep"
        else -> " reps"
    }
    return PRDelta(delta = delta, pct = pct, text = "beat your last by $n$unit")
}

fun describePR(r: PRRecord): String {
    val d = prDelta(r)
    if (d != null) return d.text
    return "first one on the board"
}

/** What the record was set with, e.g. "6 reps at 20kg". */
fun prContext(r: PRRecord): String {
    // The `!= 0` guards mirror JS truthiness: an absent number and a zero both
    // mean "no context worth printing", never "at 0kg".
    if (r.kind == PRKind.SESSION_VOLUME) {
        return if (r.mode == LoadMode.WEIGHTED) "total kg moved" else "total reps"
    }
    val reps = r.reps
    val weight = r.weight
    if (r.kind == PRKind.EST_1RM && reps != null && reps != 0) {
        // The guard is on reps alone, exactly as the TS has it. An est_1rm push
        // always carries a weight, so the elvis below is unreachable and only
        // exists because the field is nullable on the type.
        return "from $reps at ${jsNum(weight ?: 0.0)}kg"
    }
    if (r.kind == PRKind.MAX_WEIGHT && reps != null && reps != 0) {
        return "for $reps rep${if (reps == 1) "" else "s"}"
    }
    if (r.kind == PRKind.MAX_REPS && r.mode == LoadMode.WEIGHTED && weight != null && weight != 0.0) {
        return "at ${jsNum(weight)}kg"
    }
    if (r.kind == PRKind.MAX_REPS && r.mode == LoadMode.MACHINE && weight != null && weight != 0.0) {
        return "at #${jsNum(weight)}"
    }
    return ""
}

/**
 * The payload POST /api/training/prs expects. Kept here so the session runner
 * and the records board send the identical shape. LinkedHashMap so the key
 * order matches the TS object literal exactly.
 */
fun toPRPayload(records: List<PRRecord>): List<Map<String, Any?>> =
    records.map { r ->
        linkedMapOf(
            "exercise" to r.exercise,
            "displayName" to r.displayName,
            "mode" to r.mode.wire,
            "kind" to r.kind.wire,
            "value" to r.value,
            "unit" to r.unit,
            "reps" to r.reps,
            "weight" to r.weight,
            "previousValue" to r.previousValue,
            "achievedOn" to r.date,
            "sessionId" to r.sessionId,
        )
    }

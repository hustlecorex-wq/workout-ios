package com.hustlecorex.workout.domain

import kotlin.math.max
import kotlin.math.min
import com.hustlecorex.workout.platform.Math

/**
 * v32 THE REP-OUT ENGINE (2026-11-14).
 *
 * His log showed the old rule's ceiling: every set of every lift was the
 * prefilled number, RPE almost never logged, so the app could only ever ask
 * for one more rep a week and never learned what he could really do. The
 * research behind the rebuild (sources in docs/v32-progression.md):
 *
 *   - Growth rises the closer a set is taken to failure (Robinson 2024,
 *     meta-regression), and 0 vs 1-2 reps in reserve grew the same in trained
 *     people (Refalo 2024), with more fatigue at failure.
 *   - Adding reps grows muscle as well as adding load (Plotkin 2022), and
 *     5-30 reps all grow muscle when the set ends near failure (Schoenfeld
 *     2017). So the lever that fits the kit is the right one: reps when the
 *     next dumbbell or plate is a big jump, load when it fits.
 *   - Adjusting the load off a set taken to the limit (APRE, autoregulation)
 *     beat fixed loading in a meta-analysis (Zhang 2021).
 *   - People guess reps in reserve about one rep short (Halperin 2022), and
 *     the reps a lifter gets at a given share of his max vary by person and
 *     lift (Nuzzo 2024), so a fixed formula is only a starting point.
 *
 * The rule:
 *
 *   1. THE LAST SET IS A REP-OUT. Every set before it stops at the plan's
 *      reps in reserve. The last set goes as far as it can: to failure on an
 *      isolation or machine lift ("0-1" in the plan), one short on a compound
 *      ("1" or "1-2"). Its reps are the measurement, so progress follows what
 *      he can really do instead of +1 a week.
 *   2. NEXT TIME: the early sets match what that measurement says he can do
 *      at the planned effort (never more than +3 on last time's early sets,
 *      so a big rep-out is not overshot), and the last set has to beat it.
 *   3. LOAD ONLY ON LOADS THAT EXIST. Each lift has a load ladder: the gym's
 *      dumbbell rack, one plate on the belt, a plate a side on a sled, the
 *      jump between two numbers on a stack (learned from his own log). Past
 *      the top of the range the rule moves to the heaviest load where the
 *      early sets still land in the range, within one step or 10% of what the
 *      muscles move. When the next load is too big a jump the reps keep going
 *      past the top until it fits, up to 20 (compounds) or 30 (isolation).
 *   4. HIS OWN REP CURVE. Every pair of rep-out sets at two loads says how
 *      fast his reps fall when the load goes up on that lift. Epley's 30 is
 *      the prior, his pairs pull it toward his real number.
 *   5. MISSES: early sets two under the range bottom is a wrong load and comes
 *      down now. One short session repeats. Two in a row, or three with no
 *      gain on the rep-out, come down to a load picked for the reps, so the
 *      sets stay hard.
 *   6. LIVE: after each logged set the rest of that lift's untouched sets
 *      follow it (adjustAfterSet). Three short on set 1 takes a step off,
 *      three over past the top adds one.
 */

/** Epley's constant: reps to failure = C x (1RM / load - 1). */
const val EPLEY_C: Double = 30.0

/** His own curve is kept inside this, whatever one odd pair of sessions says. */
private const val CURVE_MIN = 15.0
private const val CURVE_MAX = 60.0

/** The sets before the last one come first, fresher: about one rep more in them. */
const val LAST_SET_FATIGUE: Int = 1

/** One session never adds more than one step or this share of the moved load. */
private const val MAX_UP_SHARE = 0.10

/** Or takes off more than this share. */
private const val MAX_DOWN_SHARE = 0.25

/** Never jump onto a load that leaves fewer reps than this in the early sets. */
const val MIN_JUMP_REPS: Int = 6

/** Early sets never jump more than this on last time's early sets at the same load. */
private const val MAX_EARLY_GAIN = 3

// ─── Effort ───────────────────────────────────────────────────────────────

/** Reps in reserve the plan asks for: on the sets before the last, and on the rep-out. */
data class Effort(val early: Int, val last: Int)

/** "0-1" -> early 1, last 0. "1-2" -> early 2, last 1. "1" -> 1 and 1. */
fun effortFor(kind: ExerciseKind, rir: String?): Effort {
    val nums = Regex("\\d+").findAll(rir ?: "").mapNotNull { it.value.toIntOrNull() }.toList()
    if (nums.isNotEmpty()) {
        return Effort(early = nums.max().coerceIn(0, 4), last = nums.min().coerceIn(0, 3))
    }
    return when (kind) {
        ExerciseKind.MAIN -> Effort(2, 1)
        ExerciseKind.CORE -> Effort(1, 1)
        else -> Effort(1, 0)
    }
}

/** The words for the rep-out set's effort. */
fun repOutCue(last: Int): String = when (last) {
    0 -> "to failure"
    1 -> "stop 1 short"
    else -> "stop $last short"
}

/**
 * Whether a lift's last set is a rep-out. Not warm-ups, holds, open targets or
 * the neck: a neck set is never taken to the limit.
 */
fun usesRepOut(name: String, kind: ExerciseKind, range: RepRange?, timed: Boolean): Boolean =
    kind != ExerciseKind.WARMUP && !timed && range != null && !range.open &&
        implementOf(name) != Implement.PLATE && !isMaxTest(name)

// ─── The loads that exist ─────────────────────────────────────────────────

/**
 * The loads one lift can move between. `grid` = the loads are multiples of the
 * step (a dumbbell rack, a machine's numbers); otherwise the step is added to
 * whatever was last used (a belt, a sled, a cable stack whose first plate is
 * not a round number).
 */
data class LoadLadder(
    val step: Double,
    val grid: Boolean = false,
    val max: Double? = null,
    val floor: Double = 0.0,
) {
    /** On the rack's grid. A load off it (a 22.5 he really used) steps from where it is. */
    private fun onGrid(x: Double): Boolean = grid && kotlin.math.abs(x / step - Math.round(x / step)) < 1e-6

    fun up(from: Double): Double? {
        if (step <= 0.0) return null
        val raw = if (onGrid(from)) (Math.round(from / step) + 1) * step else from + step
        val x = roundToPlate(raw)
        return if (max != null && x > max + 1e-6) null else x
    }

    fun down(from: Double): Double? {
        if (step <= 0.0) return null
        val raw = if (onGrid(from)) (Math.round(from / step) - 1) * step else from - step
        val x = roundToPlate(raw)
        return if (x <= 0.0 || x < floor - 1e-6) null else x
    }

    /** Heavier loads, nearest first, up to `limit`. The first step is always offered. */
    fun upsTo(from: Double, limit: Double): List<Double> {
        val out = ArrayList<Double>()
        var x = up(from)
        while (x != null && (out.isEmpty() || x <= limit + 1e-6) && out.size < 40) {
            out.add(x)
            x = up(x)
        }
        return out
    }

    /** Lighter loads, nearest first, down to `limit`. The first step is always offered. */
    fun downsTo(from: Double, limit: Double): List<Double> {
        val out = ArrayList<Double>()
        var x = down(from)
        while (x != null && (out.isEmpty() || x >= limit - 1e-6) && out.size < 40) {
            out.add(x)
            x = down(x)
        }
        return out
    }
}

/**
 * The jump on a stack, read off his own log: the smallest gap between two
 * loads he has used on it (7 and 9 on the cable raise says the stack moves
 * 2 at a time). A gap more than twice the default is two plates skipped, not
 * the stack, so the default stays.
 */
fun learnedStep(history: List<List<PrevSet>>, fallback: Double): Double {
    val loads = history.flatten().map { roundToPlate(it.weight) }.filter { it > 0.0 }.distinct().sorted()
    val gap = loads.zipWithNext { a, b -> b - a }.filter { it >= 0.5 }.minOrNull() ?: return fallback
    return if (gap <= fallback * 2 + 1e-6) gap else fallback
}

/** The ladder for one lift in one mode at the venue `eq` describes. Null = no load to move. */
fun loadLadderFor(name: String, machine: Boolean, eq: Equipment, history: List<List<PrevSet>>): LoadLadder? {
    if (machine) return LoadLadder(1.0, grid = true, floor = 1.0)
    return when (implementOf(name)) {
        Implement.DUMBBELL -> LoadLadder(max(0.5, eq.dumbbellStepKg), grid = true, max = eq.dumbbellMaxKg)
        Implement.BARBELL -> LoadLadder(2 * eq.plateKg)
        Implement.BELT -> LoadLadder(eq.plateKg)
        Implement.VEST -> LoadLadder(eq.vestStepKg, max = eq.vestMaxKg)
        Implement.MACHINE -> LoadLadder(learnedStep(history, eq.cableStepKg))
        Implement.PLATE -> LoadLadder(eq.plateKg)
        Implement.BODY -> null
    }
}

/** Body mass under the load on loaded calisthenics, so a belt plate is weighed against what the arms move. */
fun bodyUnder(name: String, machine: Boolean): Double =
    if (!machine && isLoadedBodyweight(name)) BodyMass.kg else 0.0

// ─── Reading a session ────────────────────────────────────────────────────

/**
 * The working sets of one session. Usually the heaviest load; but when the
 * last load was used for two or more sets, that one (a load taken down after
 * set 1 settles on the lighter one).
 */
fun workingSets(all: List<PrevSet>): List<PrevSet> {
    if (all.isEmpty()) return all
    // v35: a bodyweight set after loaded ones (the belt-off max set) is not
    // the lift's load, so it never decides the working sets.
    val sets = loadedPart(all)
    val lastLoad = sets.last().weight
    val load = if (sets.count { it.weight == lastLoad } >= 2) lastLoad else sets.maxOf { it.weight }
    return sets.filter { it.weight == load }
}

/** The sets before a trailing run of bodyweight sets, when anything before them carried load. */
fun loadedPart(sets: List<PrevSet>): List<PrevSet> =
    if (sets.any { it.weight > 0.0 }) sets.dropLastWhile { it.weight <= 0.0 } else sets

/** The trailing bodyweight sets after loaded ones: the belt-off finisher. Empty when there are none. */
fun finisherPart(sets: List<PrevSet>): List<PrevSet> =
    if (sets.any { it.weight > 0.0 }) sets.takeLastWhile { it.weight <= 0.0 } else emptyList()

/**
 * What one session says, in reps to failure at its load:
 *   kLast   the last set (the rep-out), and
 *   tEarly  a set before it, which is fresher.
 * Logged RPE wins. Without it, a set is read as stopped at the plan's effort.
 */
data class Reading(
    val load: Double,
    val kLast: Int,
    val tEarly: Int,
    val measured: Boolean,
    /** The most and the fewest reps on the sets before the last. */
    val earlyReps: Int,
    val earlyFloor: Int,
    val lastReps: Int,
    /** Every working set's reps, in order: a deload repeats them. */
    val lastByIndex: List<Int>,
)

fun readSession(sets: List<PrevSet>, effort: Effort): Reading? {
    val working = workingSets(sets).filter { it.reps > 0 }
    if (working.isEmpty()) return null
    val last = working.last()
    val early = if (working.size > 1) working.dropLast(1) else working
    val kLast = last.reps + (last.rpe?.let { 10 - it } ?: effort.last)
    // One set is its own last set: no fresher set before it to read.
    val fatigue = if (working.size > 1) LAST_SET_FATIGUE else 0
    // An unrated early set is read as stopped at the plan's effort, unless the
    // last set says otherwise: 6, 6, 3 means the 6s were close to the limit,
    // not two short of it.
    val tRaw = early.maxOf { s ->
        val rated = s.rpe?.let { s.reps + 10 - it }
        rated ?: min(s.reps + effort.early, max(s.reps, kLast + fatigue + 1))
    }
    val measured = last.rpe != null || (last.out && (working.size == 1 || last.reps != early.last().reps))
    return Reading(
        load = last.weight,
        kLast = max(1, kLast),
        tEarly = max(tRaw, kLast + fatigue),
        measured = measured,
        earlyReps = early.maxOf { it.reps },
        earlyFloor = early.minOf { it.reps },
        lastReps = last.reps,
        lastByIndex = working.map { it.reps },
    )
}

/** Reps to failure at `to`, from `reps` to failure at `from`, on his curve, to the nearest rep. */
fun repsAt(reps: Int, from: Double, to: Double, body: Double, curve: Double): Int {
    val f = from + body
    val t = to + body
    if (f <= 0.0 || t <= 0.0) return reps
    if (to == from) return reps
    return max(0, Math.round((curve + reps) * f / t - curve).toInt())
}

/**
 * His rep curve for one lift: Epley's 30 as the prior, pulled toward what his
 * own measured rep-outs at two loads say. A low number means his reps hold up
 * when the load goes up, a high one that they fall fast.
 */
fun repCurveFor(name: String, history: List<List<PrevSet>>, fatigued: List<Boolean>, effort: Effort, machine: Boolean): Double {
    val body = bodyUnder(name, machine)
    val readings = history
        .filterIndexed { i, _ -> fatigued.getOrNull(i) != true }
        .mapNotNull { readSession(it, effort) }
    val estimates = readings.zipWithNext { newer, older ->
        if (!newer.measured || !older.measured) return@zipWithNext null
        val w1 = newer.load + body
        val w0 = older.load + body
        if (w0 <= 0.0 || w1 <= 0.0 || kotlin.math.abs(w1 - w0) / w0 < 0.02) return@zipWithNext null
        val c = (w0 * older.kLast - w1 * newer.kLast) / (w1 - w0)
        if (!c.isFinite() || c <= 0.0) null else c.coerceIn(CURVE_MIN, CURVE_MAX)
    }.filterNotNull()
    return (EPLEY_C + estimates.sum()) / (1 + estimates.size)
}

// ─── The rule ─────────────────────────────────────────────────────────────

private fun fmtLoad(x: Double, machine: Boolean): String = if (machine) stackNo(x) else "${kg(x)} kg"

private fun lastCue(min: Int, effort: Effort): String = "Last set: $min+ reps, ${repOutCue(effort.last)}"

/**
 * One weighted lift (kg or a machine number) through the rule. `history` is
 * NEWEST FIRST and holds only honest sessions (no bad days). Returns null when
 * the kit has run out (the top dumbbell at home, the vest's ceiling, a jump
 * the reps can never cover): the caller's capped ladder takes over.
 */
fun repOutWeighted(
    name: String,
    range: RepRange,
    history: List<List<PrevSet>>,
    n: Int,
    kind: ExerciseKind,
    effort: Effort,
    ladder: LoadLadder,
    curve: Double,
    machine: Boolean,
    repOut: Boolean,
    deload: Boolean = false,
): List<Suggestion>? {
    val readings = history.mapNotNull { readSession(it, effort) }
    val now = readings.firstOrNull() ?: return null
    val body = bodyUnder(name, machine)
    val L = now.load
    val lo = range.min
    val hi = range.max.toInt()
    val ceiling = if (kind == ExerciseKind.MAIN) min(20, cappedRepCeiling(name)) else cappedRepCeiling(name)
    val prev = readings.getOrNull(1)
    val older = readings.getOrNull(2)

    fun earlyAt(x: Double) = repsAt(now.tEarly, L, x, body, curve) - effort.early
    fun lastAt(x: Double) = repsAt(now.kLast, L, x, body, curve) - effort.last
    val tNow = now.tEarly - effort.early

    fun plan(load: Double, early: Int, lastMin: Int, why: String, tone: Tone): List<Suggestion> {
        val e = max(1, early)
        val l = max(1, lastMin)
        return List(n) { i ->
            if (repOut && i == n - 1) Suggestion(l, load, lastCue(l, effort), tone, repOut = true)
            else Suggestion(e, load, why, tone)
        }
    }

    // Deload week: the same load and the same reps as last time, nothing to the limit.
    if (deload) {
        return List(n) { i ->
            val r = now.lastByIndex.getOrNull(i) ?: now.lastByIndex.last()
            Suggestion(r, L, "Deload. Same load, stop 3 short", Tone.HOLD)
        }
    }

    // A jump that came back short, within the window: that load needs two
    // more reps of headroom before it is tried again.
    fun failedAt(x: Double): Boolean = readings.drop(1).any { it.load >= x - 1e-6 && it.load > L && it.tEarly - effort.early < lo }

    // Lighter loads, nearest first, never more than a quarter off.
    fun downs(): List<Double> = ladder.downsTo(L, (L + body) * (1 - MAX_DOWN_SHARE) - body)

    // 1. Wrong load: the early sets would land two or more under the range.
    // Down to the heaviest load that leaves a rep of room above the bottom.
    if (tNow <= lo - 2) {
        val d = downs()
        val x = d.firstOrNull { earlyAt(it) >= lo + 1 } ?: d.lastOrNull()
        if (x != null) {
            val jumpedHere = prev != null && prev.load < L
            val why = if (jumpedHere) "${fmtLoad(L, machine)} was too big a jump. ${fmtLoad(x, machine)} now"
            else "Too heavy for $lo-$hi. ${fmtLoad(x, machine)} now"
            return plan(x, earlyAt(x), lastAt(x), why, Tone.DOWN)
        }
        return plan(L, max(tNow, now.earlyFloor), now.kLast - effort.last + 1, "Short last time. Same load, build to $lo", Tone.HOLD)
    }

    // 2. The top of the range is earned. One step, one more per rep past the
    // top, never past two steps or 10% of what moves, and only onto a load
    // that keeps the early sets AND the rep-out in the range.
    if (tNow >= hi) {
        val limit = L + max(2 * ladder.step, MAX_UP_SHARE * (L + body))
        val ups = ladder.upsTo(L, limit).take(1 + (tNow - hi))
        val x = ups.lastOrNull { earlyAt(it) >= lo + (if (failedAt(it)) 2 else 0) && lastAt(it) >= lo }
        if (x != null) {
            val why = if (machine) "Top of range. Up to ${stackNo(x)}" else "Top of range. +${kg(x - L)} kg"
            return plan(x, earlyAt(x), lastAt(x), why, Tone.UP)
        }
        val next = ladder.up(L) ?: return null
        if (tNow >= ceiling) {
            // The reps ran out of room. Take the jump if it leaves a real set, else the caller's techniques.
            if (earlyAt(next) >= MIN_JUMP_REPS) {
                return plan(next, earlyAt(next), lastAt(next), "$ceiling reps owned. ${fmtLoad(next, machine)}, aim for ${earlyAt(next)}", Tone.UP)
            }
            return null
        }
        // The next load is too big a jump for these reps: keep adding reps until it fits.
        val need = repsNeededFor(next, lo + (if (failedAt(next)) 2 else 0), L, body, curve, effort, ceiling)
        val early = max(now.earlyFloor, min(tNow, now.earlyReps + MAX_EARLY_GAIN))
        val why = if (need != null) "${fmtLoad(next, machine)} after $need reps here" else "Add reps"
        return plan(L, early, now.kLast - effort.last + 1, why, Tone.UP)
    }

    // 3. Misses and stalls, judged at the same load.
    val sameAsPrev = prev != null && prev.load == L
    val miss = tNow < lo || now.lastReps < lo || (sameAsPrev && now.kLast <= prev!!.kLast - 2)
    val prevMiss = sameAsPrev && (
        prev!!.tEarly - effort.early < lo || prev.lastReps < lo ||
            (older != null && older.load == L && prev.kLast <= older.kLast - 2)
        )
    if (miss && prevMiss) {
        val d = downs()
        val x = d.firstOrNull { earlyAt(it) >= lo + 1 } ?: d.lastOrNull()
        if (x != null) return plan(x, earlyAt(x), lastAt(x), "Missed twice. ${fmtLoad(x, machine)} for ${earlyAt(x)}", Tone.DOWN)
    }
    // A stall: three sessions at this load and neither the early sets nor the
    // rep-out moved. Early sets already at the top are waiting on the last
    // set, not stalled.
    val stalled = sameAsPrev && older != null && older.load == L &&
        now.kLast <= older.kLast && now.earlyReps <= older.earlyReps && now.earlyReps < hi
    if (stalled && !miss) {
        val x = ladder.down(L)
        if (x != null) return plan(x, earlyAt(x), lastAt(x), "No gain in 3 sessions. ${fmtLoad(x, machine)} for ${earlyAt(x)}, then build", Tone.DOWN)
    }
    if (miss) {
        val early = min(hi, maxOf(tNow, now.earlyFloor, min(lo, now.earlyReps + 1)))
        return plan(L, early, now.kLast - effort.last + 1, "Short last time. Same load", Tone.HOLD)
    }

    // 4. In the range: every working set gets at least one rep more than last
    // time (more if the rep-out says there is room), until the top earns the
    // load. Never "same reps" (his call, 2026-11-18): flat early sets meant no
    // progress unless the last set moved.
    val early = min(hi, max(now.earlyReps + 1, min(tNow, now.earlyReps + MAX_EARLY_GAIN)))
    val why = if (early > now.earlyReps) "${now.earlyReps} last time. $early now" else "$hi on every set, then the load goes up"
    return plan(L, early, now.kLast - effort.last + 1, why, Tone.UP)
}

/** The early-set reps at `from` that let `to` land on `want` early reps. Null past the ceiling. */
private fun repsNeededFor(to: Double, want: Int, from: Double, body: Double, curve: Double, effort: Effort, ceiling: Int): Int? {
    for (t in 1..(ceiling + effort.early + 1)) {
        if (repsAt(t, from, to, body, curve) - effort.early >= want) return t - effort.early
    }
    return null
}

// ─── Live: the sets left follow the set just logged ───────────────────────

/**
 * After set `index` of `ex` is logged, the UNTOUCHED sets after it follow it.
 * Untouched = still exactly what was suggested, so a number he typed himself
 * is never overwritten. Works in kg and machine mode on lifts with a load
 * ladder (ModeRef.loadStep), never on ladders, holds, warm-ups or techniques.
 *
 *   set short by 3+ (or two under the range)   one load down, reps from the curve
 *   set over by 3+ and past the top            one load up, if it keeps the range
 *   he changed the load himself                the rest of the sets take his load
 *   otherwise                                   the rest match this set, the rep-out beats it
 */
fun adjustAfterSet(ex: SessionExercise, index: Int): SessionExercise {
    val ref = ex.byMode[ex.mode] ?: return ex
    val step = ref.loadStep ?: return ex
    if (ex.timed || ex.kind == ExerciseKind.WARMUP || ex.ladderId != null || ex.technique != null) return ex
    if (ex.mode == LoadMode.BODYWEIGHT) return ex
    val range = parseRepTarget(ex.reps)?.takeIf { !it.open } ?: return ex
    val sets = ex.sets
    val s = sets.getOrNull(index)?.takeIf { it.done && it.reps > 0 && it.weight > 0.0 } ?: return ex
    val sugs = ref.suggestions
    val planned = sugs.getOrNull(index) ?: return ex
    if (planned.repOut || planned.reason.startsWith("Deload")) return ex
    val todo = ((index + 1)..sets.lastIndex).filter { j ->
        val c = sets[j]
        val g = sugs.getOrNull(j)
        !c.done && g != null && !g.finisher && c.reps == g.reps && c.weight == g.weight
    }
    if (todo.isEmpty()) return ex

    val machine = ex.mode == LoadMode.MACHINE
    val effort = effortFor(ex.kind, ex.rir)
    val body = bodyUnder(ex.name, machine)
    val curve = ref.repCurve
    val ladder = LoadLadder(step, ref.loadGrid, ref.loadMax, if (machine) 1.0 else 0.0)
    val L = s.weight
    val lo = range.min
    val hi = range.max.toInt()
    val tEarly = s.reps + (s.rpe?.let { 10 - it } ?: effort.early)
    val kLast = tEarly - LAST_SET_FATIGUE
    val tNow = tEarly - effort.early
    fun earlyAt(x: Double) = repsAt(tEarly, L, x, body, curve) - effort.early
    fun lastAt(x: Double) = repsAt(kLast, L, x, body, curve) - effort.last

    var load = L
    var why: String? = if (planned.weight != L) "Your load: ${fmtLoad(L, machine)}" else null
    var tone = Tone.HOLD
    if (s.reps <= planned.reps - 3 || tNow <= lo - 2) {
        val floorLoad = (L + body) * (1 - MAX_DOWN_SHARE) - body
        val downs = ladder.downsTo(L, floorLoad)
        val x = downs.firstOrNull { earlyAt(it) >= lo } ?: downs.lastOrNull()
        if (x != null && earlyAt(x) > tNow) {
            load = x
            why = "Set ${index + 1} was short. ${fmtLoad(x, machine)} now"
            tone = Tone.DOWN
        }
    } else if (planned.weight == L && s.reps >= planned.reps + 3 && tNow >= hi) {
        val x = ladder.up(L)
        if (x != null && earlyAt(x) >= lo + 1) {
            load = x
            why = "Set ${index + 1} was light. ${fmtLoad(x, machine)} now"
            tone = Tone.UP
        }
    }
    val early = max(1, if (load == L) tNow else earlyAt(load))
    val lastMin = max(1, if (load == L) kLast - effort.last + 1 else lastAt(load))
    val note = why ?: if (early > planned.reps) "Set ${index + 1}: ${s.reps}. Keep it" else "Set ${index + 1}: ${s.reps}. Match it"
    if (why == null && early == planned.reps && todo.all { j -> !sugs[j].repOut || sugs[j].reps == lastMin }) return ex

    val newSugs = sugs.toMutableList()
    val newSets = sets.toMutableList()
    todo.forEach { j ->
        val old = sugs[j]
        val reps = if (old.repOut) lastMin else early
        val sug = if (old.repOut) old.copy(reps = reps, weight = load, reason = lastCue(reps, effort))
        else old.copy(reps = reps, weight = load, reason = note, tone = if (why != null) tone else Tone.UP)
        newSugs[j] = sug
        newSets[j] = sets[j].copy(reps = reps, weight = load)
    }
    val newRef = ref.copy(suggestions = newSugs)
    return ex.copy(sets = newSets, byMode = ex.byMode + (ex.mode to newRef))
}

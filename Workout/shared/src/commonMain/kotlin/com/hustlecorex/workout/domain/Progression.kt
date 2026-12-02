package com.hustlecorex.workout.domain

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sign
import com.hustlecorex.workout.platform.Math

/**
 * SET SUGGESTIONS + TREND.
 *
 * v32 (2026-11-14): every lift with a load (kg or a machine number) runs
 * through the REP-OUT ENGINE in RepOut.kt: the last set is reps out and
 * measures him, the loads come from the kit that really exists (the gym rack,
 * one plate, the jump on a stack learned from his log), his own rep curve
 * predicts what a heavier load leaves, and the sets left adjust after each
 * logged set. Sources and the reasoning: docs/v32-progression.md.
 *
 * What still lives here, from v12:
 *   - FATIGUED SESSIONS (three or more lifts went backwards together) are a
 *     bad day, not a stall: never a miss, and the session after repeats.
 *   - CAPPED LOADS (the 16 kg pair at home, the vest's ceiling, a stack whose
 *     next number is too big a jump for any rep count) do not stall: reps
 *     extend to 20 or 30, then slow reps, partials, myo-reps.
 *   - BODYWEIGHT moves read their reps the same way and take the belt or the
 *     vest at the top of the range.
 *   - HOLDS grow 2 s a session, 3 s past 30 s, to a ceiling.
 *   - Max tests, typo guards, "Max" targets, timed routines.
 *
 * The rule is pure: same history in, same answer out.
 */

// ─── RPE / RIR ────────────────────────────────────────────────────────────
// Logged on the 6-10 scale, where RPE = 10 - reps in reserve.

val RPE_SCALE: List<Int> = listOf(6, 7, 8, 9, 10)

val RPE_LABEL: Map<Int, String> = mapOf(
    6 to "4+ left",
    7 to "3 left",
    8 to "2 left",
    9 to "1 left",
    10 to "Failure",
)

private const val RPE_ALL_OUT = 10

/** Target reps in reserve by lift kind. Compounds stay 2 short, accessories 1. */
fun targetRir(kind: ExerciseKind): Int = when (kind) {
    ExerciseKind.MAIN -> 2
    else -> 1
}

/** Epley is trustworthy to about 10-12 reps and drifts 5-10% past that. */
const val E1RM_MAX_REPS = 12

/** How many past sessions the rule reads. */
const val HISTORY_SESSIONS = 3

private const val STALL_SESSIONS = 3

/** Two misses in a row come off about this much, and at least one step. */
private const val DROP_FRACTION = 0.075

/** Typos: kilos typed into the reps box. Three times the ceiling AND 30 over it. */
private const val TYPO_FACTOR = 3.0
private const val TYPO_MARGIN = 30.0
private const val TYPO_OPEN_CAP = 100

/** A first vest or belt load is never more than this share of bodyweight. */
private const val FIRST_LOAD_SHARE = 0.10

// ─── Techniques for capped lifts ──────────────────────────────────────────

/** In order. Null is plain reps. Stored on each logged set's `tempo`. */
val TECHNIQUES: List<String?> = listOf(null, "slow", "partials", "myo")

fun techniqueLabel(t: String?): String? = when (t) {
    "slow" -> "3 s down, 1 s pause in the stretch"
    "partials" -> "Slow reps, then 3-6 half reps in the stretch after the last set"
    "myo" -> "Last set: myo-reps. 15 s rest, then 3-5 mini-sets of 3-5"
    else -> null
}

fun techniqueShort(t: String?): String? = when (t) {
    "slow" -> "Slow"
    "partials" -> "Slow + partials"
    "myo" -> "Myo-reps"
    else -> null
}

private fun stageOf(t: String?): Int = TECHNIQUES.indexOf(t).coerceAtLeast(0)

// ─── Parsing the written target ───────────────────────────────────────────

private val TIME_TARGET = Regex("(min|sec|routine)")
private val OPEN_TARGET = Regex("(max|failure)")
private val DIGIT_RUN = Regex("\\d+")

/**
 * "8-15" -> 8..15 - "3-6+" -> 3..6 open - "Max" / "Failure" -> open
 * "5 min" / "Full routine" -> null, there is nothing to progress on those.
 */
fun parseRepTarget(target: String?): RepRange? {
    val t = (target ?: "").trim()
    if (t.isEmpty()) return null
    val low = t.lowercase()
    if (TIME_TARGET.containsMatchIn(low)) return null
    if (OPEN_TARGET.containsMatchIn(low)) return RepRange(1, Double.POSITIVE_INFINITY, open = true)
    val nums = DIGIT_RUN.findAll(t).map { it.value }.toList()
    if (nums.isEmpty()) return null
    val min = nums[0].toIntOrNull() ?: return null
    val max = if (nums.size > 1) nums[1].toIntOrNull() ?: min else min
    return RepRange(min, maxOf(min, max).toDouble(), open = t.contains("+"))
}

fun defaultRepsFromTarget(target: String?): Int =
    DIGIT_RUN.find(target ?: "")?.value?.toIntOrNull() ?: 8

/** 40.0 renders "40", 2.5 renders "2.5". */
fun kg(d: Double): String {
    if (d == 0.0) return "0"
    val s = d.toString()
    return if (s.endsWith(".0")) s.dropLast(2) else s
}

// ─── Guard rails ──────────────────────────────────────────────────────────

/**
 * Applied to every ordinary answer: one session never moves the load by more
 * than two increments or 10%, whichever is bigger, the load lands on a whole
 * kilo, and nothing comes back negative. Reps are never capped.
 *
 * A re-base or a first load is deliberately NOT guarded: those are a new
 * starting point, not a step from the last one.
 */
fun guard(name: String, prev: PrevSet?, s: Suggestion): Suggestion {
    val base = prev?.weight ?: 0.0
    val cap = maxOf(2.0 * increment(name), base * 0.10)
    val delta = s.weight - base
    val capped = if (abs(delta) > cap) base + sign(delta) * cap else s.weight
    return s.copy(weight = roundToPlate(capped), reps = maxOf(0, s.reps))
}


// ─── Prediction ───────────────────────────────────────────────────────────

/**
 * Reps expected at a new load at the same effort. Epley rearranged:
 * r' = (30 + r) x from / to - 30, counting body mass under loaded
 * calisthenics. Rounded toward caution.
 */
fun predictReps(name: String, reps: Int, fromKg: Double, toKg: Double): Int {
    val body = if (isLoadedBodyweight(name)) BodyMass.kg else 0.0
    val from = fromKg + body
    val to = toKg + body
    if (reps <= 0 || from <= 0.0 || to <= 0.0) return maxOf(0, reps)
    val r = (30.0 + reps) * from / to - 30.0
    val whole = if (to >= from) floor(r + 1e-9) else ceil(r - 1e-9)
    return maxOf(0, whole.toInt())
}

/** The added load that should give `reps` reps, from a set of `fromReps` at `fromKg`. */
fun loadForReps(name: String, fromReps: Int, fromKg: Double, reps: Int): Double {
    val body = if (isLoadedBodyweight(name)) BodyMass.kg else 0.0
    val e1 = (fromKg + body) * (1 + fromReps / 30.0)
    return e1 / (1 + reps / 30.0) - body
}

private fun clampReps(reps: Int, range: RepRange): Int =
    minOf(range.max.toInt(), maxOf(range.min, reps))

// ─── The rule ─────────────────────────────────────────────────────────────

/** Set i reads set i last time, or the last set done when this session has more. */
private fun pick(sets: List<PrevSet>, i: Int): PrevSet = sets.getOrNull(i) ?: sets.last()

private fun looksLikeTypo(s: PrevSet, range: RepRange): Boolean =
    if (range.open) s.reps > TYPO_OPEN_CAP
    else s.reps > maxOf(range.max * TYPO_FACTOR, range.max + TYPO_MARGIN)

/** Top of the range, judged by the kind of lift. */
fun reachedTop(working: List<PrevSet>, range: RepRange, kind: ExerciseKind): Boolean {
    if (working.isEmpty() || range.open) return false
    val max = range.max.toInt()
    return if (kind == ExerciseKind.MAIN) {
        working.all { it.reps >= max }
    } else {
        working.first().reps >= max && working.last().reps >= range.min
    }
}

/** Reps in reserve read off a logged RPE, or null when nothing was logged. */
private fun rirOf(s: PrevSet): Int? = s.rpe?.let { 10 - it }

/** Every rated working set left at least two more in the tank than the target. */
private fun wasEasy(working: List<PrevSet>, kind: ExerciseKind): Boolean {
    val rated = working.mapNotNull { rirOf(it) }
    return rated.isNotEmpty() && rated.size == working.size && rated.all { it >= targetRir(kind) + 2 }
}

/** One past session of one exercise, with whether that whole session was a bad day. */
private data class Past(val sets: List<PrevSet>, val fatigued: Boolean) {
    /** v32: the settled load (RepOut.kt, workingSets), usually the heaviest. */
    val working: List<PrevSet> get() = workingSets(sets)
    val workKg: Double get() = working.first().weight
    val first: Int get() = working.first().reps
    val technique: String? get() = working.first().tempo
}

/** Is `s` a miss, given the session before it? */
private fun missed(s: Past, before: Past?, range: RepRange): Boolean {
    if (s.working.any { it.reps < range.min }) return true
    if (before != null && before.workKg == s.workKg && s.first <= before.first - 2) return true
    return false
}

/**
 * Suggestions for every planned set of one exercise.
 *
 * `history` is NEWEST FIRST: one entry per past session, its completed sets in
 * order. `fatigued` lines up with `history` and marks sessions where three or
 * more lifts went backwards together.
 */
fun suggestExercise(
    name: String,
    target: String,
    sets: Int,
    weighted: Boolean = false,
    timed: Boolean = false,
    history: List<List<PrevSet>> = emptyList(),
    kind: ExerciseKind = ExerciseKind.ACCESSORY,
    equipment: Equipment = Equipment(),
    fatigued: List<Boolean> = emptyList(),
    /** Deload week: same load, same reps, nothing progresses. */
    deload: Boolean = false,
    /** Machine mode: the weight is the number on the stack. See RepOut.kt. */
    machine: Boolean = false,
    /** v32: the plan's reps in reserve ("0-1", "1-2"). Decides the rep-out's effort. */
    rir: String? = null,
    /** v35: the last set is bodyweight, max reps (PlannedExercise.bwFinisher). */
    bwFinisher: Boolean = false,
): List<Suggestion> {
    val n = maxOf(1, sets)

    // v35: the belt-off finisher. The sets before it run the usual rule on the
    // loaded sets of each session; the last set beats the last finisher.
    if (bwFinisher && weighted && !machine && !timed && n >= 2 && !isMaxTest(name)) {
        val loaded = history.map { loadedPart(it) }
        val main = suggestExercise(name, target, n - 1, true, false, loaded, kind, equipment, fatigued, deload, false, rir)
        return main + finisherSuggestion(target, history)
    }
    val sessions = history.mapIndexed { i, s -> s to (fatigued.getOrNull(i) == true) }.filter { it.first.isNotEmpty() }

    // 0. The end-of-block max test. Always one all-out set, so a set taken to
    // failure last time is not a reason to repeat it: the number to beat is
    // simply the best set last time.
    if (isMaxTest(name)) {
        val best = sessions.firstOrNull()?.first?.filter { it.reps in 1..TYPO_OPEN_CAP }?.maxOfOrNull { it.reps }
        return List(n) {
            if (best == null) Suggestion(defaultRepsFromTarget(target), 0.0, "First test. One all-out set, log what you get", Tone.HOLD)
            else Suggestion(best + 1, 0.0, "Beat $best. One all-out set", Tone.UP)
        }
    }

    // 1. Holds. Before the target is parsed: a hold's target is a bare "45".
    if (timed) {
        val lastHold = sessions.firstOrNull()?.first?.filter { it.reps > 0 }?.takeIf { it.isNotEmpty() }
        if (deload && lastHold != null) {
            val secs = lastHold.minOf { it.reps }
            val load = roundToPlate(lastHold.maxOf { it.weight })
            return List(n) { Suggestion(secs, load, "Deload. Same hold", Tone.HOLD) }
        }
        return suggestHolds(name, target, n, sessions.map { it.first }, equipment)
    }

    // 2. "5 min", "Full routine". Nothing to count, nothing to beat.
    val range = parseRepTarget(target)
    if (range == null) {
        val last = sessions.firstOrNull()?.first
        return List(n) { i ->
            val p = last?.let { pick(it, i) }
            Suggestion(reps = p?.reps ?: defaultRepsFromTarget(target), weight = p?.weight ?: 0.0, reason = "As programmed", tone = Tone.HOLD)
        }
    }

    // 3. Typos and zero-rep taps out. No usable history is a baseline.
    val latestWasTypo = sessions.firstOrNull()?.first?.all { looksLikeTypo(it, range) } == true
    val clean = sessions
        .map { (s, f) -> Past(s.filterNot { it.reps <= 0 || looksLikeTypo(it, range) }, f) }
        .filter { it.sets.isNotEmpty() }
    val last = clean.firstOrNull()
    if (last == null) {
        val reps = if (range.open) defaultRepsFromTarget(target) else range.min
        val why = if (latestWasTypo) "Last log looked off" else "First time"
        val what = when {
            machine -> "Pick the number for $reps"
            weighted -> "Pick a load for $reps"
            else -> "Start at $reps"
        }
        return List(n) { Suggestion(reps, 0.0, "$why. $what", Tone.HOLD) }
    }

    // 4. A bad day is repeated, never progressed and never punished.
    if (last.fatigued) {
        return List(n) { i ->
            val p = pick(last.working, i)
            Suggestion(p.reps, roundToPlate(last.workKg), "Rough session last time. Repeat it", Tone.HOLD, technique = last.technique)
        }
    }
    // Bad days are left out of every comparison below.
    val honest = clean.filter { !it.fatigued }
    val before = honest.getOrNull(1)
    val effort = effortFor(kind, rir)
    val repOut = usesRepOut(name, kind, range, timed)
    val history = honest.map { it.sets }

    // A machine number is not a kilo: the ladder is one number at a time.
    if (machine) {
        if (last.workKg <= 0.0) {
            return List(n) { i -> Suggestion(maxOf(range.min, pick(last.working, i).reps), 0.0, "Pick the number on the stack", Tone.HOLD) }
        }
        if (range.open) return openRange(last, n, last.workKg)
        val ladder = loadLadderFor(name, true, equipment, history)!!
        val curve = repCurveFor(name, history, emptyList(), effort, true)
        return repOutWeighted(name, range, history, n, kind, effort, ladder, curve, true, repOut, deload)
            ?: capped(name, range, last, before, n, kind, last.workKg, last.workKg)
    }

    val cap = equipment.capFor(name)

    // Deload week on a bodyweight move: the same reps as last time, every set
    // stopped 3 short. Nothing progresses, nothing is punished.
    if (deload && (!weighted || last.workKg <= 0.0)) {
        val tech = last.technique
        return List(n) { i ->
            val p = pick(last.working, i)
            Suggestion(p.reps, 0.0, "Deload. Same load, stop 3 short", Tone.HOLD, technique = tech)
        }
    }

    // 5. Bodyweight, or a weighted history that never carried load.
    if (!weighted || last.workKg <= 0.0) {
        return bodyweight(name, range, last, before, n, kind, equipment, cap, effort, repOut, history)
    }

    // 6. Weighted.
    val workKg = last.workKg
    if (range.open) return openRange(last, n, workKg)

    // 6a. At the ceiling of the kit: the capped ladder (more reps, slow reps, partials, myo).
    if (cap != null && workKg >= cap) {
        if (deload) return List(n) { i -> Suggestion(pick(last.working, i).reps, roundToPlate(workKg), "Deload. Same load, stop 3 short", Tone.HOLD, technique = last.technique) }
        return capped(name, range, last, before, n, kind, roundToPlate(workKg), cap)
    }

    // 6b. The rep-out engine (RepOut.kt): real loads, his own rep curve.
    val ladder = loadLadderFor(name, false, equipment, history)
    if (ladder != null) {
        val curve = repCurveFor(name, history, emptyList(), effort, false)
        repOutWeighted(name, range, history, n, kind, effort, ladder, curve, false, repOut, deload)?.let { return it }
        return capped(name, range, last, before, n, kind, roundToPlate(workKg), cap ?: workKg)
    }

    // 6c. No ladder for this lift: one more rep a set at the same load.
    val max = range.max.toInt()
    return List(n) { i ->
        val p = pick(last.working, i)
        if (p.reps >= max) Suggestion(max, workKg, "At the top. Hold $max", Tone.HOLD)
        else Suggestion(p.reps + 1, workKg, "${p.reps} last time. One more", Tone.UP)
    }
}

/** The belt-off max set: beat the newest finisher he logged. */
private fun finisherSuggestion(target: String, history: List<List<PrevSet>>): Suggestion {
    val best = history.asSequence().map { finisherPart(it) }.firstOrNull { it.isNotEmpty() }
        ?.filter { it.reps in 1..TYPO_OPEN_CAP }?.maxOfOrNull { it.reps }
    return if (best == null) {
        val start = parseRepTarget(target)?.takeIf { !it.open }?.max?.toInt() ?: defaultRepsFromTarget(target)
        Suggestion(start, 0.0, "Belt off. Bodyweight, max reps. Log what you get", Tone.HOLD, repOut = true, finisher = true)
    } else {
        Suggestion(best + 1, 0.0, "Belt off. Bodyweight, max reps. Beat $best", Tone.UP, repOut = true, finisher = true)
    }
}

/** "Max" and "Failure" targets: beat every set, repeat one taken to failure. */
private fun openRange(last: Past, n: Int, load: Double): List<Suggestion> = List(n) { i ->
    val p = pick(last.working, i)
    if ((p.rpe ?: 0) >= RPE_ALL_OUT) Suggestion(p.reps, load, "Failure last time. Repeat", Tone.HOLD)
    else Suggestion(p.reps + 1, load, "Beat ${p.reps}", Tone.UP)
}

/**
 * Bodyweight. Reps are the lever until the top, then load (for a move that
 * takes it) or the capped ladder (for one that does not).
 */
private fun bodyweight(
    name: String,
    range: RepRange,
    last: Past,
    before: Past?,
    n: Int,
    kind: ExerciseKind,
    eq: Equipment,
    cap: Double?,
    effort: Effort,
    repOut: Boolean,
    @Suppress("UNUSED_PARAMETER") history: List<List<PrevSet>>,
): List<Suggestion> {
    val working = last.working
    if (range.open) {
        val bump = if (wasEasy(working, kind)) 2 else 1
        return List(n) { i ->
            val p = pick(working, i)
            if ((p.rpe ?: 0) >= RPE_ALL_OUT) Suggestion(p.reps, 0.0, "Failure last time. Repeat", Tone.HOLD)
            else Suggestion(p.reps + bump, 0.0, "Beat ${p.reps}", Tone.UP)
        }
    }
    val max = range.max.toInt()
    // v32: read like a loaded lift (RepOut.kt): the early sets at the plan's
    // effort, the last set a rep-out.
    val now = readSession(last.sets, effort)
    val prev = before?.let { readSession(it.sets, effort) }
    val tNow = now?.let { it.tEarly - effort.early } ?: last.first

    if (tNow >= max) {
        if (takesAddedLoad(name)) {
            // The first load: what should drop set 1 to just above the bottom,
            // but never more than 10% of bodyweight to start with, on a real plate.
            val want = clampReps(range.min + 1, range)
            val step = addedLoadStep(name, eq)
            var load = loadForReps(name, last.first, 0.0, want)
            load = minOf(load, BodyMass.kg * FIRST_LOAD_SHARE)
            load = roundToPlate(Math.floor(load / step + 1e-9) * step)
            load = maxOf(step, load)
            if (cap != null) load = minOf(load, cap)
            val what = if (implementOf(name) == Implement.VEST) "vest" else "belt"
            return List(n) { i ->
                val reps = clampReps(predictReps(name, pick(working, i).reps, 0.0, load), range)
                val isLast = repOut && i == n - 1
                Suggestion(
                    reps, load,
                    if (isLast) "Last set: $reps+ reps, ${repOutCue(effort.last)}" else "Top of range. Put the $what on: ${kg(load)} kg",
                    Tone.UP, mode = LoadMode.WEIGHTED, repOut = isLast,
                )
            }
        }
        // No load to add: the capped ladder, at bodyweight.
        return capped(name, range, last, before, n, kind, 0.0, 0.0)
    }

    if (tNow < range.min && prev != null && prev.tEarly - effort.early < range.min) {
        return List(n) { Suggestion(range.min, 0.0, "Short twice. Try an easier version", Tone.DOWN) }
    }
    val earlyReps = now?.earlyReps ?: last.first
    // Every set at least one rep more than last time, never "same reps" (his call, 2026-11-18).
    val early = maxOf(1, minOf(max, maxOf(earlyReps + 1, minOf(tNow, earlyReps + 3))))
    val lastMin = maxOf(1, (now?.kLast ?: last.first) - effort.last + 1)
    val why = when {
        early < range.min -> "Build to ${range.min}"
        early > earlyReps -> "$earlyReps last time. $early now"
        else -> "$max on every set, then add load"
    }
    return List(n) { i ->
        if (repOut && i == n - 1) Suggestion(lastMin, 0.0, "Last set: $lastMin+ reps, ${repOutCue(effort.last)}", Tone.UP, repOut = true)
        else Suggestion(early, 0.0, why, Tone.UP)
    }
}

/**
 * THE CAPPED LADDER, for a lift at the heaviest load the kit allows (or a
 * bodyweight move with no load to add).
 *
 *   plain       reps extend past the range to the ceiling (20 compound, 30 isolation)
 *   slow        3 s lowering, 1 s pause in the stretch, reps back down, climb again
 *   partials    slow reps plus 3-6 lengthened partials after the last set
 *   myo         a myo-rep finisher on the last set
 *   done        everything owned: heavier kit or a harder variation
 *
 * Each stage starts once the one before reaches the ceiling at the top-of-range
 * rule for the lift's kind.
 */
private fun capped(
    name: String,
    range: RepRange,
    last: Past,
    before: Past?,
    n: Int,
    kind: ExerciseKind,
    workKg: Double,
    cap: Double,
): List<Suggestion> {
    val ceiling = maxOf(cappedRepCeiling(name), range.max.toInt())
    val ext = RepRange(range.min, ceiling.toDouble(), false)
    val tech = last.technique
    val stage = stageOf(tech)
    val what = when {
        workKg <= 0.0 -> "Bodyweight"
        implementOf(name) == Implement.VEST -> "Vest at ${kg(cap)} kg"
        implementOf(name) == Implement.DUMBBELL -> "${kg(cap)} kg dumbbells"
        else -> "${kg(workKg)} here"
    }

    if (reachedTop(last.working, ext, kind)) {
        if (stage < TECHNIQUES.lastIndex) {
            val next = TECHNIQUES[stage + 1]
            return List(n) { i ->
                // Slower reps cost about a third of them. Start there and climb.
                val reps = maxOf(range.min, (pick(last.working, i).reps * 0.65).toInt())
                Suggestion(reps, workKg, "$ceiling reps owned. Next: ${techniqueShort(next)}", Tone.UP, technique = next)
            }
        }
        return List(n) {
            Suggestion(ceiling, workKg, "$what fully owned. Time for heavier kit or a harder version", Tone.HOLD, technique = tech)
        }
    }

    if (missed(last, before?.takeIf { it.technique == tech }, ext)) {
        return List(n) { i ->
            Suggestion(maxOf(range.min, pick(last.working, i).reps), workKg, "Short last time. Same again", Tone.HOLD, technique = tech)
        }
    }

    return List(n) { i ->
        val p = pick(last.working, i)
        val reps = minOf(ceiling, p.reps + 1)
        val why = if (stage == 0) "$what is the top. Add reps to $ceiling" else "${techniqueShort(tech)}: one more rep"
        Suggestion(reps, workKg, why, Tone.UP, technique = tech)
    }
}

// ─── Machines ─────────────────────────────────────────────────────────────

/** "#7": a machine number as the runner shows it. */
fun stackNo(n: Double): String = "#" + kg(n)

// v32: machine stacks run through the rep-out engine (RepOut.kt) with a ladder
// of one number at a time. The old machineStack rule (2026-10-29) is gone.

// ─── Holds ────────────────────────────────────────────────────────────────

/** What happens to a hold once its ceiling is owned. */
sealed interface HoldNext {
    /** Add this much load and drop back to resetSecs. */
    data class AddLoad(val stepKg: Double, val resetSecs: Int) : HoldNext

    /** Stay at the ceiling. A stretch, not a test. */
    object Stay : HoldNext
}

data class HoldSpec(val startSecs: Int, val capSecs: Int, val next: HoldNext)

/** Holds with a known path. Everything else grows to 1.5x its programmed time and stays. */
private val HOLD_SPECS: Map<String, HoldSpec> = mapOf(
    "deadhang" to HoldSpec(30, 60, HoldNext.AddLoad(1.0, 30)),
    "ringsupporthold" to HoldSpec(20, 40, HoldNext.Stay),
    "rtosupporthold" to HoldSpec(10, 30, HoldNext.Stay),
    "plank" to HoldSpec(30, 60, HoldNext.Stay),
    // 2026-11-22: deep neck flexor endurance, healthy men average high 30s.
    "chintuckhold" to HoldSpec(20, 45, HoldNext.Stay),
)

fun holdSpec(name: String, target: String?): HoldSpec {
    HOLD_SPECS[norm(name)]?.let { return it }
    val programmed = DIGIT_RUN.find(target ?: "")?.value?.toIntOrNull() ?: 30
    // A stretch keeps its time: past about 4 min a muscle per session more
    // time buys nothing (Mobility.kt), so depth is the progress, not seconds.
    if (norm(name) in STRETCH_HOLDS) return HoldSpec(programmed, programmed, HoldNext.Stay)
    return HoldSpec(programmed, maxOf(programmed, (programmed * 1.5).toInt()), HoldNext.Stay)
}

/** +2 s a session, +3 s once past 30 s. Small enough to land every time. */
fun holdStep(secs: Int): Int = if (secs >= 30) 3 else 2

/**
 * Holds get ONE time for every set. The weakest set decides: every set has
 * to hold it before any of them grows.
 */
private fun suggestHolds(name: String, target: String, n: Int, sessions: List<List<PrevSet>>, eq: Equipment): List<Suggestion> {
    val spec = holdSpec(name, target)
    val last = sessions.firstOrNull()?.filter { it.reps > 0 }?.takeIf { it.isNotEmpty() }
    if (last == null) {
        val secs = spec.startSecs
        return List(n) { Suggestion(secs, 0.0, "First time. Hold ${secs}s", Tone.HOLD) }
    }
    val load = last.maxOf { it.weight }
    val weakest = last.minBy { it.reps }.reps
    val allOut = last.any { (it.rpe ?: 0) >= RPE_ALL_OUT }
    val s = when {
        allOut -> Suggestion(weakest, load, "Failure last time. Match ${weakest}s", Tone.HOLD)
        weakest >= spec.capSecs -> when (val nx = spec.next) {
            is HoldNext.AddLoad -> {
                val nextKg = roundToPlate(load + nx.stepKg)
                Suggestion(nx.resetSecs, nextKg, "${spec.capSecs}s owned. +${kg(nx.stepKg)} kg, back to ${nx.resetSecs}s", Tone.UP, mode = LoadMode.WEIGHTED)
            }
            HoldNext.Stay -> Suggestion(spec.capSecs, load, "${spec.capSecs}s is the goal. Keep it", Tone.HOLD)
        }
        else -> {
            val next = minOf(spec.capSecs, weakest + holdStep(weakest))
            Suggestion(next, load, "${weakest}s last time. +${next - weakest}s", Tone.UP)
        }
    }
    return List(n) { s }
}

/**
 * One set, given at most the two sessions before it. Kept for tests that
 * think in single sets; the app calls suggestExercise.
 */
fun suggestSet(
    name: String,
    target: String,
    weighted: Boolean = false,
    timed: Boolean = false,
    setIndex: Int = 0,
    prev: PrevSet? = null,
    prev2: PrevSet? = null,
    kind: ExerciseKind = ExerciseKind.ACCESSORY,
    equipment: Equipment = Equipment(),
): Suggestion {
    val history = if (prev == null) emptyList() else listOfNotNull(listOf(prev), prev2?.let { listOf(it) })
    val i = maxOf(0, setIndex)
    return suggestExercise(name, target, i + 1, weighted, timed, history, kind, equipment)[i]
}

/** Estimated 1RM only where it can be trusted, null above E1RM_MAX_REPS or without load. */
fun trustedE1rm(weight: Double, reps: Int): Double? =
    if (weight <= 0.0 || reps <= 0 || reps > E1RM_MAX_REPS) null else epley(weight, reps)

// ─────────────────────────────────────────────────────────────────────────
// TREND - am I actually getting better at this, read off the whole history.
//
// Everything above is a single step: what should the next set be, given the
// last one. That answers "what do I do now" and says nothing about "is this
// working", which is the question you want answered from the CLOSED card,
// without opening anything.
//
// So: one number per session, the last session against the average of the
// three before it. An average rather than a single session because one bad
// night - slept badly, trained late, ate nothing - would otherwise read as a
// decline. A +/-3% dead band on top of that, because measurement noise is not
// progress.
//
// The number per session depends on what the exercise is actually driven by:
//   holds        the longest hold in the session
//   loaded reps  best estimated 1RM in the session (Epley, as everywhere else)
//   bodyweight   the best single set
//   fallback     total volume, for anything the three above cannot read
// Getting this wrong is worse than not showing it: total reps on a weighted
// lift would call every load increase a decline, and total reps or seconds on
// bodyweight work called a 2-set session "-33%" against 3-set weeks when every
// set was as good as ever. The best set is independent of how many were done.
// ─────────────────────────────────────────────────────────────────────────

/** Anything inside this band either way is flat, not progress. */
const val TREND_DEAD_BAND = 3.0

/** History key. Name alone merges bodyweight and weighted into one useless line. */
fun trendKey(name: String, mode: LoadMode): String = norm(name) + "|" + mode.wire

private class SessionBucket(val date: String, val ts: Long) {
    var bestReps: Int = 0
    var bestSecs: Int = 0
    var best1rm: Double = 0.0
    var volume: Double = 0.0
}

private class TrendEntry {
    var timed: Boolean = false
    val byDate: LinkedHashMap<String, SessionBucket> = LinkedHashMap()
}

/**
 * "YYYY-MM-DD" to the same UTC midnight new Date("YYYY-MM-DD") produces in the
 * browser, via days-from-civil. Hand-rolled rather than java.time or
 * SimpleDateFormat so this file stays pure JVM with no desugaring and no
 * timezone lookup on a hot loop. Returns null on anything unparseable, which
 * is how the createdAt fallback gets its turn.
 */
private fun isoEpochMs(date: String): Long? {
    if (date.length < 10 || date[4] != '-' || date[7] != '-') return null
    val y = date.substring(0, 4).toIntOrNull() ?: return null
    val m = date.substring(5, 7).toIntOrNull() ?: return null
    val d = date.substring(8, 10).toIntOrNull() ?: return null
    if (m < 1 || m > 12 || d < 1 || d > 31) return null
    val shifted = if (m <= 2) y - 1 else y
    val era = (if (shifted >= 0) shifted else shifted - 399) / 400
    val yoe = shifted - era * 400                                       // 0..399
    val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1     // 0..365
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy                     // 0..146096
    return (era * 146097L + doe - 719468L) * 86_400_000L
}

private fun pickMetric(buckets: List<SessionBucket>, timed: Boolean): Pair<TrendMetric, List<Double>> {
    if (timed) return TrendMetric.HOLD to buckets.map { it.bestSecs.toDouble() }
    val rm = buckets.map { it.best1rm }
    if (rm.any { it > 0 }) return TrendMetric.EST1RM to rm
    val reps = buckets.map { it.bestReps.toDouble() }
    if (reps.any { it > 0 }) return TrendMetric.REPS to reps
    return TrendMetric.VOLUME to buckets.map { it.volume }
}

private fun trendFromBuckets(buckets: List<SessionBucket>, timed: Boolean): ExerciseTrend {
    val (metric, values) = pickMetric(buckets, timed)
    val last = values.lastOrNull() ?: 0.0
    val base = ExerciseTrend(
        direction = TrendDirection.NEW,
        deltaPct = 0.0,
        metric = metric,
        lastValue = round1(last),
        prevValue = 0.0,
        sessions = values.size,
        points = values.takeLast(6).map { round1(it) },
        lastDate = buckets.lastOrNull()?.date ?: "",
    )
    // One session is a baseline, not a direction. Saying "0%" there would be a
    // made-up number dressed as a measurement.
    if (values.size < 2) return base

    // Up to the 3 sessions before the last, and sometimes only 1 or 2 of them.
    val window = values.subList(maxOf(0, values.size - 4), values.size - 1)
    val prev = window.average()
    val deltaPct = round1(
        if (prev > 0) ((last - prev) / prev) * 100 else if (last > 0) 100.0 else 0.0
    )
    // Strictly greater / strictly less, so exactly +3% or -3% is FLAT. The dead
    // band exists to swallow noise, and a value sitting on the edge is noise.
    val direction = when {
        deltaPct > TREND_DEAD_BAND -> TrendDirection.UP
        deltaPct < -TREND_DEAD_BAND -> TrendDirection.DOWN
        else -> TrendDirection.FLAT
    }
    return base.copy(direction = direction, deltaPct = deltaPct, prevValue = round1(prev))
}

/**
 * Every exercise in the history, keyed `${norm(name)}|${mode}`, walked once.
 * Build it ONCE over the logs and thread the result down: a card doing its own
 * pass would re-walk the whole history per row.
 */
fun buildTrendIndex(logs: List<ActivityLog>): Map<String, ExerciseTrend> {
    val perKey = LinkedHashMap<String, TrendEntry>()

    // Sorted here, oldest first, rather than trusting what came back: the
    // server orders on `data->>createdAt`, a TEXT comparison of a stringified
    // epoch, and the oldest rows have no createdAt at all.
    val sorted = logs
        .filter { it.activityType == "Workout" }
        .sortedWith(compareBy<ActivityLog>({ it.date }, { it.createdAt }))

    sorted.forEach { log ->
        // JS `a || b || 0`, so a zero parse falls through to createdAt too.
        val ts = isoEpochMs(log.date)?.takeIf { it != 0L }
            ?: log.createdAt.takeIf { it != 0L }
            ?: 0L

        // Labelled explicitly: these two forEach loops are nested, and a bare
        // return@forEach inside the inner one is a continue on the SET while
        // reading like a continue on the exercise.
        logExercises(log).forEach exercise@{ ex ->
            val base = norm(ex.name)
            if (base.isEmpty()) return@exercise
            // Mode off the WEIGHT, never the flag - the flag was copied from the
            // plan and lies on any day a "weighted" move was run bodyweight.
            val key = base + "|" + loggedMode(ex).wire
            val entry = perKey.getOrPut(key) { TrendEntry() }
            // Sticky: one timed logging of an exercise makes the whole line a
            // hold, because a hold logged as reps would read as a rep count.
            if (ex.timed) entry.timed = true

            // Two logs on the same date (a session run twice, a quick log on
            // top of a session) are one data point, or the trend counts the
            // same day twice.
            val bucket = entry.byDate.getOrPut(log.date) { SessionBucket(log.date, ts) }

            ex.sets.forEach set@{ s ->
                if (!s.completed) return@set
                val reps = s.reps
                val weight = s.weight
                // Timed sets have always stored their seconds in `reps`; `secs`
                // is the explicit field newer sets also write, so read it first
                // and fall back.
                val explicit = s.secs
                val secs = if (explicit != null && explicit > 0) explicit else reps
                bucket.bestReps = maxOf(bucket.bestReps, reps)
                bucket.bestSecs = maxOf(bucket.bestSecs, secs)
                bucket.volume += reps * weight
                bucket.best1rm = maxOf(bucket.best1rm, epley(weight, reps))
            }
        }
    }

    val out = LinkedHashMap<String, ExerciseTrend>()
    perKey.forEach { (key, entry) ->
        val buckets = entry.byDate.values
            .sortedWith(compareBy<SessionBucket>({ it.ts }, { it.date }))
        out[key] = trendFromBuckets(buckets, entry.timed)
    }
    return out
}

/**
 * The trend for one exercise. `prefer` is the mode the card is showing, so the
 * chip swaps with the bodyweight/weighted toggle; when that mode has no history
 * the other one is used rather than showing nothing. With no preference the
 * most recently trained side wins, and a tie goes to weighted.
 */
fun lookupTrend(
    index: Map<String, ExerciseTrend>,
    name: String,
    prefer: LoadMode? = null,
): ExerciseTrend? {
    val base = norm(name)
    if (base.isEmpty()) return null
    val weighted = index[base + "|" + LoadMode.WEIGHTED.wire]
    val bodyweight = index[base + "|" + LoadMode.BODYWEIGHT.wire]
    // A machine line's "1RM" is Epley run on the stack number. Its percentages
    // are right on an evenly stepped stack, its value is not kilos.
    val machine = index[base + "|" + LoadMode.MACHINE.wire]
    if (prefer == LoadMode.MACHINE) return machine ?: weighted ?: bodyweight
    if (prefer == LoadMode.WEIGHTED) return weighted ?: machine ?: bodyweight
    if (prefer == LoadMode.BODYWEIGHT) return bodyweight ?: weighted ?: machine
    // Most recently trained wins. Plain string compare on YYYY-MM-DD, and the
    // list order breaks a tie: machine, then weighted, then bodyweight.
    return listOfNotNull(machine, weighted, bodyweight).maxByOrNull { it.lastDate }
}

/** Long form, for a tooltip: what the percentage is actually comparing. */
fun trendSummary(t: ExerciseTrend?): String {
    if (t == null) return "Nothing logged for this one yet"
    // The empty unit on a rep count is falsy in JS, so it becomes " reps" -
    // LEADING SPACE INCLUDED, because "12 reps" needs it and "92.5kg" must not.
    val u = if (t.metric.unit.isNotEmpty()) t.metric.unit else " reps"
    if (t.direction == TrendDirection.NEW) {
        return if (t.sessions == 1) {
            "First session logged (${kg(t.lastValue)}$u) - one more and the trend starts"
        } else "Nothing logged for this one yet"
    }
    val n = minOf(3, t.sessions - 1)
    return "${t.metric.label}: ${kg(t.lastValue)}$u last session against " +
        "${kg(t.prevValue)}$u, the average of the $n before it"
}

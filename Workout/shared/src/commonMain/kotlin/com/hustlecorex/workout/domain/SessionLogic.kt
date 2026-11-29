package com.hustlecorex.workout.domain

import com.hustlecorex.workout.platform.Calendar
import kotlin.math.max
import kotlin.math.min
import com.hustlecorex.workout.platform.System
import com.hustlecorex.workout.platform.format

/**
 * SESSION HISTORY: how a logged session reads back, and how a live one closes.
 *
 * Transcribed from the dashboard, not redesigned:
 *   - the pure helpers in client/src/pages/admin/workout/shared.tsx
 *   - the lastUsedMap block at the top of client/src/pages/admin/WorkoutView.tsx
 *   - SessionRunner.finish(), which builds the row that gets POSTed
 *
 * The one deliberate divergence is todayISO(), which is fixed here. It is
 * marked at the function.
 */

// ─── Load mode, read off the bar and never off the flag ───────────────────

/**
 * What mode an exercise was ACTUALLY run in.
 *
 * READ THE WEIGHT, NEVER `ex.weighted`. That flag was copied off the plan, so
 * a Dip programmed as weighted came back weighted = true even on days it was
 * done with nothing added. Trusting it filed a pile of bodyweight sets under
 * the weighted history and made "last time" quote a load that was never
 * lifted. The weight is the only thing that cannot be wrong.
 *
 * An exercise with no sets is BODYWEIGHT, which is what the empty `any` gives.
 *
 * MACHINE is the one mode the weight cannot tell apart (a 7 on the stack and
 * 7 kg look the same), so it is the one mode read off a flag. That flag is
 * written by finishSession from how each set was logged, not off the plan.
 */
fun loggedMode(ex: LoggedExercise): LoadMode = when {
    ex.machine == true -> LoadMode.MACHINE
    ex.sets.any { it.weight > 0 } -> LoadMode.WEIGHTED
    else -> LoadMode.BODYWEIGHT
}

/**
 * History written before the pull-up split logged heavy and bodyweight sets
 * under one name, so both were unreadable. Loaded sets are re-attributed to
 * WEIGHTED_PULL_UP ON READ, which lines old sessions up with the two-exercise
 * plan without rewriting a single stored row.
 *
 * The name comes from Program.kt rather than a literal here: the split only
 * works because the plan and the history agree on the same spelling, and two
 * copies of a string is how they stop agreeing.
 */
private fun splitPullUpHistory(list: List<LoggedExercise>): List<LoggedExercise> {
    val out = ArrayList<LoggedExercise>()
    list.forEach { ex ->
        // An assisted pull-up machine's numbers are not added load.
        if (norm(ex.name) != "pullup" || ex.machine == true) {
            out.add(ex)
            return@forEach
        }
        val sets = ex.sets
        val loaded = sets.filter { it.weight > 0 }
        if (loaded.isNotEmpty()) {
            out.add(ex.copy(name = WEIGHTED_PULL_UP, weighted = true, sets = loaded))
        }
        val bodyweight = sets.filter { !(it.weight > 0) }
        // The `loaded.isEmpty()` arm fires with an EMPTY set list when the
        // exercise had no sets at all. That is deliberate: dropping the row
        // would make a logged-but-empty pull-up vanish from the history
        // instead of showing up as a session with nothing in it.
        if (bodyweight.isNotEmpty() || loaded.isEmpty()) {
            out.add(ex.copy(weighted = false, sets = bodyweight))
        }
    }
    return out
}

/**
 * The exercises of a log, as the rest of the app must see them.
 *
 * THIS RUNS ON READ, NOT ON WRITE. Every history read re-derives the pull-up
 * split, so nothing stored ever has to be migrated and a row written by the
 * web app and a row written here read identically.
 *
 * The TS also folds legacy `preWorkout`/`postWorkout` arrays in here. The
 * Kotlin ActivityLog has no such fields, so there is nothing to fold.
 */
fun logExercises(log: ActivityLog): List<LoggedExercise> =
    // Aliases first, so a session logged under an exercise's old name lands in
    // the same bucket as the one it was renamed to. See Aliases.kt for which
    // two are folded and, more importantly, which are deliberately not.
    splitPullUpHistory(
        log.exercises.map { ex ->
            val current = aliasExerciseName(ex.name)
            if (current == ex.name) ex else ex.copy(name = current)
        },
    )

// ─── Dates and clocks ─────────────────────────────────────────────────────

/**
 * YYYY-MM-DD from an epoch, built from LOCAL date parts.
 *
 * The common format() is locale-free on purpose (ASCII digits always): an
 * Arabic-Indic locale would emit a date string nothing can parse or compare.
 * Android passed Locale.US for the same reason.
 */
fun isoOf(millis: Long): String {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    return "%04d-%02d-%02d".format(
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH),
    )
}

/**
 * Today as YYYY-MM-DD, local.
 *
 * DELIBERATE DIVERGENCE FROM THE TS. shared.tsx does
 * `new Date().toISOString().slice(0, 10)`, which is a latent UTC bug: east of
 * Greenwich, any local time before the UTC offset rolls the day BACK, so a
 * session trained at 08:00 in UTC+2 would be stamped with yesterday's date.
 * Every "last time" lookup, every streak and every week bucket then reads a
 * lie. This builds the string from local parts instead, and must stay that
 * way even if the TS is diffed against it.
 */
fun todayISO(): String = isoOf(System.currentTimeMillis())

/**
 * Today as a Monday-first DayKey.
 *
 * Calendar.DAY_OF_WEEK is Sunday-first but ONE-based (1 = Sunday), while the
 * Sunday-first index this domain passes around is zero-based, hence the -1.
 * Getting that wrong shifts every training day by one and is silent.
 */
fun todayDayKey(): DayKey {
    val cal = Calendar.getInstance()
    return DayKey.fromSundayFirst(cal.get(Calendar.DAY_OF_WEEK) - 1) ?: DayKey.MONDAY
}

/** m:ss. No hours rollover - see formatLongClock for anything that can run long. */
fun formatClock(totalSeconds: Int): String {
    val s = max(0, totalSeconds)
    val m = s / 60
    val ss = s % 60
    return "$m:${ss.toString().padStart(2, '0')}"
}

/**
 * Same clock with an hours segment, for anything that can legitimately pass an
 * hour. formatClock has no rollover, which is why a runaway session used to
 * render as "2912:14" instead of anything a human could read.
 */
fun formatLongClock(totalSeconds: Int): String {
    val s = max(0, totalSeconds)
    val h = s / 3600
    val m = (s % 3600) / 60
    val ss = s % 60
    if (h == 0) return "$m:${ss.toString().padStart(2, '0')}"
    return "$h:${m.toString().padStart(2, '0')}:${ss.toString().padStart(2, '0')}"
}

// ─── "Last time" lookup ───────────────────────────────────────────────────

/**
 * History is keyed by exercise AND load mode. A Muscle-Up done bodyweight and
 * a Muscle-Up done with 10kg hanging off you are two different lifts, and
 * mixing their numbers made "last time" a lie in exactly the place the toggle
 * now lets you switch.
 */
private fun histKey(name: String, mode: LoadMode): String = norm(name) + "|" + mode.wire

/**
 * Completed sets as reference numbers.
 *
 * The TS filters `s.completed !== false`, which keeps a set whose flag was
 * never written. LoggedSet.completed here is a non-null Boolean defaulting to
 * true, so there is no third state and a plain read is equivalent.
 *
 * rpe stays null rather than 0 when it was never logged, so the engine can
 * tell "not recorded" from "an easy set".
 */
private fun doneSets(ex: LoggedExercise): List<PrevSet> =
    ex.sets
        .filter { it.completed }
        .map { PrevSet(reps = it.reps, weight = it.weight, rpe = it.rpe, tempo = it.tempo, band = it.band, out = it.out == true) }

/**
 * Sessions that were a BAD DAY rather than a stall: three or more lifts went
 * backwards together (set 1 two or more reps down at the same load, or the
 * load came down with no more reps). Bad sleep, illness or a hard week shows
 * up across the board at once, a real stall shows up in one lift. The rule
 * never reads a bad day as a miss, and repeats rather than progresses after
 * one. Returns log ids.
 */
fun fatiguedLogIds(logs: List<ActivityLog>): Set<String> {
    val out = HashSet<String>()
    val prev = HashMap<String, Pair<Double, Int>>()
    logs
        .filter { it.activityType == "Workout" && norm(it.workoutName) !in ROUTINE_TITLES }
        .sortedWith(compareBy<ActivityLog>({ it.date }, { it.createdAt }))
        .forEach { log ->
            var drops = 0
            logExercises(log).forEach ex@{ ex ->
                if (ex.timed) return@ex
                val done = ex.sets.filter { it.completed && it.reps in 1..60 }
                if (done.isEmpty()) return@ex
                val work = done.maxOf { it.weight }
                val first = done.first { it.weight == work }.reps
                val k = norm(ex.name) + "|" + loggedMode(ex).wire
                val p = prev[k]
                if (p != null) {
                    val (pKg, pFirst) = p
                    if ((work == pKg && first <= pFirst - 2) || (work < pKg && first <= pFirst)) drops++
                }
                prev[k] = work to first
            }
            if (drops >= 3) out.add(log.id)
        }
    return out
}

/** The reference block for one exercise in one mode. */
data class LastUsed(
    /** Per set INDEX, from the newest matching session. */
    val sets: List<PrevSet>,
    /** The session before that one, used by the deload rule. */
    val sets2: List<PrevSet> = emptyList(),
    val date: String? = null,
    /** False when this came from the name-only fallback, not the same weekday. */
    val sameSession: Boolean = false,
    /**
     * Up to HISTORY_SESSIONS sessions, NEWEST FIRST, `sets` being the head.
     * The stall rule needs a third session that sets/sets2 cannot carry.
     */
    val sessions: List<List<PrevSet>> = listOf(sets),
    /** Lines up with `sessions`: true where that session was a bad day across the board. */
    val fatigued: List<Boolean> = List(sessions.size) { false },
)

/**
 * "Last time" per `${norm(name)}|${mode}`.
 *
 * "Last time" has to mean the same weekly training or the number is a lie:
 * Saturday's Dip is a rep-out, Friday's Dip is heavy, and keying on the name
 * alone showed Friday's load on Saturday. So the PRIMARY pass only walks logs
 * from the SAME dayKey, and today's own repeat of the session is skipped
 * because that is not last week either. When a day has no history yet (a new
 * exercise, or the first weeks of a phase) the FALLBACK pass supplies the
 * name-only answer, flagged sameSession = false so the runner can show it as
 * the weaker reference it is.
 *
 * Phase is deliberately NOT part of the match: the same dayKey exists in both
 * phases, and requiring it would blank the reference for the first weeks after
 * every phase flip, which is exactly when it matters most.
 */
fun buildLastUsedMap(
    logs: List<ActivityLog>,
    wantedDayKey: DayKey,
    /**
     * When set, "the same weekly training" means a log with this TITLE rather
     * than this weekday. v10 moved Lower from Monday to Friday, and matching on
     * the weekday would have compared Friday's squat to nothing and Monday's
     * dips to an old leg day. The title follows the session wherever it sits.
     */
    wantedTitle: String? = null,
    /**
     * norm()ed names that skip the same-session pass and use the name-only
     * history: moves that sit on more than one day with the same job, like the
     * Monday and Saturday weighted dip, so they share one load.
     */
    sharedNames: Set<String> = emptySet(),
    /** Log ids of bad-day sessions (fatiguedLogIds). Carried through so the rule can skip them. */
    fatiguedIds: Set<String> = emptySet(),
): Map<String, LastUsed> {
    // DESCENDING by createdAt ONLY, with no date tie-break. detectPRs sorts by
    // date first and createdAt second. That asymmetry is deliberate and is
    // transcribed from the two call sites as they stand - PRs need a stable
    // chronological walk to know what each break beat, this only needs "most
    // recently written wins". Do not harmonise them.
    val sorted = logs.sortedByDescending { it.createdAt }
    val today = todayISO()

    val primary = LinkedHashMap<String, LastUsed>()
    val seen = HashMap<String, Int>()
    val dates = HashMap<String, MutableList<String>>()
    sorted.forEach { log ->
        val sameSession = if (wantedTitle != null) norm(log.workoutName) == norm(wantedTitle)
        else log.dayKey == wantedDayKey.wire
        if (log.activityType != "Workout" || !sameSession || log.date == today) {
            return@forEach
        }
        logExercises(log).forEach inner@{ ex ->
            if (norm(ex.name) in sharedNames) return@inner
            val k = histKey(ex.name, loggedMode(ex))
            val n = seen[k] ?: 0
            // HISTORY_SESSIONS runs of this training: the newest is the
            // reference, the next is what the deload rule compares to, the
            // third is what tells a stall from a bad day.
            if (n >= HISTORY_SESSIONS) return@inner
            val done = doneSets(ex)
            // An exercise with nothing completed does NOT burn a slot, so a
            // skipped week cannot push a real session out of the window.
            if (done.isEmpty()) return@inner
            // The SAME date twice is one session saved twice (the finish race
            // wrote some sessions three times). Counting it again would make a
            // duplicate look like two weeks without progress.
            if (dates[k]?.contains(log.date) == true) return@inner
            seen[k] = n + 1
            val bad = log.id in fatiguedIds
            if (n == 0) {
                primary[k] = LastUsed(sets = done, date = log.date, sameSession = true, fatigued = listOf(bad))
                dates[k] = mutableListOf(log.date)
            } else {
                val cur = primary.getValue(k)
                primary[k] = cur.copy(
                    sets2 = if (n == 1) done else cur.sets2,
                    sessions = cur.sessions + listOf(done),
                    fatigued = cur.fatigued + bad,
                )
                dates.getValue(k).add(log.date)
            }
        }
    }

    val fallback = LinkedHashMap<String, LastUsed>()
    val fallbackDates = HashMap<String, MutableList<String>>()
    sorted.forEach { log ->
        // No dayKey filter and no today filter here - this arm exists precisely
        // for the case where the same-weekday history is empty.
        logExercises(log).forEach inner@{ ex ->
            val k = histKey(ex.name, loggedMode(ex))
            val done = doneSets(ex)
            if (done.isEmpty()) return@inner
            val have = fallback[k]
            val bad = log.id in fatiguedIds
            if (have == null) {
                fallback[k] = LastUsed(sets = done, date = log.date, sameSession = false, fatigued = listOf(bad))
                fallbackDates[k] = mutableListOf(log.date)
                return@inner
            }
            val ds = fallbackDates.getValue(k)
            if (have.sessions.size >= HISTORY_SESSIONS || log.date in ds) return@inner
            fallback[k] = have.copy(
                sets2 = if (have.sessions.size == 1) done else have.sets2,
                sessions = have.sessions + listOf(done),
                fatigued = have.fatigued + bad,
            )
            ds.add(log.date)
        }
    }

    // Fallback first, then primary on top: primary WINS per key. LinkedHashMap
    // keeps the fallback ordering for keys present in both, which is what the
    // TS spread `{ ...fallback, ...primary }` does.
    val out = LinkedHashMap<String, LastUsed>(fallback)
    out.putAll(primary)
    return out
}

// ─── Switching an exercise between bodyweight and weighted ────────────────

/**
 * Move an exercise to the other load mode: re-open every UNLOGGED set on that
 * mode's suggestion.
 *
 * DONE SETS ARE NEVER TOUCHED. They really did happen that way, and rewriting
 * them to match the new mode would invent numbers that were never lifted.
 *
 * With no suggestion at that index there is nothing to re-open, so only the
 * weight is zeroed: always on bodyweight, and between kg and a machine number,
 * because 40 kg is not number 40 on the stack. Going from bodyweight to a load
 * leaves the field alone rather than guessing one.
 *
 * The TS also copies ref.prevSets/prevSets2/prevDate/prevSameSession/
 * suggestions onto mirrored top-level fields. SessionExercise here derives
 * `ref` from `mode`, so flipping `weighted` IS the byMode swap and there is
 * nothing to mirror.
 */
fun applyMode(ex: SessionExercise, mode: LoadMode): SessionExercise {
    val ref = ex.byMode[mode]
    val from = ex.mode
    val sets = ex.sets.mapIndexed { i, s ->
        if (s.done) return@mapIndexed s
        val sug = ref?.suggestions?.getOrNull(i)
        if (sug == null) {
            if (mode == LoadMode.BODYWEIGHT || from != LoadMode.BODYWEIGHT) s.copy(weight = 0.0) else s
        } else {
            s.copy(
                reps = sug.reps,
                weight = if (mode == LoadMode.BODYWEIGHT) 0.0 else sug.weight,
                out = sug.repOut,
            )
        }
    }
    return ex.copy(weighted = mode == LoadMode.WEIGHTED, machine = mode == LoadMode.MACHINE, sets = sets)
}

// ─── Closing a session ────────────────────────────────────────────────────

/**
 * Hard ceiling on how long one session can possibly have taken. Nothing in the
 * program runs past 90 minutes, so anything longer is a session that was left
 * open - a phone put down, an app restored days later - not training that
 * happened. Lives here so the runner and the rehydrate cannot drift apart.
 */
// v12: 120, not 90. A v12 lifting day runs 65-75 minutes on paper and longer
// with real rests, and a 90 minute cap closed a live session mid-workout.
const val MAX_SESSION_MINUTES: Int = 120
const val MAX_SESSION_MS: Long = 7_200_000L

/**
 * Turn a live session into the row that gets logged.
 *
 * Returns NULL when nothing was completed. The caller shows a discard confirm
 * rather than writing an empty workout into the history.
 */
fun finishSession(session: ActiveSession, nowMs: Long, newId: () -> String): ActivityLog? {
    val exercises = ArrayList<LoggedExercise>()
    session.exercises.forEach { ex ->
        val done = ex.sets
            .filter { it.done }
            .map { s ->
                LoggedSet(
                    reps = s.reps,
                    weight = s.weight,
                    completed = true,
                    // Each of these is written only when it was actually
                    // recorded, so a set logged the fast way stays exactly the
                    // shape it has always been.
                    rpe = s.rpe,
                    // `reps` HOLDS SECONDS on a timed move, and `secs` is the
                    // newer explicit field. Falling back to reps is what makes
                    // an old Dead Hang and a new one read the same.
                    secs = if (ex.timed) (s.secs ?: s.reps) else null,
                    tempo = s.tempo?.takeIf { it.isNotBlank() },
                    note = s.note?.takeIf { it.isNotBlank() },
                    // Only a bodyweight set carries a band. Written when one was used.
                    band = if (s.weight > 0 || s.machine) null else s.band?.takeIf { it.isNotBlank() },
                    // v32: the rep-out set, so next time knows it measured the limit.
                    out = if (s.out && !ex.timed) true else null,
                )
            }
        if (done.isEmpty()) return@forEach

        // An exercise whose mode was switched part-way through has two (or
        // three) kinds of set in it, and folding them into one row would poison
        // next week's reference for all of them. So each kind is written out as
        // its own entry, the same way the pull-up split works on read. Machine
        // sets go by how they were logged, the others by the weight.
        val onMachine = ex.sets.filter { it.done }.map { it.machine }
        val machine = done.filterIndexed { i, _ -> onMachine[i] }
        val loaded = done.filterIndexed { i, s -> !onMachine[i] && s.weight > 0 }
        val bodyweight = done.filterIndexed { i, s -> !onMachine[i] && !(s.weight > 0) }
        if (machine.isNotEmpty()) {
            exercises.add(LoggedExercise(name = ex.name, timed = ex.timed, weighted = false, sets = machine, machine = true))
        }
        if (loaded.isNotEmpty() && bodyweight.isNotEmpty()) {
            exercises.add(LoggedExercise(name = ex.name, timed = ex.timed, weighted = true, sets = loaded))
            exercises.add(LoggedExercise(name = ex.name, timed = ex.timed, weighted = false, sets = bodyweight))
        } else if (loaded.isNotEmpty() || bodyweight.isNotEmpty()) {
            exercises.add(
                LoggedExercise(
                    name = ex.name,
                    timed = ex.timed,
                    weighted = loaded.isNotEmpty(),
                    sets = loaded.ifEmpty { bodyweight },
                )
            )
        }
    }
    if (exercises.isEmpty()) return null

    val duration = min(
        MAX_SESSION_MINUTES,
        max(1, jsRound((nowMs - session.startedAt) / 60000.0).toInt()),
    )

    return ActivityLog(
        id = newId(),
        // The day the session is FOR. A caught-up session sets this to a past
        // date, and filing it under today would move a workout in the history.
        date = session.date ?: todayISO(),
        createdAt = nowMs,
        activityType = "Workout",
        workoutName = session.title,
        phase = session.phase.wire,
        dayKey = session.dayKey.wire,
        duration = duration,
        exercises = exercises,
        weekInPhase = session.weekInPhase,
        totalInPhase = session.totalInPhase,
        weekInCycle = session.weekInCycle,
        cycleNumber = session.cycleNumber,
    )
}

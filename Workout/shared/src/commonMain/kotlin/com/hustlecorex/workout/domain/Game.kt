package com.hustlecorex.workout.domain

import com.hustlecorex.workout.platform.Calendar
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import com.hustlecorex.workout.platform.format

/**
 * THE GAME: XP, levels, ranks, streaks, freezes, badges.
 *
 * DERIVED, NEVER STORED. Like the trends and the records, every number here is
 * a pure function of the history: the workout logs, the ticks, the weigh-ins.
 * That buys three things a stored score could not:
 *   - Catching up a missed day (logging it against its own date from Home)
 *     takes the penalty back, because the day is no longer missed.
 *   - Deleting a duplicate session takes its XP back.
 *   - Changing a number below re-scores the whole history the same way.
 *
 * The one stored input is `epoch`: the day the game started. Everything done
 * before it still EARNS (the history is real work), but nothing before it can
 * COST, because nobody was keeping score then.
 *
 * THE RULES, in plain words:
 *   - Every planned item done earns XP. A finished workout earns most.
 *   - Every planned item missed costs XP, once the day is over. Missing days
 *     in a row costs more: x1, then x1.5, then x2.
 *   - A day with everything done keeps the streak going and earns a bonus.
 *     The streak multiplies everything earned, up to +50% at 25 days.
 *   - A day not finished breaks the streak, unless a freeze covers it. A
 *     perfect week (all 7 days done) earns a freeze, holding at most 2.
 *   - XP sets the level, the level sets the rank. XP can fall, so a rank can
 *     be lost. The peak is remembered, so the screen can say what was lost.
 *
 * Why this shape (see the plan notes for sources): streaks with a safety net
 * (freezes) keep people training far better than streaks without one, which
 * mostly make people quit after the first break. Losses are felt about twice
 * as hard as equal gains, so a missed session costs less than a done one
 * earns and still stings.
 */

// ─── Inputs ───────────────────────────────────────────────────────────────

/** A ticked item on a date. */
data class GameTick(val date: String, val refId: String, val kind: String, val title: String)

/** One recurring item from the week tracker. `weekday` is SUNDAY-first, 0 = Sunday. */
data class GameItem(val refId: String, val weekday: Int, val kind: String, val title: String)

data class GameInput(
    val logs: List<ActivityLog>,
    val ticks: List<GameTick>,
    val weights: Map<String, Double>,
    val photoMonths: Set<String>,
    val items: List<GameItem>,
    /** Lifting days of the plan: day -> session title. */
    val liftDays: Map<DayKey, String>,
    val prs: List<PRRecord>,
    val ropeSkillsMastered: Int,
    /** YYYY-MM-DD. Penalties and streaks only count from here. */
    val epoch: String,
    val today: String,
    /** v33: extras moved to another day, moveKey(refId, planned date) -> new date. See Moves.kt. */
    val moves: Map<String, String> = emptyMap(),
)

// ─── Numbers ──────────────────────────────────────────────────────────────

/** XP for a finished lifting session: a base plus a little per set, so a full session beats a short one. */
const val XP_WORKOUT_BASE = 100
const val XP_PER_SET = 3
private const val XP_SET_CAP = 40
const val XP_WEIGH_IN = 10
const val XP_PHOTOS = 60
/**
 * Per EXERCISE that set a record that day, not per record: one heavy set
 * breaks the weight, rep, 1RM and volume records at once, and paying each of
 * those made a session's records worth more than the session.
 */
const val XP_PR = 20
private const val XP_PR_DAY_CAP = 100
const val XP_DAY_DONE = 40
const val XP_PERFECT_WEEK = 250

/** What a missed item costs, as a share of what it would have earned. */
private const val MISS_SHARE = 0.8

/** +2% per streak day, capped at +50%. */
private const val STREAK_STEP = 0.02
private const val STREAK_CAP_DAYS = 25

const val MAX_FREEZES = 2
private const val START_FREEZES = 1

/** Item value by tracker kind. */
fun itemXp(kind: String): Int = when (kind) {
    "lift" -> XP_WORKOUT_BASE
    "run" -> 40
    "boxing" -> 35
    "neck" -> 30
    "mobility" -> 25
    "posture" -> 10
    "rope" -> 25
    "skill" -> 25
    "sauna" -> 15
    "weigh" -> XP_WEIGH_IN
    else -> 20
}

/** XP needed to REACH a level. Level 1 is 0. Roughly a week a level early on, a month later. */
fun xpForLevel(level: Int): Int =
    if (level <= 1) 0 else (150.0 * (level - 1).toDouble().pow(1.8)).roundToInt()

fun levelForXp(xp: Int): Int {
    var l = 1
    while (xpForLevel(l + 1) <= xp) l++
    return l
}

enum class Rank(val title: String, val minLevel: Int, val hex: Long, val hex2: Long) {
    ROOKIE("Rookie", 1, 0xFF8B919A, 0xFF5B616B),
    IRON("Iron", 5, 0xFFB8C0CC, 0xFF6C7584),
    BRONZE("Bronze", 10, 0xFFE0A06A, 0xFF9A5A2E),
    SILVER("Silver", 15, 0xFFE6ECF2, 0xFF98A3B0),
    GOLD("Gold", 20, 0xFFFFD45A, 0xFFC08A12),
    PLATINUM("Platinum", 25, 0xFF8EF0E2, 0xFF2E9C8E),
    DIAMOND("Diamond", 30, 0xFF8FC2FF, 0xFF4A62F0),
    ELITE("Elite", 35, 0xFFD39BFF, 0xFF7B3FE0),
    LEGEND("Legend", 40, 0xFFE6FF96, 0xFFFF4F8B);

    companion object {
        fun forLevel(level: Int): Rank = entries.last { level >= it.minLevel }
    }
}

// ─── Outputs ──────────────────────────────────────────────────────────────

enum class XpKind { GAIN, LOSS, BONUS }

data class XpEvent(val date: String, val amount: Int, val label: String, val kind: XpKind)

/** One day as the game sees it. */
data class GameDay(
    val date: String,
    val planned: Int,
    val done: Int,
    /** Planned items not done, by title. */
    val missed: List<String>,
    val complete: Boolean,
    /** True when the streak was saved by a freeze on this day. */
    val frozen: Boolean,
)

enum class Standing(val label: String, val hex: Long) {
    LOCKED_IN("Locked in", 0xFFD2F65A),
    ON_TRACK("On track", 0xFF3FE0D0),
    SLIPPING("Slipping", 0xFFFFB547),
    FALLING_OFF("Falling off", 0xFFFF5C6C),
    NEW("Just started", 0xFF8B919A),
}

data class BadgeState(
    val def: BadgeDef,
    val value: Double,
    val unlocked: Boolean,
) {
    val fraction: Float get() = if (def.target <= 0) 1f else (value / def.target).toFloat().coerceIn(0f, 1f)
}

data class GameState(
    val xp: Int,
    val level: Int,
    val rank: Rank,
    /** XP inside the current level, and the size of the level. */
    val levelXp: Int,
    val levelSpan: Int,
    val peakLevel: Int,
    val streak: Int,
    val bestStreak: Int,
    val freezes: Int,
    val perfectWeeks: Int,
    /** Newest first. */
    val events: List<XpEvent>,
    val days: Map<String, GameDay>,
    val todayEarned: Int,
    /** What today's unfinished items will cost if the day ends like this. */
    val todayAtStake: Int,
    val standing: Standing,
    /** Share of planned items done over the last 7 finished days, or null with none. */
    val weekRate: Double?,
    val badges: List<BadgeState>,
    val multiplier: Double,
) {
    val demoted: Boolean get() = level < peakLevel
    val peakRank: Rank get() = Rank.forLevel(peakLevel)
    val xpToNext: Int get() = levelSpan - levelXp
}

// ─── Dates ────────────────────────────────────────────────────────────────

internal fun calOfIso(iso: String): Calendar? {
    if (iso.length < 10 || iso[4] != '-' || iso[7] != '-') return null
    val y = iso.substring(0, 4).toIntOrNull() ?: return null
    val m = iso.substring(5, 7).toIntOrNull() ?: return null
    val d = iso.substring(8, 10).toIntOrNull() ?: return null
    val c = Calendar.getInstance()
    c.clear()
    c.set(y, m - 1, d, 12, 0, 0)
    return c
}

private fun isoOfCal(c: Calendar): String = "%04d-%02d-%02d".format(
    c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
)

/** The date n days after iso (negative goes back). Calendar arithmetic, so DST cannot skip a day. */
fun addDaysIso(iso: String, n: Int): String {
    val c = calOfIso(iso) ?: return iso
    c.add(Calendar.DAY_OF_MONTH, n)
    return isoOfCal(c)
}

/** Monday-first DayKey of a local ISO date. */
fun dayKeyOfIso(iso: String): DayKey {
    val c = calOfIso(iso) ?: return DayKey.MONDAY
    return DayKey.fromSundayFirst(c.get(Calendar.DAY_OF_WEEK) - 1) ?: DayKey.MONDAY
}

/** The Monday on or before iso. */
fun mondayOfIso(iso: String): String {
    val k = dayKeyOfIso(iso)
    return addDaysIso(iso, -DayKey.ORDER.indexOf(k))
}

// ─── The engine ───────────────────────────────────────────────────────────

/** The refId a lifting day is ticked under by hand. */
fun liftRefOf(key: DayKey): String = "lift:" + key.wire

/** Is this log a lifting session (not a neck or mobility routine)? */
fun isLiftLog(l: ActivityLog): Boolean =
    l.activityType == "Workout" && norm(l.workoutName) !in ROUTINE_TITLES

/** Planned items for one date, as (refId, kind, title). The weigh-in is every day. */
private fun plannedOn(input: GameInput, date: String): List<Triple<String, String, String>> {
    val key = dayKeyOfIso(date)
    val out = ArrayList<Triple<String, String, String>>()
    out.add(Triple("weigh", "weigh", "Weigh in"))
    input.liftDays[key]?.let { out.add(Triple(liftRefOf(key), "lift", it)) }
    // v33: a moved extra counts on the day it was moved to, not its planned day.
    extrasOn(date, input.items, input.moves, { it.refId }, { it.weekday })
        .forEach { out.add(Triple(it.item.refId, it.item.kind, it.item.title)) }
    return out
}

fun computeGame(input: GameInput): GameState {
    val today = input.today
    val liftLogs = input.logs.filter { isLiftLog(it) }
    val logsByDate = liftLogs.groupBy { it.date }
    val ticksByDate = input.ticks.groupBy { it.date }

    // Where the history starts: the earliest thing that happened, or the epoch.
    val starts = listOfNotNull(
        liftLogs.minOfOrNull { it.date },
        input.ticks.minOfOrNull { it.date },
        input.weights.keys.minOrNull(),
        input.epoch,
    ).filter { it.length >= 10 && it <= today }
    val start = starts.minOrNull() ?: today

    val events = ArrayList<XpEvent>()
    val days = LinkedHashMap<String, GameDay>()
    var xp = 0
    var peakLevel = 1
    var streak = 0
    var bestStreak = 0
    var freezes = START_FREEZES
    var perfectWeeks = 0
    var missRun = 0
    var weekAllDone = true
    var todayEarned = 0
    var todayAtStake = 0

    fun mult(): Double = 1.0 + STREAK_STEP * min(streak, STREAK_CAP_DAYS)
    fun add(date: String, amount: Int, label: String, kind: XpKind) {
        if (amount == 0) return
        val before = xp
        xp = maxOf(0, xp + amount)
        val real = xp - before
        events.add(XpEvent(date, if (kind == XpKind.LOSS) amount else real, label, kind))
        if (date == today && kind != XpKind.LOSS) todayEarned += real
        peakLevel = maxOf(peakLevel, levelForXp(xp))
    }

    // PRs and photo months are dated on their own and earn on that date.
    val prByDate = input.prs.filter { it.previousValue != null }.groupBy { it.date }
    val photoDates = input.photoMonths.map { "$it-01" }.toSet()

    var date = start
    var guard = 0
    while (date <= today && guard < 4000) {
        guard++
        val scored = date >= input.epoch
        val isToday = date == today
        val m = mult()
        val key = dayKeyOfIso(date)

        // ── Earned ──────────────────────────────────────────────────────
        val dayLogs = logsByDate[date].orEmpty()
        val seenSessions = HashSet<String>()
        dayLogs.sortedBy { it.createdAt }.forEach { l ->
            // The same session saved twice is one session.
            if (!seenSessions.add(norm(l.workoutName))) return@forEach
            val sets = l.exercises.sumOf { e -> e.sets.count { it.completed } }
            val gain = ((XP_WORKOUT_BASE + XP_PER_SET * minOf(sets, XP_SET_CAP)) * m).roundToInt()
            add(date, gain, l.workoutName, XpKind.GAIN)
        }
        val dayTicks = ticksByDate[date].orEmpty().distinctBy { it.refId }
        dayTicks.forEach { t ->
            // A lifting day ticked by hand only earns when no session was logged
            // for it, or the same workout would pay twice.
            if (t.refId.startsWith("lift:")) {
                val title = input.liftDays[DayKey.from(t.refId.removePrefix("lift:"))]
                val logged = dayLogs.any { norm(it.workoutName) == norm(title ?: "") || it.dayKey == t.refId.removePrefix("lift:") }
                if (logged) return@forEach
                add(date, (XP_WORKOUT_BASE * m).roundToInt(), t.title, XpKind.GAIN)
            } else {
                add(date, (itemXp(t.kind) * m).roundToInt(), t.title, XpKind.GAIN)
            }
        }
        if (input.weights[date] != null) add(date, (XP_WEIGH_IN * m).roundToInt(), "Weigh-in", XpKind.GAIN)
        if (date in photoDates) add(date, XP_PHOTOS, "Progress photos", XpKind.GAIN)
        prByDate[date]?.let { list ->
            val n = list.map { it.exercise }.distinct().size
            add(date, minOf(XP_PR * n, XP_PR_DAY_CAP), if (n == 1) "Record on 1 lift" else "Records on $n lifts", XpKind.BONUS)
        }

        // ── The plan for the day ────────────────────────────────────────
        if (scored) {
            if (key == DayKey.MONDAY) weekAllDone = true
            val planned = plannedOn(input, date)
            val tickRefs = dayTicks.map { it.refId }.toSet()
            val doneFlags = planned.map { (ref, kind, title) ->
                when (kind) {
                    "weigh" -> input.weights[date] != null
                    "lift" -> tickRefs.contains(ref) || dayLogs.any {
                        norm(it.workoutName) == norm(title) || it.dayKey == key.wire
                    }
                    else -> tickRefs.contains(ref)
                }
            }
            val missed = planned.filterIndexed { i, _ -> !doneFlags[i] }
            val complete = missed.isEmpty()
            var frozen = false

            if (isToday) {
                if (complete) {
                    add(date, XP_DAY_DONE, "Day complete", XpKind.BONUS)
                    streak++
                    bestStreak = maxOf(bestStreak, streak)
                }
                val escalation = 1.0 + 0.5 * min(missRun, 2)
                todayAtStake = missed.sumOf { (itemXp(it.second) * MISS_SHARE * escalation).roundToInt() }
            } else {
                if (complete) {
                    add(date, XP_DAY_DONE, "Day complete", XpKind.BONUS)
                    streak++
                    bestStreak = maxOf(bestStreak, streak)
                    missRun = 0
                } else {
                    weekAllDone = false
                    val escalation = 1.0 + 0.5 * min(missRun, 2)
                    missed.forEach { (_, kind, title) ->
                        add(date, -(itemXp(kind) * MISS_SHARE * escalation).roundToInt(), "Missed: $title", XpKind.LOSS)
                    }
                    missRun++
                    if (freezes > 0) {
                        freezes--
                        frozen = true
                    } else {
                        if (streak > 0) events.add(XpEvent(date, 0, "Streak of $streak lost", XpKind.LOSS))
                        streak = 0
                    }
                }
                // Sunday closes a week. Only a week that started inside the game counts.
                if (key == DayKey.SUNDAY) {
                    val monday = addDaysIso(date, -6)
                    if (weekAllDone && monday >= input.epoch) {
                        perfectWeeks++
                        add(date, XP_PERFECT_WEEK, "Perfect week", XpKind.BONUS)
                        if (freezes < MAX_FREEZES) freezes++
                    }
                }
            }
            days[date] = GameDay(
                date = date,
                planned = planned.size,
                done = planned.size - missed.size,
                missed = missed.map { it.third },
                complete = complete,
                frozen = frozen,
            )
        }
        date = addDaysIso(date, 1)
    }

    val level = levelForXp(xp)
    val lo = xpForLevel(level)
    val hi = xpForLevel(level + 1)

    // Standing: the last 7 finished, scored days.
    val recent = (1..7).map { addDaysIso(today, -it) }.mapNotNull { days[it] }
    val planned7 = recent.sumOf { it.planned }
    val done7 = recent.sumOf { it.done }
    val rate = if (planned7 == 0) null else done7.toDouble() / planned7
    val standing = when {
        rate == null -> Standing.NEW
        rate >= 0.9 -> Standing.LOCKED_IN
        rate >= 0.7 -> Standing.ON_TRACK
        rate >= 0.4 -> Standing.SLIPPING
        else -> Standing.FALLING_OFF
    }

    val stats = gameStats(input, bestStreak, perfectWeeks)
    val badges = BADGES.map { b ->
        val v = b.value(stats)
        BadgeState(b, v, v >= b.target)
    }

    return GameState(
        xp = xp,
        level = level,
        rank = Rank.forLevel(level),
        levelXp = xp - lo,
        levelSpan = hi - lo,
        peakLevel = maxOf(peakLevel, level),
        streak = streak,
        bestStreak = bestStreak,
        freezes = freezes,
        perfectWeeks = perfectWeeks,
        events = events.asReversed().filter { it.amount != 0 || it.kind == XpKind.LOSS }.take(60),
        days = days,
        todayEarned = todayEarned,
        todayAtStake = todayAtStake,
        standing = standing,
        weekRate = rate,
        badges = badges,
        multiplier = 1.0 + STREAK_STEP * min(streak, STREAK_CAP_DAYS),
    )
}

// ─── Badges ───────────────────────────────────────────────────────────────

enum class BadgeGroup(val label: String) {
    CONSISTENCY("Consistency"),
    STRENGTH("Strength"),
    SKILL("Skills"),
    ENGINE("Engine"),
    BODY("Body"),
}

/** Everything a badge can be measured against, computed once. */
data class GameStats(
    val workouts: Int,
    val bestStreak: Int,
    val perfectWeeks: Int,
    val weighIns: Int,
    val photoMonths: Int,
    val records: Int,
    val tonnage: Double,
    /** Best added kg at 1+ rep, by norm(name). */
    val bestKg: Map<String, Double>,
    /** Best reps in one set at bodyweight, by norm(name). */
    val bestReps: Map<String, Int>,
    /** Best seconds on a hold, by norm(name). */
    val bestSecs: Map<String, Int>,
    val ticksByKind: Map<String, Int>,
    val sprints: Int,
    val ropeSkills: Int,
)

data class BadgeDef(
    val id: String,
    val title: String,
    val description: String,
    val group: BadgeGroup,
    /** 1 common .. 4 legendary. Drives the colour. */
    val tier: Int,
    val target: Double,
    val unit: String,
    val value: (GameStats) -> Double,
)

fun gameStats(input: GameInput, bestStreak: Int, perfectWeeks: Int): GameStats {
    val lifts = input.logs.filter { it.activityType == "Workout" }
    val sessions = lifts.filter { isLiftLog(it) }.map { it.date + "|" + norm(it.workoutName) }.toSet().size
    val bestKg = HashMap<String, Double>()
    val bestReps = HashMap<String, Int>()
    val bestSecs = HashMap<String, Int>()
    var tonnage = 0.0
    lifts.forEach { l ->
        logExercises(l).forEach { ex ->
            // A machine number is not kilos: no tonnage, no kilo badges.
            if (ex.machine == true) return@forEach
            val k = norm(ex.name)
            ex.sets.filter { it.completed }.forEach { s ->
                if (ex.timed) {
                    val secs = s.secs?.takeIf { it > 0 } ?: s.reps
                    bestSecs[k] = maxOf(bestSecs[k] ?: 0, secs)
                    return@forEach
                }
                if (s.reps <= 0 || s.reps > 100) return@forEach
                val body = if (isLoadedBodyweight(ex.name)) BodyMass.kg else 0.0
                tonnage += (s.weight + body) * s.reps
                if (s.weight > 0) bestKg[k] = maxOf(bestKg[k] ?: 0.0, s.weight)
                else bestReps[k] = maxOf(bestReps[k] ?: 0, s.reps)
            }
        }
    }
    val byKind = input.ticks.groupBy { it.kind }.mapValues { it.value.size }
    val sprints = input.ticks.count {
        it.title.contains("sprint", ignoreCase = true) || it.title.contains("1 km", ignoreCase = true)
    }
    return GameStats(
        workouts = sessions,
        bestStreak = bestStreak,
        perfectWeeks = perfectWeeks,
        weighIns = input.weights.size,
        photoMonths = input.photoMonths.size,
        records = input.prs.count { it.previousValue != null },
        tonnage = tonnage,
        bestKg = bestKg,
        bestReps = bestReps,
        bestSecs = bestSecs,
        ticksByKind = byKind,
        sprints = sprints,
        ropeSkills = input.ropeSkillsMastered,
    )
}

private fun kgOf(s: GameStats, vararg names: String): Double = names.maxOf { s.bestKg[it] ?: 0.0 }
private fun repsOf(s: GameStats, vararg names: String): Double = names.maxOf { (s.bestReps[it] ?: 0).toDouble() }
private fun secsOf(s: GameStats, vararg names: String): Double = names.maxOf { (s.bestSecs[it] ?: 0).toDouble() }

val BADGES: List<BadgeDef> = listOf(
    // Consistency
    BadgeDef("w1", "First Rep", "Finish your first workout", BadgeGroup.CONSISTENCY, 1, 1.0, "workouts") { it.workouts.toDouble() },
    BadgeDef("w10", "Ten Down", "Finish 10 workouts", BadgeGroup.CONSISTENCY, 1, 10.0, "workouts") { it.workouts.toDouble() },
    BadgeDef("w25", "Regular", "Finish 25 workouts", BadgeGroup.CONSISTENCY, 2, 25.0, "workouts") { it.workouts.toDouble() },
    BadgeDef("w50", "Half Century", "Finish 50 workouts", BadgeGroup.CONSISTENCY, 2, 50.0, "workouts") { it.workouts.toDouble() },
    BadgeDef("w100", "Centurion", "Finish 100 workouts", BadgeGroup.CONSISTENCY, 3, 100.0, "workouts") { it.workouts.toDouble() },
    BadgeDef("w250", "Lifer", "Finish 250 workouts", BadgeGroup.CONSISTENCY, 4, 250.0, "workouts") { it.workouts.toDouble() },
    BadgeDef("s7", "One Week Straight", "Complete every item 7 days in a row", BadgeGroup.CONSISTENCY, 1, 7.0, "days") { it.bestStreak.toDouble() },
    BadgeDef("s14", "Fortnight", "14-day streak", BadgeGroup.CONSISTENCY, 2, 14.0, "days") { it.bestStreak.toDouble() },
    BadgeDef("s30", "Unbroken Month", "30-day streak", BadgeGroup.CONSISTENCY, 3, 30.0, "days") { it.bestStreak.toDouble() },
    BadgeDef("s100", "Machine", "100-day streak", BadgeGroup.CONSISTENCY, 4, 100.0, "days") { it.bestStreak.toDouble() },
    BadgeDef("pw1", "Perfect Week", "Every item, every day, Monday to Sunday", BadgeGroup.CONSISTENCY, 2, 1.0, "weeks") { it.perfectWeeks.toDouble() },
    BadgeDef("pw4", "Perfect Month", "4 perfect weeks", BadgeGroup.CONSISTENCY, 3, 4.0, "weeks") { it.perfectWeeks.toDouble() },
    BadgeDef("pw12", "Perfect Quarter", "12 perfect weeks", BadgeGroup.CONSISTENCY, 4, 12.0, "weeks") { it.perfectWeeks.toDouble() },
    BadgeDef("pr10", "Record Breaker", "Beat 10 personal records", BadgeGroup.CONSISTENCY, 1, 10.0, "records") { it.records.toDouble() },
    BadgeDef("pr50", "Always Climbing", "Beat 50 personal records", BadgeGroup.CONSISTENCY, 2, 50.0, "records") { it.records.toDouble() },
    BadgeDef("pr150", "Never Plateaus", "Beat 150 personal records", BadgeGroup.CONSISTENCY, 3, 150.0, "records") { it.records.toDouble() },
    BadgeDef("t50", "50 Tonnes", "Move 50,000 kg in total", BadgeGroup.CONSISTENCY, 1, 50_000.0, "kg") { it.tonnage },
    BadgeDef("t250", "250 Tonnes", "Move 250,000 kg in total", BadgeGroup.CONSISTENCY, 2, 250_000.0, "kg") { it.tonnage },
    BadgeDef("t1000", "Thousand Tonnes", "Move 1,000,000 kg in total", BadgeGroup.CONSISTENCY, 4, 1_000_000.0, "kg") { it.tonnage },

    // Strength
    BadgeDef("wpu10", "Pull +10", "Weighted pull-up with 10 kg", BadgeGroup.STRENGTH, 1, 10.0, "kg") { kgOf(it, "weightedpullup") },
    BadgeDef("wpu20", "Pull +20", "Weighted pull-up with 20 kg", BadgeGroup.STRENGTH, 2, 20.0, "kg") { kgOf(it, "weightedpullup") },
    BadgeDef("wpu32", "Pull +32", "Weighted pull-up with 32 kg (40% bodyweight)", BadgeGroup.STRENGTH, 3, 32.0, "kg") { kgOf(it, "weightedpullup") },
    BadgeDef("wpu40", "Pull +40", "Weighted pull-up with half your bodyweight", BadgeGroup.STRENGTH, 4, 40.0, "kg") { kgOf(it, "weightedpullup") },
    BadgeDef("wd20", "Dip +20", "Weighted dip with 20 kg", BadgeGroup.STRENGTH, 1, 20.0, "kg") { kgOf(it, "weighteddip") },
    BadgeDef("wd40", "Dip +40", "Weighted dip with 40 kg", BadgeGroup.STRENGTH, 2, 40.0, "kg") { kgOf(it, "weighteddip") },
    BadgeDef("wd60", "Dip +60", "Weighted dip with 60 kg", BadgeGroup.STRENGTH, 4, 60.0, "kg") { kgOf(it, "weighteddip") },
    BadgeDef("sq100", "Three Plates", "Back squat 100 kg", BadgeGroup.STRENGTH, 2, 100.0, "kg") { kgOf(it, "backsquat") },
    BadgeDef("sq140", "Heavy Legs", "Back squat 140 kg", BadgeGroup.STRENGTH, 3, 140.0, "kg") { kgOf(it, "backsquat") },
    BadgeDef("dl140", "Big Hinge", "Deadlift or RDL 140 kg", BadgeGroup.STRENGTH, 2, 140.0, "kg") { kgOf(it, "deadlift", "romaniandeadlift") },
    BadgeDef("dl180", "Two Bodyweights+", "Deadlift 180 kg", BadgeGroup.STRENGTH, 4, 180.0, "kg") { kgOf(it, "deadlift") },
    BadgeDef("ohp60", "Press 60", "Overhead press 60 kg", BadgeGroup.STRENGTH, 2, 60.0, "kg") { kgOf(it, "overheadpress") },
    BadgeDef("ohp80", "Bodyweight Press", "Overhead press 80 kg", BadgeGroup.STRENGTH, 4, 80.0, "kg") { kgOf(it, "overheadpress") },
    BadgeDef("lr16", "Maxed Dumbbells", "Lateral raise with the 16 kg dumbbells", BadgeGroup.STRENGTH, 3, 16.0, "kg") { kgOf(it, "lateralraise") },

    // Skills
    BadgeDef("pu15", "Fifteen Strict", "15 bodyweight pull-ups in one set", BadgeGroup.SKILL, 2, 15.0, "reps") { repsOf(it, "pullup") },
    BadgeDef("pu20", "Twenty Strict", "20 bodyweight pull-ups in one set", BadgeGroup.SKILL, 3, 20.0, "reps") { repsOf(it, "pullup") },
    BadgeDef("mu1", "Over the Bar", "Your first muscle-up", BadgeGroup.SKILL, 3, 1.0, "reps") { repsOf(it, "muscleup", "strictmuscleup") + kgOf(it, "muscleup", "strictmuscleup").coerceAtMost(1.0) },
    BadgeDef("mu5", "Muscle-Up Five", "5 muscle-ups in one set", BadgeGroup.SKILL, 4, 5.0, "reps") { repsOf(it, "muscleup", "strictmuscleup") },
    BadgeDef("hspu1", "Upside Down", "Your first wall handstand push-up", BadgeGroup.SKILL, 2, 1.0, "reps") { repsOf(it, "handstandpushup", "deficithandstandpushup", "ringhandstandpushup") },
    BadgeDef("hspu8", "Inverted Press", "8 handstand push-ups in one set", BadgeGroup.SKILL, 3, 8.0, "reps") { repsOf(it, "handstandpushup", "deficithandstandpushup", "ringhandstandpushup") },
    BadgeDef("rhspu1", "Rings Upside Down", "Your first ring handstand push-up", BadgeGroup.SKILL, 4, 1.0, "reps") { repsOf(it, "ringhandstandpushup") },
    BadgeDef("ttb10", "Toes to Bar", "10 toes-to-bar in one set", BadgeGroup.SKILL, 2, 10.0, "reps") { repsOf(it, "toestobar") },
    BadgeDef("hang90", "Grip of Steel", "Dead hang for 90 seconds", BadgeGroup.SKILL, 2, 90.0, "s") { (it.bestSecs["deadhang"] ?: 0).toDouble() },
    BadgeDef("sup60", "Locked Out", "Ring support hold for 60 seconds", BadgeGroup.SKILL, 2, 60.0, "s") { (it.bestSecs["ringsupporthold"] ?: 0).toDouble() },
    // Rings EVO: the first real milestone and the mastery element of each ladder.
    BadgeDef("lsit20", "Compressed", "Ring L-sit for 20 seconds", BadgeGroup.SKILL, 3, 20.0, "s") { secsOf(it, "ringlsit", "rtoringlsit") },
    BadgeDef("tfl20", "Tuck Lever", "Tuck front lever for 20 seconds", BadgeGroup.SKILL, 2, 20.0, "s") { secsOf(it, "tuckfrontlever", "advancedtuckfrontlever", "onelegfrontlever", "straddlefrontlever", "fullfrontlever") },
    BadgeDef("fl8", "Front Lever", "Full front lever for 8 seconds", BadgeGroup.SKILL, 4, 8.0, "s") { secsOf(it, "fullfrontlever") },
    // Handstand (v17): the wall line, the first free seconds, and the two balance standards.
    BadgeDef("hsw30", "Wall Line", "Chest-to-wall handstand for 30 seconds", BadgeGroup.SKILL, 1, 30.0, "s") { secsOf(it, "chesttowallhandstand", "heelpullhandstand", "kickupbalance", "freestandinghandstand", "oneminutehandstand") },
    BadgeDef("hs10", "Let Go", "Freestanding handstand for 10 seconds", BadgeGroup.SKILL, 3, 10.0, "s") { secsOf(it, "kickupbalance", "freestandinghandstand", "oneminutehandstand") },
    BadgeDef("hs30", "Half a Minute Up", "Freestanding handstand for 30 seconds", BadgeGroup.SKILL, 4, 30.0, "s") { secsOf(it, "freestandinghandstand", "oneminutehandstand") },
    BadgeDef("hs60", "One Minute Up", "Handstand for a full minute", BadgeGroup.SKILL, 4, 60.0, "s") { secsOf(it, "oneminutehandstand") },
    BadgeDef("rope5", "Rope Basics", "Master 5 rope skills", BadgeGroup.SKILL, 1, 5.0, "skills") { it.ropeSkills.toDouble() },
    BadgeDef("rope12", "Rope Flow", "Master 12 rope skills", BadgeGroup.SKILL, 3, 12.0, "skills") { it.ropeSkills.toDouble() },

    // Engine
    BadgeDef("sp10", "Hill Runner", "10 hill sprint sessions", BadgeGroup.ENGINE, 1, 10.0, "sessions") { it.sprints.toDouble() },
    BadgeDef("sp50", "Hill Killer", "50 hill sprint sessions", BadgeGroup.ENGINE, 3, 50.0, "sessions") { it.sprints.toDouble() },
    BadgeDef("mt10", "Fighter", "10 Muay Thai or boxing sessions", BadgeGroup.ENGINE, 1, 10.0, "sessions") { (it.ticksByKind["boxing"] ?: 0).toDouble() },
    BadgeDef("mt50", "Nak Muay", "50 Muay Thai or boxing sessions", BadgeGroup.ENGINE, 3, 50.0, "sessions") { (it.ticksByKind["boxing"] ?: 0).toDouble() },
    BadgeDef("run25", "Aerobic Base", "25 runs", BadgeGroup.ENGINE, 2, 25.0, "runs") { (it.ticksByKind["run"] ?: 0).toDouble() },
    BadgeDef("neck30", "Bull Neck", "30 neck sessions", BadgeGroup.ENGINE, 2, 30.0, "sessions") { (it.ticksByKind["neck"] ?: 0).toDouble() },
    BadgeDef("mob30", "Supple", "30 mobility sessions", BadgeGroup.ENGINE, 2, 30.0, "sessions") { (it.ticksByKind["mobility"] ?: 0).toDouble() },
    BadgeDef("sauna30", "Heat Adapted", "30 sauna sessions", BadgeGroup.ENGINE, 1, 30.0, "sessions") { (it.ticksByKind["sauna"] ?: 0).toDouble() },

    // Body
    BadgeDef("wi30", "Data Driven", "Weigh in 30 times", BadgeGroup.BODY, 1, 30.0, "weigh-ins") { it.weighIns.toDouble() },
    BadgeDef("wi100", "The Scale Knows", "Weigh in 100 times", BadgeGroup.BODY, 2, 100.0, "weigh-ins") { it.weighIns.toDouble() },
    BadgeDef("ph3", "Mirror Check", "Progress photos 3 months running", BadgeGroup.BODY, 1, 3.0, "months") { it.photoMonths.toDouble() },
    BadgeDef("ph12", "Year of Change", "Progress photos for 12 months", BadgeGroup.BODY, 3, 12.0, "months") { it.photoMonths.toDouble() },
)

/** Locked badges closest to done, for "next up". */
fun nextBadges(state: GameState, n: Int = 3): List<BadgeState> =
    state.badges.filter { !it.unlocked }.sortedByDescending { it.fraction }.take(n)

/** "1,240". */
fun groupThousands(n: Int): String {
    val s = kotlin.math.abs(n).toString().reversed().chunked(3).joinToString(",").reversed()
    return if (n < 0) "-$s" else s
}

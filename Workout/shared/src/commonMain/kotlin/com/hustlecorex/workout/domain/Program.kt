package com.hustlecorex.workout.domain

import com.hustlecorex.workout.platform.Calendar
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.fetchAndIncrement
import kotlin.math.floor
import kotlin.random.Random
import com.hustlecorex.workout.platform.Math

/**
 * THE SEEDED PLAN, transcribed from the dashboard's
 * client/src/pages/admin/workout/program.ts.
 *
 * Faithful on purpose, down to the rep strings and the superset ids. Both
 * sides key history, PRs and per-exercise notes off norm(name), so a "tidier"
 * rename on this side silently orphans that lift's entire log rather than
 * failing loudly. Same for the rounding: see jsRound().
 *
 * v21 (2026-10-27): the gym + calisthenics week. Five lifting days, Wednesday
 * to Saturday plus Monday (upper, lower, upper, lower, upper), each with a home twin in
 * HOME_DAYS for a day he cannot get to the gym, on a 6-week loop: 5 build
 * weeks then 1 deload. The deload is DERIVED from the build week rather than
 * written out twice, so editing a lift in Build cannot leave Deload behind.
 *
 * Monday and Tuesday are `rest` in the only sense this file means it -
 * nothing for the session runner. Monday's run and Muay Thai live in the week
 * tracker (Seeds.kt), not here. Tuesday is fully off.
 *
 * Since v11 the phone is the source of truth for the plan. The dashboard's
 * program.ts is no longer kept in step.
 *
 * DELIBERATELY NOT PORTED: MEDIA / mediaFrames (this app ships no exercise
 * photos, and the muscle map is always correct).
 *
 * normalizeProgram BELOW IS PORTED, as of v9 - the comment this replaced said
 * a phone always seeds fresh, which stopped being true the day the app first
 * seeded a program row. A revised plan has to migrate a program already
 * sitting in Room, the same as the dashboard migrates its stored blob.
 */

// ─── Rounding, the JS way ─────────────────────────────────────────────────

/**
 * JS Math.round: floor(x + 0.5), ties toward +Infinity.
 *
 * Neither of the obvious JVM calls does this. kotlin.math.round() rounds ties
 * to EVEN, and java.lang.Math.round() special-cases 0.49999999999999994 and so
 * is not literally floor(x + 0.5). Deload set counts and every displayed 1RM
 * come through here, so any other rule shows the phone and the dashboard
 * different numbers for the same logged set.
 */
fun jsRound(x: Double): Long = floor(x + 0.5).toLong()

/** The JS `Math.round(x * 100) / 100` idiom. */
fun round2(x: Double): Double = jsRound(x * 100) / 100.0

/** The JS `Math.round(x * 10) / 10` idiom. */
fun round1(x: Double): Double = jsRound(x * 10) / 10.0

/**
 * Estimated 1RM (Epley). A bodyweight-only set carries weight 0 and returns
 * 0.0 rather than an estimate - a 0 kg 1RM is meaningless, and the charts plot
 * reps for those instead.
 */
fun epley(weight: Double, reps: Int): Double {
    if (weight <= 0) return 0.0
    return round1(weight * (1 + reps / 30.0))
}

// ─── Keys and dates ───────────────────────────────────────────────────────

private val NON_ALNUM = Regex("[^a-z0-9]")

/**
 * The join key for everything: media, stats, PRs and per-exercise notes all
 * match on norm(name), never on the display spelling.
 *
 * lowercase() with no argument is the locale-INVARIANT one, and that matters:
 * the default-locale variant maps I to a dotless i on a phone set to tr-TR,
 * which would split one exercise's history in two for that user only.
 */
fun norm(n: String?): String = (n ?: "").lowercase().replace(NON_ALNUM, "")

/**
 * Monday 00:00 LOCAL for whatever ms falls inside that week. The cycle start is
 * snapped here so a week rolls over at the start of Monday rather than at the
 * arbitrary hour the program happened to be created.
 *
 * Calendar is Sunday-first (DAY_OF_WEEK 1 = Sunday) and DayKey is Monday-first,
 * so this converts to the JS getDay() index and steps back from there. Never
 * pass either enum's ordinal straight through.
 */
fun weekStart(ms: Long): Long {
    val c = Calendar.getInstance()
    c.timeInMillis = ms
    c.set(Calendar.HOUR_OF_DAY, 0)
    c.set(Calendar.MINUTE, 0)
    c.set(Calendar.SECOND, 0)
    c.set(Calendar.MILLISECOND, 0)
    val js = c.get(Calendar.DAY_OF_WEEK) - 1 // 0 Sun .. 6 Sat, as JS getDay()
    // add() on DAY_OF_MONTH keeps the wall-clock time across a DST boundary,
    // which is what Date.setDate() does too. Subtracting 7 * 86400000 ms would
    // not, and would land on Sunday 23:00 twice a year.
    c.add(Calendar.DAY_OF_MONTH, -(if (js == 0) 6 else js - 1))
    return c.timeInMillis
}

// ─── Ids ──────────────────────────────────────────────────────────────────

// Declared above BUILD_DAYS on purpose: that is a top-level val that calls
// eid() while the file initialises, and Kotlin runs top-level initialisers in
// declaration order. Moved below, every seeded exercise gets an id built from
// a still-zero counter.
private val seq = AtomicInt(0)
private const val B36 = "0123456789abcdefghijklmnopqrstuvwxyz"

/**
 * `ex_<base36 counter>_<4 random chars>`, the shape the dashboard writes.
 *
 * The counter alone is unique within one process but restarts at 0 in the
 * next, so the random tail is what stops an id minted today from colliding
 * with one already sitting in a stored session from yesterday's run.
 */
fun eid(): String {
    val tail = StringBuilder(4)
    repeat(4) { tail.append(B36[Random.nextInt(B36.length)]) }
    return "ex_" + seq.fetchAndIncrement().toString(36) + "_" + tail
}

// ─── Exercise builders ────────────────────────────────────────────────────

private fun mk(
    name: String,
    sets: Int,
    reps: String,
    kind: ExerciseKind = ExerciseKind.ACCESSORY,
    note: String? = null,
    weighted: Boolean = false,
    timed: Boolean = false,
    rest: Int? = null,
    ss: String? = null,
    rir: String? = null,
    ssRest: Int? = null,
    bwFinisher: Boolean = false,
): PlannedExercise = PlannedExercise(
    id = eid(),
    name = name,
    sets = sets,
    reps = reps,
    note = note,
    kind = kind,
    weighted = weighted,
    timed = timed,
    rest = rest,
    ssGroup = ss,
    rir = rir,
    ssRest = ssRest,
    bwFinisher = bwFinisher,
)

// Names referenced from more than one day, so a rename stays one edit.
const val PULL_UP = "Pull-Up"
const val WEIGHTED_PULL_UP = "Weighted Pull-Up"
const val RING_DIP = "Ring Dip"
const val RING_ROW = "Ring Row"
const val ONE_ARM_ROW = "One-Arm Dumbbell Row"
/** v26: replaces the reverse pec deck at the gym, and is the home "Rear Delt Raise" renamed. */
const val REAR_DELT_FLY = "Rear Delt Fly"
/** v36: Monday's chest fly machine. Not the reverse pec deck (rear delts), which v26 retired. */
const val PEC_DECK = "Pec Deck"
/** v37: Friday's rear delt work on the cable crossover. */
const val CABLE_REAR_DELT_FLY = "Cable Rear Delt Fly"
/** v39: the direct forearm work, Monday and Wednesday. */
const val WRIST_CURL = "Dumbbell Wrist Curl"
const val REVERSE_CURL = "Reverse Curl"
const val DB_REVERSE_CURL = "Dumbbell Reverse Curl"
const val REVERSE_WRIST_CURL = "Reverse Wrist Curl"

/**
 * THE HANDSTAND BLOCK (v17). Monday, Wednesday and Friday open with the same
 * hold ladder (domain/Ladders.kt, "handstand") straight after the warm-up, while
 * fresh. It replaces the old open "Skill Work, your pick" slot: an unnamed slot
 * is the one that gets skipped, a ladder with a level and a pass mark is not.
 * The name here is only where a ladder with no history starts. The level he is
 * on comes from his log or the level picker, and every day shares one history,
 * so three short blocks a week move one skill forward.
 */
private fun handstandBlock(sets: Int, note: String) = mk(
    "Chest-to-Wall Handstand", sets, "30", kind = ExerciseKind.MAIN, timed = true, rest = 60, note = note,
)

private fun warmup(note: String = "Raise heart rate, mobilize hips / shoulders / wrists") =
    mk("Quick Warm Up", 1, "5 min", kind = ExerciseKind.WARMUP, rest = 0, note = note)

/**
 * 2026-11-22: THE MOBILITY PRIMER, right after the warm-up on every lifting day
 * (Mobility.kt). The upper one on the handstand days opens the overhead line,
 * the lower one on the leg days the hips and ankles. One check row each: the
 * guide behind the name lists the moves, each with its video. v34: only moves
 * that look normal in a gym.
 */
private fun upperPrimer() = mk(UPPER_PRIMER, 1, "6 min", kind = ExerciseKind.WARMUP, rest = 0, note = primerNote(UPPER_PRIMER))
private fun lowerPrimer() = mk(LOWER_PRIMER, 1, "6 min", kind = ExerciseKind.WARMUP, rest = 0, note = primerNote(LOWER_PRIMER))

/**
 * One timed skill hold. The levers are hold LADDERS (domain/Ladders.kt): the
 * name here is only where a ladder with no history starts, the level he is
 * actually on comes from his log or the level picker. The target text is the
 * first level's pass mark, for display. A hold that is no ladder (the home
 * twins' hollow hold and reverse plank) grows 2-3 s a session on its own.
 */
private fun skillHold(name: String, sets: Int, pass: String, rest: Int, note: String? = null, kind: ExerciseKind = ExerciseKind.MAIN) =
    mk(name, sets, pass, kind = kind, timed = true, rest = rest, note = note)

/**
 * v31: THE SHRUGS close Monday's, Thursday's and Saturday's lifting day (the three
 * neck days), gym and home twin. They moved out of the Neck Session so that routine
 * is only the plate-and-towel work he does at home. Same name, sets and rep target on
 * every day on purpose: one history, and `sharedAcrossDays` needs one target per name.
 */
private fun shrugs() = mk(
    "Dumbbell Shrug", 2, "10-15", kind = ACC, weighted = true, rest = 90, rir = "0-1",
    note = "Last lift of the day. Straight up, pause 1 s at the top, no rolling. The rest of the neck work is the Neck Session at home",
)

/**
 * v39 (2026-12-10), his ask: the best forearms he can build. Last on Monday and
 * Wednesday, so the grip is never tired for skills or pulling (Tuesday is off,
 * Thursday is legs). Starts at 2, 2 and 1 sets while the tendons adapt; 3, 3 and 2
 * is the target after three weeks.
 */
private fun forearms(home: Boolean = false) = listOf(
    mk(
        WRIST_CURL, 2, "10-20", kind = ACC, weighted = true, rest = 90, rir = "0-1",
        note = "Forearm on the bench, palm up, hand over the edge. Let the dumbbell roll to the fingers, then curl all the way up. Per arm",
    ),
    mk(
        if (home) DB_REVERSE_CURL else REVERSE_CURL, 2, "8-15", kind = ACC, weighted = true, rest = 90, rir = "0-1",
        note = if (home) "Two dumbbells, palms down, elbows by the sides, no swing" else "EZ bar, palms down, elbows by the sides, no swing",
    ),
    mk(
        REVERSE_WRIST_CURL, 1, "15-20", kind = ACC, weighted = true, rest = 90, rir = "0-1",
        note = "Forearm on the bench, palm down. Light dumbbell, lift the back of the hand, 2 s down. Per arm",
    ),
)

private fun restDay(key: DayKey, title: String, focus: String) =
    DayPlan(key = key, title = title, focus = focus, rest = true, exercises = emptyList())

// Shorthand so the day tables below stay one line per exercise.
private val WARM = ExerciseKind.WARMUP
private val MAIN = ExerciseKind.MAIN
private val ACC = ExerciseKind.ACCESSORY
private val CORE = ExerciseKind.CORE

// ─── BUILD (5 weeks) ──────────────────────────────────────────────────────
//
// v21 (2026-10-27): THE GYM + CALISTHENICS WEEK. He joined a full gym and
// asked for the best hybrid plan for "the most aesthetic body", with skills
// (front lever, back lever, muscle-up, handstand) and a one-tap home twin for
// every day. Four research passes (hybrid programming, skills, home
// substitutes, food) and the reasoning are in docs/v21-gym.md. In short:
//
//   - UPPER / LOWER / UPPER / LOWER / UPPER, Wed, Thu, Fri, Sat, then MONDAY (v23: he
//     can get to the gym on Monday, so the conditioning day moved to Sunday). Upper body
//     three times a week 48 hours apart, legs twice. The research pass on
//     hybrid programs landed on the same split on its own.
//   - SKILLS FIRST, WHILE FRESH. Handstand Mon, Wed, Fri. Front lever Wed and
//     Sat, muscle-up Sat, HSPU Fri, back lever Mon. Never the two levers in one
//     session, never the back lever after curls, the muscle-up after heavy
//     pulling or the HSPU after heavy pressing.
//   - v38 (2026-12-03), HIS ASK: A SKILL BLOCK OPENS EVERY LIFTING DAY. The
//     handstand runs every lifting day until mastered (a mastered level is one
//     set a day after that), so Thursday and Saturday open with it too: a
//     straight-arm wall hold, light on the elbows. The muscle-up is twice a week,
//     Wednesday and Saturday, 72 h apart (Wednesday 3 sets, Saturday the hard
//     day with 4). The front lever stays Wednesday and Saturday, 72 h apart: a
//     third day 48-72 h from both would have to be Monday, the back lever's day.
//   - v22, FROM A REVIEW PASS: THE ELBOWS GET THURSDAY LIGHT. With skills on
//     the leg days the elbows and shoulders worked every day from Wednesday to
//     Monday's Muay Thai, and a tendon needs about 36 h to rebuild after a hard
//     session. Thursday keeps only easy muscle-up transitions in its warm-up,
//     the back lever is Monday only for this block (it starts from zero), the
//     HSPU is once a week at 3-6 (he has about 4-5 at the wall), the skull
//     crusher became a pushdown and the preacher curl a hammer curl.
//   - CALISTHENICS FOR THE BIG UPPER COMPOUNDS (weighted pull-up, weighted dip,
//     HSPU), CABLES AND MACHINES FOR DELTS, ARMS AND LEGS: stable, safe close to
//     failure, tension in the stretch. Side delts five days, 18 direct sets.
//   - THE LOOK: side delts 18 direct, arms 9-11 direct each on top of the
//     compounds, upper chest pressed twice at 30 degrees, rear delts 6, legs 12
//     quad / 9 hamstring, standing calf raises (they beat seated for growth).
//   - v26 (2026-11-02): SUPERSETS, at his request, to save time. Pairs follow
//     the 2025 meta-analysis (Zhang et al., Sports Medicine, 19 studies): the
//     same growth and strength as straight sets in less time, opposing muscles
//     keep their reps, two lifts for the same muscle lose them. So:
//       - skills stay straight sets, first, full rest (handstand, German hang,
//         front lever, muscle-up, HSPU), and so do the heavy leg lifts (hack
//         squat, dumbbell RDL, Bulgarian split squat);
//       - a pair is two muscles that do not compete (push + pull, biceps +
//         triceps, quads + hamstrings, calves + abs, delts + arms), never two
//         chest or two delt lifts, at one bench, rack or cable crossover;
//       - the rest goes BETWEEN the two lifts (`ssRest`), short enough to save
//         time and long enough that each muscle still gets its old rest.
//     `rest` stays the rest a lift gets alone. About 50 minutes a week saved.
//     The home twins stay straight sets.
//   - v36 (2026-12-03): REST BY THE RESEARCH, on every straight set. Hypertrophy
//     is a little better with more than 60 s between sets, with no clear gain past
//     about 90 s (Singer 2024 meta-analysis); heavy compounds keep more reps with
//     2-3 min (Schoenfeld 2016: 3 min beat 1 min). So: heavy compounds 150-180 s,
//     other compounds 150 s, isolation 90 s. A one-arm or one-leg lift rests while
//     the other side works (about 40 s), so it needs 30 s less on the clock:
//     one-arm raises 60, unilateral compounds 120. Skills and holds keep their own
//     rests (practice, not fatigue), and supersets keep theirs: there each muscle
//     rests for both breaks plus the partner's set.
//   - THE HOME TWIN of every day is HOME_DAYS below: same muscles, same set
//     counts, dumbbells to 16 kg, his bench and the floor.

val BUILD_DAYS: Map<DayKey, DayPlan> = mapOf(
    DayKey.MONDAY to DayPlan(
        key = DayKey.MONDAY, title = "Upper C", focus = "Handstand, back lever, chest, delts, arms",
        exercises = listOf(
            warmup("Rope 3 min, wrist prep 3 min, 10 scapular pulls, 10 scapular push-ups"),
            upperPrimer(),
            handstandBlock(3, "5 minutes, first thing. Stop when the line goes loose, never to failure"),
            skillHold(
                "German Hang", 3, "20", rest = 90,
                note = "The back lever, from zero. Toes on the floor at first, breathe into the stretch, never a pinch. 20 s on every set opens the tuck lever",
            ),
            // A: chest + lats. Pull the bench up to the cable.
            mk(
                "Incline Dumbbell Press", 3, "8-12", kind = ACC, weighted = true, rest = 120, rir = "1", ss = "A", ssRest = 45,
                note = "Bench at 30 degrees, 3 s down into the stretch. Upper chest",
            ),
            mk(
                "Straight-Arm Cable Pulldown", 3, "12-15", kind = ACC, weighted = true, rest = 60, rir = "1", ss = "A", ssRest = 45,
                note = "Arms nearly straight, sweep the bar to the thighs, big stretch at the top. Lats, and it feeds the front lever",
            ),
            // v36 (his ask, 2026-12-03): chest is a weak point and 11 of its 15 weekly sets
            // were incline. The pec deck trains the middle and lower chest through a full
            // stretch. Alone: paired with the press, two chest lifts would cost reps.
            mk(
                PEC_DECK, 3, "10-15", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Seat so the handles sit at mid-chest, slight bend in the elbows. Slow back into the stretch, 1 s squeeze. Middle and lower chest",
            ),
            // B: side delts on the cable + biceps with a dumbbell, side by side.
            mk(
                "Cable Lateral Raise", 4, "12-20", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "B", ssRest = 30,
                note = "One arm, cable at wrist height, running behind you. Lead with the elbow to shoulder height. Cables busy? Tap Replace for the dumbbell raise. Last set to failure",
            ),
            mk(
                "Hammer Curl", 4, "10-15", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "B", ssRest = 30,
                note = "Neutral grip, no swing. Builds the brachialis, which widens the arm, and spares the biceps tendon on the back lever day",
            ),
            // C: triceps + rear delts, both with dumbbells at one bench. 4 sets each (v27):
            // his triceps are a weak point, and the fourth set makes the pair even.
            mk(
                "One-Arm Overhead Triceps Extension", 4, "10-15", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "C", ssRest = 30,
                note = "Per side. Elbow up, full stretch behind the head",
            ),
            mk(
                REAR_DELT_FLY, 4, "12-20", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "C", ssRest = 30,
                note = "Dumbbells, chest on an incline bench, arms long. Sweep wide, 1 s at the top. Rear delts",
            ),
            *forearms().toTypedArray(),
            shrugs(),
        ),
    ),    DayKey.TUESDAY to restDay(DayKey.TUESDAY, "Rest", "Off. Fully off"),
    DayKey.WEDNESDAY to DayPlan(
        key = DayKey.WEDNESDAY, title = "Upper A", focus = "Handstand, muscle-up, front lever, weighted pull-ups and dips, delts, arms",
        exercises = listOf(
            warmup("Bike or rope 3 min, wrist prep 3 min, 10 scapular pulls, 10 scapular push-ups. Straight-arm work never starts cold"),
            upperPrimer(),
            handstandBlock(3, "5 minutes, first thing. Stop when the line goes loose, never to failure"),
            // v38 (his ask): the second muscle-up day, 72 h before Saturday's. Before the
            // lever and the weighted pull-ups, never after heavy pulling. Same ladder and
            // target as Saturday, so one history; 3 sets here, Saturday is the hard day.
            mk(
                "Muscle-Up", 3, "2-4", kind = MAIN, rest = 150, rir = "2",
                note = "The lighter muscle-up day: crisp reps, stop two short, never grind. Tap Easier for negatives, or use a band. The lever and the weighted pull-ups come after",
            ),
            skillHold(
                "Tuck Front Lever", 4, "20", rest = 120,
                note = "On the bar. Holds at about 80% of your best, stop when the hips drop. Too hard? Tap Easier",
            ),
            // A: the classic pull + push pair on one tower. Swap the belt plates in the 90 s.
            // v35 (his ask, 2026-12-02): 4 sets each, the 4th with the belt off,
            // bodyweight, max reps. Dips went from 3 sets to 4 for it.
            mk(
                WEIGHTED_PULL_UP, 4, "5-8", kind = MAIN, weighted = true, rest = 180, rir = "1-2", ss = "A", ssRest = 90,
                bwFinisher = true,
                note = "Belt or vest. Dead hang at the bottom, chest to the bar. The heavy pull of the week. Set 4: belt off, bodyweight, max reps",
            ),
            mk(
                "Weighted Dip", 4, "6-10", kind = MAIN, weighted = true, rest = 150, rir = "1-2", ss = "A", ssRest = 90,
                bwFinisher = true,
                note = "Bars, belt or vest. Torso forward, shoulders below the elbows at the bottom. Set 4: belt off, bodyweight, max reps",
            ),
            // B: back + side delts. The cable closest to the row.
            mk(
                "Machine Chest-Supported Row", 3, "8-12", kind = ACC, weighted = true, rest = 120, rir = "1", ss = "B", ssRest = 45,
                note = "The row machine, chest on the pad. Elbows at 45 degrees, 1 s squeeze at the top",
            ),
            mk(
                "Cable Lateral Raise", 4, "12-20", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "B", ssRest = 45,
                note = "One arm, cable at wrist height, running behind you. Lead with the elbow to shoulder height. Last set to failure",
            ),
            // Alone: paired with the row or the raise it would work the same part of the shoulder.
            mk(
                REAR_DELT_FLY, 3, "12-20", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Dumbbells, chest on an incline bench, arms long. Sweep wide, 1 s at the top. Rear delts",
            ),
            // C: biceps + triceps. The curl on the cable, the dumbbell extension right beside it (v28).
            mk(
                "Bayesian Cable Curl", 3, "10-15", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "C", ssRest = 30,
                note = "Face away from the cable, arm behind you, full stretch at the bottom. Reps per arm",
            ),
            mk(
                "Dumbbell Overhead Triceps Extension", 3, "10-15", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "C", ssRest = 30,
                note = "Both hands on one dumbbell, elbows by the ears, lower it behind the head to a full stretch. Long head of the triceps",
            ),
            *forearms().toTypedArray(),
        ),
    ),
    DayKey.THURSDAY to DayPlan(
        key = DayKey.THURSDAY, title = "Lower A", focus = "Handstand, quads, hamstrings, calves, abs. The elbows' light day",
        exercises = listOf(
            warmup("Bike 3 min, wrist prep, then 3 x 5 easy muscle-up transitions over a low bar with the feet on the floor. Smooth, never hard: today the elbows rest. Two easy hack squat sets"),
            lowerPrimer(),
            handstandBlock(3, "5 minutes before the legs. A straight-arm wall hold, light on the elbows. Stop when the line goes loose"),
            mk(
                "Hack Squat", 4, "6-10", kind = MAIN, weighted = true, rest = 180, rir = "1-2",
                note = "Feet mid-platform, knees travel, full depth, 2 s down. No hack squat: Smith squat or leg press",
            ),
            // A: quads + hamstrings. These machines usually stand side by side.
            mk(
                "Leg Extension", 3, "10-15", kind = ACC, weighted = true, rest = 90, rir = "0-1", ss = "A", ssRest = 45,
                note = "Seat reclined. After the last set, 5-8 half reps in the bottom half",
            ),
            mk(
                "Standing Single-Leg Curl", 3, "8-12", kind = ACC, weighted = true, rest = 90, rir = "0-1", ss = "A", ssRest = 45,
                note = "Per leg, both legs before the rest. Hips square against the pad, 3 s down. Seated curl is one tap away if this machine is taken",
            ),
            // B: calves + abs.
            mk(
                "Standing Calf Raise", 4, "8-12", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "B", ssRest = 30,
                note = "Knees straight, 2 s pause in the stretch at the bottom, full squeeze at the top",
            ),
            mk(
                "Hanging Leg Raise", 3, "8-15", kind = CORE, rest = 60, rir = "1", ss = "B", ssRest = 30,
                note = "No swing, 3 s down. Tap Harder for toes to the bar",
            ),
            mk(
                "Machine Lateral Raise", 3, "12-20", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Lead with the elbows, 1 s at the top. Last set to failure, then 5-8 half reps",
            ),
            shrugs(),
        ),
    ),
    DayKey.FRIDAY to DayPlan(
        key = DayKey.FRIDAY, title = "Upper B", focus = "Handstand, HSPU, incline press, pulldown, delts, arms",
        exercises = listOf(
            warmup("Rope 3 min, wrist prep 3 min, 10 scapular push-ups, 10 band pull-aparts"),
            upperPrimer(),
            handstandBlock(5, "10 minutes while fresh. Stop when the line goes loose, never to failure"),
            mk(
                "Handstand Push-Up", 3, "3-6", kind = MAIN, rest = 150, rir = "1-2",
                note = "Before any other pressing. Head to a pad, neutral neck, no arch in the lower back. The one HSPU day",
            ),
            // A: chest + lats. The press and the fly stay apart: both chest, a pair would cost reps.
            mk(
                "Incline Dumbbell Press", 4, "8-12", kind = ACC, weighted = true, rest = 120, rir = "1", ss = "A", ssRest = 45,
                note = "Bench at 30 degrees, 3 s down into the stretch. Upper chest",
            ),
            mk(
                "Lat Pulldown", 3, "8-12", kind = ACC, weighted = true, rest = 90, rir = "1", ss = "A", ssRest = 45,
                note = "Hands just outside the shoulders, full stretch at the top, elbows to the ribs. Half reps at the top after the last set",
            ),
            // B: chest + biceps on one incline bench.
            mk(
                "Incline Dumbbell Fly", 4, "10-15", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "B", ssRest = 30,
                note = "Bench at 30 degrees, deep stretch at the bottom, slight bend in the elbows. Upper chest",
            ),
            mk(
                "Incline Dumbbell Curl", 4, "10-15", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "B", ssRest = 30,
                note = "Lean back so the arm hangs behind you. Slow lower, full stretch",
            ),
            // C: side delts + triceps on one cable crossover.
            mk(
                "Cable Lateral Raise", 4, "12-20", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "C", ssRest = 30,
                note = "Same raise as Wednesday. Lead with the elbow, last set to failure",
            ),
            mk(
                "Triceps Pushdown", 4, "10-15", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "C", ssRest = 30,
                note = "Rope, elbows pinned to the sides, full lockout. Easier on the elbows than skull crushers",
            ),
            // v37 (his ask, 2026-12-03): rear delts on a third day, 48 h after Wednesday's.
            // Same cable crossover as superset C. Alone: with the raise it would be two delt lifts.
            mk(
                CABLE_REAR_DELT_FLY, 3, "12-20", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Cables at shoulder height, cross them: left hand on the right cable. Arms long, pull wide and back, 1 s at the end. Rear delts",
            ),
        ),
    ),
    DayKey.SATURDAY to DayPlan(
        key = DayKey.SATURDAY, title = "Lower B", focus = "Handstand, muscle-up, front lever, hinge, single leg, calves, abs, biceps",
        exercises = listOf(
            warmup("Bike 3 min, wrist prep, 10 scapular pulls, 20 s false-grip hang, then two easy dumbbell Romanian deadlift sets"),
            lowerPrimer(),
            handstandBlock(3, "5 minutes, first thing. Stop when the line goes loose, never to failure"),
            mk(
                "Muscle-Up", 4, "2-4", kind = MAIN, rest = 150, rir = "2",
                note = "The hard muscle-up day: pull to the lower chest, lean over the bar, no kip. Never grind a rep. Tap Easier for negatives, or use a band",
            ),
            skillHold(
                "Tuck Front Lever", 4, "20", rest = 120,
                note = "Second lever day, same ladder as Wednesday. Stop when the hips drop",
            ),
            mk(
                "Dumbbell Romanian Deadlift", 3, "8-12", kind = MAIN, weighted = true, rest = 150, rir = "2",
                note = "A dumbbell in each hand, the load is per dumbbell. Hips back until the hamstrings stop you, dumbbells slide down the legs. Never to failure",
            ),
            mk(
                "Bulgarian Split Squat", 3, "8-12", kind = ACC, weighted = true, rest = 120, rir = "1",
                note = "Per leg, dumbbells in both hands. Front knee travels, deep stretch",
            ),
            // A: hamstrings + quads.
            mk(
                "Standing Single-Leg Curl", 3, "8-12", kind = ACC, weighted = true, rest = 90, rir = "0-1", ss = "A", ssRest = 45,
                note = "Second hamstring day. Per leg, both legs before the rest. Hips square against the pad, 3 s down",
            ),
            mk(
                "Leg Extension", 3, "10-15", kind = ACC, weighted = true, rest = 90, rir = "0-1", ss = "A", ssRest = 45,
                note = "Seat reclined. Half reps in the bottom half after the last set",
            ),
            // B: calves + abs (his call, 2026-11-02).
            mk(
                "Standing Calf Raise", 4, "8-12", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "B", ssRest = 30,
                note = "Knees straight, 2 s pause in the stretch",
            ),
            mk(
                "Cable Crunch", 3, "10-15", kind = CORE, weighted = true, rest = 60, rir = "1", ss = "B", ssRest = 30,
                note = "Kneel, rope by the head, curl the ribs to the hips. Hips stay still",
            ),
            // C (v36, his ask, 2026-12-03): side delts + biceps at one cable. Arms are the
            // weakest part of the photos, so the biceps get a fourth day. Same curl and rep
            // target as Wednesday, so both days share one history.
            mk(
                "Cable Lateral Raise", 3, "12-20", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "C", ssRest = 30,
                note = "Fifth delt day. Last set to failure",
            ),
            mk(
                "Bayesian Cable Curl", 3, "10-15", kind = ACC, weighted = true, rest = 60, rir = "0-1", ss = "C", ssRest = 30,
                note = "Same curl as Wednesday. Face away from the cable, arm behind you, full stretch at the bottom. Reps per arm",
            ),
            shrugs(),
        ),
    ),
    DayKey.SUNDAY to restDay(DayKey.SUNDAY, "Conditioning", "Easy run + Muay Thai"),

)

// ─── THE HOME TWINS (v21) ─────────────────────────────────────────────────
//
// Every lifting day as he would train it at home: his dumbbells (capped at
// the Settings value, 16 kg), his bench, a door frame, a stair and the floor.
// No bar, no rings, no cables. The same muscles get the same number of hard
// sets as the gym day, with the reps shifted up where 16 kg is light, and the
// capped ladder (more reps, slow reps, half reps, myo-reps) takes over at the
// cap. Where a skill needs a bar the twin is its body line on the floor
// (hollow hold for the front lever, reverse plank for the back lever) and a
// one-arm row for the muscle-up's pull. Names an exercise already had keep
// it, so home and gym sessions of the same lift share one history.

val HOME_DAYS: Map<DayKey, DayPlan> = mapOf(
    DayKey.MONDAY to DayPlan(
        key = DayKey.MONDAY, title = "Upper C · Home", focus = "Dumbbells only: handstand, reverse plank, incline press, delts, arms",
        exercises = listOf(
            warmup("Jumping jacks 3 min, wrist prep 3 min, 10 scapular push-ups"),
            upperPrimer(),
            handstandBlock(3, "5 minutes, first thing. Stop when the line goes loose, never to failure"),
            skillHold(
                "Reverse Plank", 3, "30", rest = 60, kind = CORE,
                note = "Stands in for the back lever. Hands behind you, fingers back, hips up, arms straight",
            ),
            mk(
                "Incline Dumbbell Press", 3, "8-15", kind = ACC, weighted = true, rest = 150, rir = "0-1",
                note = "Bench at 30 degrees, 3 s down into the stretch",
            ),
            mk(
                "Straight-Arm Pullover", 3, "12-20", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Stands in for the straight-arm pulldown. Elbows in, 2 s pause behind the head",
            ),
            mk(
                "Dumbbell Fly", 3, "10-15", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Stands in for the pec deck. Flat on the bench, slight bend in the elbows, 2 s in the stretch",
            ),
            mk(
                "Lateral Raise", 4, "12-20", kind = ACC, weighted = true, rest = 60, rir = "0-1",
                note = "One arm, lean away from the door frame. Last set to failure",
            ),
            mk(
                "Hammer Curl", 4, "10-15", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Neutral grip, no swing. Builds the brachialis, which widens the arm",
            ),
            mk(
                "One-Arm Overhead Triceps Extension", 4, "10-15", kind = ACC, weighted = true, rest = 60, rir = "0-1",
                note = "Per side. Elbow up, full stretch behind the head",
            ),
            mk(
                REAR_DELT_FLY, 3, "15-20", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Seated, chest on the thighs, arms long, sweep wide",
            ),
            *forearms(home = true).toTypedArray(),
            shrugs(),
        ),
    ),
    DayKey.WEDNESDAY to DayPlan(
        key = DayKey.WEDNESDAY, title = "Upper A · Home", focus = "Dumbbells only: handstand, hollow hold, rows, deficit push-ups, delts, arms",
        exercises = listOf(
            warmup("Jumping jacks 3 min, wrist prep 3 min, 10 scapular push-ups"),
            upperPrimer(),
            handstandBlock(3, "5 minutes, first thing. Stop when the line goes loose, never to failure"),
            skillHold(
                "Hollow Body Hold", 3, "30", rest = 60, kind = CORE,
                note = "Stands in for the front lever. Lower back pressed down, arms by the ears. Stop when the back lifts",
            ),
            mk(
                ONE_ARM_ROW, 4, "10-20", kind = ACC, weighted = true, rest = 120, rir = "0-1",
                note = "Stands in for the pull-ups. Knee and hand on the bench, elbow to the hip, let the shoulder sink at the bottom, 2 s pause",
            ),
            mk(
                "Deficit Push-Up", 3, "10-20", kind = ACC, rest = 150, rir = "0-1",
                note = "Stands in for the dips. Hands on the dumbbells, chest below the hands, 2 s pause at the bottom. Past 20, a backpack with a dumbbell in it",
            ),
            mk(
                "Chest-Supported Dumbbell Row", 3, "10-20", kind = ACC, weighted = true, rest = 150, rir = "0-1",
                note = "Chest on the incline bench, elbows at 45 degrees, squeeze at the top",
            ),
            mk(
                "Lateral Raise", 4, "12-20", kind = ACC, weighted = true, rest = 60, rir = "0-1",
                note = "One arm, hold the door frame and lean away so the bottom is loaded. Last set to failure",
            ),
            mk(
                REAR_DELT_FLY, 3, "15-20", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Seated, chest on the thighs, arms long, sweep wide",
            ),
            mk(
                "Incline Dumbbell Curl", 3, "10-15", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Stands in for the cable curl. Arm hangs behind you, full stretch",
            ),
            mk(
                "One-Arm Overhead Triceps Extension", 3, "10-15", kind = ACC, weighted = true, rest = 60, rir = "0-1",
                note = "One dumbbell, elbow up, full stretch behind the head",
            ),
            *forearms(home = true).toTypedArray(),
        ),
    ),
    DayKey.THURSDAY to DayPlan(
        key = DayKey.THURSDAY, title = "Lower A · Home", focus = "Dumbbells only: handstand, cyclist squat, single-leg work, calves, abs. The elbows' light day",
        exercises = listOf(
            warmup("Jumping jacks 3 min, wrist prep, 10 bodyweight squats, 10 hip hinges"),
            lowerPrimer(),
            handstandBlock(3, "5 minutes before the legs. A straight-arm wall hold, light on the elbows. Stop when the line goes loose"),
            mk(
                "Cyclist Squat", 4, "12-20", kind = MAIN, weighted = true, rest = 150, rir = "0-1",
                note = "Stands in for the hack squat. Heels on a thick book, feet close, knees far forward, dumbbells at the sides, 3 s down",
            ),
            mk(
                "Reverse Nordic", 3, "8-15", kind = ACC, rest = 90, rir = "0-1",
                note = "Stands in for the leg extension. Kneel on a cushion, body straight, lean back from the knees, come back up",
            ),
            mk(
                "Sliding Leg Curl", 3, "8-15", kind = ACC, rest = 90, rir = "0-1",
                note = "Stands in for the leg curl. Heels on a towel, hips up, slide out slowly. One leg once 15 is easy",
            ),
            mk(
                "Single-Leg Calf Raise", 4, "12-20", kind = ACC, weighted = true, rest = 60, rir = "0-1",
                note = "On a stair edge, dumbbell in the same hand. 2 s pause in the stretch",
            ),
            mk(
                "Reverse Crunch", 3, "10-20", kind = CORE, rest = 90, rir = "1",
                note = "Stands in for the leg raise. Hold the bench or a stair, curl the hips off the floor, 3 s down",
            ),
            mk(
                "Lateral Raise", 3, "12-20", kind = ACC, weighted = true, rest = 60, rir = "0-1",
                note = "Lean away from the door frame. Last set to failure",
            ),
            shrugs(),
        ),
    ),
    DayKey.FRIDAY to DayPlan(
        key = DayKey.FRIDAY, title = "Upper B · Home", focus = "Dumbbells only: handstand, HSPU, incline press, pullover, delts, arms",
        exercises = listOf(
            warmup("Jumping jacks 3 min, wrist prep 3 min, 10 scapular push-ups"),
            upperPrimer(),
            handstandBlock(5, "10 minutes while fresh. Stop when the line goes loose, never to failure"),
            mk(
                "Handstand Push-Up", 3, "3-6", kind = MAIN, rest = 150, rir = "1-2",
                note = "Before any other pressing. Head to a cushion, neutral neck, no arch in the lower back. The one HSPU day",
            ),
            mk(
                "Incline Dumbbell Press", 4, "8-15", kind = ACC, weighted = true, rest = 150, rir = "0-1",
                note = "Bench at 30 degrees, 3 s down. At 16 kg the app adds reps, then slow reps, then half reps",
            ),
            mk(
                "Incline Dumbbell Fly", 3, "10-15", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Bench at 30 degrees, 2 s in the stretch, slight bend in the elbows",
            ),
            mk(
                "Straight-Arm Pullover", 3, "12-20", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Stands in for the pulldown. Across the bench, elbows in, 2 s pause behind the head",
            ),
            mk(
                "Lateral Raise", 4, "12-20", kind = ACC, weighted = true, rest = 60, rir = "0-1",
                note = "One arm, lean away from the door frame. Last set to failure",
            ),
            mk(
                "Dumbbell Skull Crusher", 3, "12-20", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Stands in for the EZ bar. Lying on the bench, lower beside the head, elbows still",
            ),
            mk(
                "Incline Dumbbell Curl", 4, "10-15", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Lean back so the arm hangs behind you. Slow lower, full stretch",
            ),
            mk(
                REAR_DELT_FLY, 3, "15-20", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Stands in for the cable rear delt fly. Seated, chest on the thighs, arms long, sweep wide",
            ),
        ),
    ),
    DayKey.SATURDAY to DayPlan(
        key = DayKey.SATURDAY, title = "Lower B · Home", focus = "Dumbbells only: handstand, rows, hollow hold, single-leg hinge, split squat, calves, abs",
        exercises = listOf(
            warmup("Jumping jacks 3 min, wrist prep, 10 bodyweight squats, 10 hip hinges"),
            lowerPrimer(),
            handstandBlock(3, "5 minutes, first thing. Stop when the line goes loose, never to failure"),
            mk(
                ONE_ARM_ROW, 3, "10-20", kind = ACC, weighted = true, rest = 120, rir = "0-1",
                note = "Stands in for the muscle-up's pull. Pull hard and fast, lower for 3 s",
            ),
            skillHold(
                "Hollow Body Hold", 3, "30", rest = 60, kind = CORE,
                note = "Stands in for the front lever. Lower back pressed down. Stop when the back lifts",
            ),
            mk(
                "Single-Leg Romanian Deadlift", 3, "8-15", kind = MAIN, weighted = true, rest = 120, rir = "1",
                note = "Stands in for the Romanian deadlift. Per side, two dumbbells, standing on the bottom stair. Slow down into the stretch",
            ),
            mk(
                "Bulgarian Split Squat", 3, "8-15", kind = ACC, weighted = true, rest = 120, rir = "0-1",
                note = "Per leg, dumbbells in both hands, rear foot on the bench. Deep stretch",
            ),
            mk(
                "Sliding Leg Curl", 3, "8-15", kind = ACC, rest = 90, rir = "0-1",
                note = "Stands in for the leg curl. Heels on a towel, hips up, slide out slowly",
            ),
            mk(
                "Reverse Nordic", 2, "8-15", kind = ACC, rest = 90, rir = "0-1",
                note = "Stands in for the leg extension. Body straight, lean back from the knees",
            ),
            mk(
                "Single-Leg Calf Raise", 4, "12-20", kind = ACC, weighted = true, rest = 60, rir = "0-1",
                note = "On a stair edge, dumbbell in the same hand. 2 s pause in the stretch",
            ),
            mk(
                "Weighted Crunch", 3, "10-20", kind = CORE, weighted = true, rest = 90, rir = "1",
                note = "Stands in for the cable crunch. Lie over a rolled towel, dumbbell on the chest, curl the ribs down",
            ),
            mk(
                "Lateral Raise", 3, "12-20", kind = ACC, weighted = true, rest = 60, rir = "0-1",
                note = "Fifth delt day. Last set to failure",
            ),
            mk(
                "Incline Dumbbell Curl", 3, "10-15", kind = ACC, weighted = true, rest = 90, rir = "0-1",
                note = "Stands in for the cable curl. Arm hangs behind you, full stretch",
            ),
            shrugs(),
        ),
    ),

)

// ─── DELOAD (1 week) ──────────────────────────────────────────────────────

/**
 * Warm-ups, the handstand block and the ring support hold pass through at full
 * sets - none of them is what made the deload necessary. The levers and
 * cross holds are cut like any other load. Keys are already normalised, which
 * is what norm(ex.name) is compared against.
 */
private val KEEP_IN_FULL = setOf("chesttowallhandstand", "quickwarmup", "upperprimer", "lowerprimer", "ringsupporthold", "rtosupporthold")

/**
 * Derived from the build week, never hand-written: the same movements at the
 * same LOADS, roughly 55% of the sets. Fewer sets, not lighter ones, is the
 * point of a deload.
 *
 * Every exercise gets a fresh id so the two phases never share one - planId is
 * how a live session maps a set back to its slot, and a shared id would write
 * build reps into the deload slot.
 */
fun deloadDays(build: Map<DayKey, DayPlan>): Map<DayKey, DayPlan> {
    val out = LinkedHashMap<DayKey, DayPlan>(DayKey.ORDER.size)
    DayKey.ORDER.forEach { d ->
        val day = build[d] ?: return@forEach
        out[d] = day.copy(
            // A rest day keeps its focus verbatim: "Off ... · deload" reads as
            // though there were something to deload.
            focus = if (day.rest) day.focus else day.focus?.let { "$it · deload" },
            exercises = day.exercises.map { ex ->
                if (norm(ex.name) in KEEP_IN_FULL) ex.copy(id = eid())
                // Fewer sets AND further from failure: the deload is for
                // recovering, so nothing in it is taken closer than 3 reps.
                // A deload has no max-reps set, so the bodyweight finisher goes too.
                else ex.copy(id = eid(), sets = maxOf(1L, jsRound(ex.sets * 0.55)).toInt(), rir = ex.rir?.let { "3+" }, bwFinisher = false)
            },
        )
    }
    return out
}

// ─── The program ──────────────────────────────────────────────────────────

/** Bump on every plan revision. Must track WorkoutProgram's own `version` field. */
const val PROGRAM_VERSION = 39

/**
 * Brings a program already sitting in Room up to PROGRAM_VERSION, ported from
 * the dashboard's normalizeProgram. What survives a migration is exactly what
 * is genuinely the user's: when the cycle started, a pinned phase, their
 * per-exercise notes, and which days are already ticked. The days themselves
 * are always rebuilt from the current BUILD_DAYS, because there is no
 * field-by-field migration for "the exercises changed" - the stored days ARE
 * the thing that changed. A program already on PROGRAM_VERSION is returned
 * untouched, so this is safe to call on every launch.
 */
fun normalizeProgram(stored: WorkoutProgram): WorkoutProgram {
    if (stored.version >= PROGRAM_VERSION) return stored
    val fresh = buildDefaultProgram(stored.cycleStartDate)
    return fresh.copy(
        cycleStartDate = stored.cycleStartDate,
        phaseOverride = stored.phaseOverride,
        completedDates = stored.completedDates,
        exerciseNotes = stored.exerciseNotes
            .let { if (stored.version < 25) renameKeys(it, V25_RENAMES) else it }
            .let { if (stored.version < 26) renameKeys(it, V26_RENAMES) else it }
            .let { if (stored.version < 28) renameKeys(it, V28_RENAMES) else it }
            .let { if (stored.version < 32) renameKeys(it, V32_RENAMES) else it },
        // v21 replaced every day, so an order dragged for the old days would
        // shuffle the new ones. It starts from the plan's order again.
        exerciseOrder = (if (stored.version < 21) stored.exerciseOrder - V21_DROPPED_ORDERS else stored.exerciseOrder)
            .let { order -> if (stored.version < 25) order.mapValues { (_, names) -> names.map { V25_RENAMES[it] ?: it } } else order }
            .let { order -> if (stored.version < 26) order.mapValues { (_, names) -> names.map { V26_RENAMES[it] ?: it }.distinct() } else order }
            .let { order -> if (stored.version < 27) order.mapValues { (day, names) -> if (day == "upperc") names.map { if (it == "lateralraise") "cablelateralraise" else it }.distinct() else names } else order }
            .let { order -> if (stored.version < 28) order.mapValues { (_, names) -> names.map { V28_RENAMES[it] ?: it }.distinct() } else order }
            .let { order -> if (stored.version < 32) order.mapValues { (_, names) -> names.map { V32_RENAMES[it] ?: it }.distinct() } else order }
            // v31: a new lift is slotted after its plan neighbour, which in a day he already
            // dragged around may not be the end. The shrugs are the LAST lift of the day, so
            // they are appended to any saved order for those days once.
            .let { order ->
                if (stored.version < 31) order.mapValues { (day, names) ->
                    if (day in V31_SHRUG_ORDERS && SHRUG_KEY !in names) names + SHRUG_KEY else names
                } else order
            },
    )
}

private const val SHRUG_KEY = "dumbbellshrug"

/** The saved-order keys (norm of the day title) of the three neck days, gym and home twin. */
private val V31_SHRUG_ORDERS: Set<String> =
    listOf("Upper C", "Lower A", "Lower B").flatMap { listOf(it, "$it · Home") }.map { norm(it) }.toSet()

// v27: Monday's dumbbell lateral raise became the cable raise. Only Upper C's saved
// order moves (the key is the day title); the home twin keeps the dumbbell raise.

/**
 * v25 renamed three plan lifts: the ring muscle-up became the muscle-up, the
 * Romanian deadlift a dumbbell lift, the seated leg curl a lying one. His
 * dragged order and his own notes are keyed by the old names, so they move
 * to the new ones once, on the way up.
 */
private val V25_RENAMES = mapOf(
    "ringmuscleup" to "muscleup",
    "romaniandeadlift" to "dumbbellromaniandeadlift",
    "seatedlegcurl" to "lyinglegcurl",
)

/**
 * v26: the reverse pec deck became a dumbbell rear delt fly at the gym, and the
 * home "Rear Delt Raise" (the same lift) took the same name so both share one
 * history (domain/Aliases.kt reads the old logs under it).
 */
private val V26_RENAMES = mapOf(
    "reversepecdeck" to "reardeltfly",
    "reardeltraise" to "reardeltfly",
)

/**
 * v28 (2026-11-04), his ask after Wednesday's session: the chest-supported row
 * is named for the machine he does it on, and the overhead cable extension is a
 * dumbbell extension. His order and notes follow both to the new names.
 */
private val V28_RENAMES = mapOf(
    "chestsupportedrow" to "machinechestsupportedrow",
    "overheadcabletricepsextension" to "dumbbelloverheadtricepsextension",
)

/**
 * v32 (2026-11-21), his ask: the lying leg curl became the standing single-leg
 * curl on Thursday and Saturday. His order and notes follow it. The lying
 * curl's history is NOT carried over: it was both legs at once, this is one.
 */
private val V32_RENAMES = mapOf(
    "lyinglegcurl" to "standingsinglelegcurl",
)

private fun renameKeys(notes: Map<String, String>, renames: Map<String, String>): Map<String, String> =
    notes.entries.associate { (k, v) -> (renames[k] ?: k) to v }

/** The pre-v21 day titles whose saved orders v21 drops. Routines never had one. */
private val V21_DROPPED_ORDERS = setOf("upperhorizontal", "ringsevo", "lower", "uppervertical", "fullbody")

/**
 * The day's exercises in the order he saved for it, if any. Anything not in
 * the saved list keeps its relative plan order and goes after the saved ones.
 */
fun orderedExercises(program: WorkoutProgram, day: DayPlan): List<PlannedExercise> =
    keepSupersetsTogether(savedOrder(program, day), day.exercises)

/**
 * v26: A SUPERSET IS ONE BLOCK. Its lifts sit together, in plan order, where
 * the first of them sits in his saved order. A drag that split a pair, or an
 * order saved before the pairs existed (Friday's fly moved after the
 * pulldown), would otherwise put A2 three rows away from A1.
 */
fun keepSupersetsTogether(list: List<PlannedExercise>, plan: List<PlannedExercise>): List<PlannedExercise> {
    val planIndex = plan.withIndex().associate { it.value.id to it.index }
    val out = ArrayList<PlannedExercise>(list.size)
    val placed = HashSet<String>()
    for (ex in list) {
        if (ex.id in placed) continue
        val group = ex.ssGroup
        val block = if (group == null) listOf(ex) else list.filter { it.ssGroup == group }.sortedBy { planIndex[it.id] ?: Int.MAX_VALUE }
        block.forEach { out += it; placed += it.id }
    }
    return out
}

private fun savedOrder(program: WorkoutProgram, day: DayPlan): List<PlannedExercise> {
    val saved = program.exerciseOrder[norm(day.title)] ?: return day.exercises
    val rank = saved.withIndex().associate { it.value to it.index }
    // His saved order for everything he has ordered before.
    val out = day.exercises.filter { norm(it.name) in rank }.sortedBy { rank.getValue(norm(it.name)) }.toMutableList()
    // A NEW exercise (a plan revision) goes straight after the exercise it
    // follows in the plan, not to the end: an incline press added after the
    // pull-ups belongs there, not after the curls.
    day.exercises.forEachIndexed { i, ex ->
        if (norm(ex.name) in rank) return@forEachIndexed
        val prev = day.exercises.subList(0, i).lastOrNull { p -> out.any { it.id == p.id } }
        val at = if (prev == null) 0 else out.indexOfFirst { it.id == prev.id } + 1
        out.add(at, ex)
    }
    return out
}

/**
 * BUILD_DAYS is shared by reference across every program built in a process, so
 * the build exercise ids are stable per run while the deload ones are minted
 * fresh on each call. That is exactly what the dashboard does, and anything
 * keyed on a planId has to tolerate it.
 */
fun buildDefaultProgram(cycleStartDate: Long): WorkoutProgram = WorkoutProgram(
    version = PROGRAM_VERSION,
    cycleStartDate = weekStart(cycleStartDate),
    phaseOverride = null,
    completedDates = emptyMap(),
    exerciseNotes = emptyMap(),
    phases = mapOf(
        PhaseKey.BUILD to PhasePlan(
            key = PhaseKey.BUILD,
            label = "Build",
            short = "Build",
            weeks = 5,
            accent = "#FF7A00",
            blurb = "Five days at the gym: upper, lower, upper, lower, upper. Skills first, then delts, arms, upper chest and lats at priority volume. 5 weeks.",
            days = BUILD_DAYS,
            homeDays = HOME_DAYS,
        ),
        PhaseKey.DELOAD to PhasePlan(
            key = PhaseKey.DELOAD,
            label = "Deload",
            short = "Deload",
            weeks = 1,
            accent = "#06b6d4",
            blurb = "Same lifts, same weights, about half the sets. Stop every set 3 reps short. An easy 1 km, easy Muay Thai.",
            days = deloadDays(BUILD_DAYS),
            homeDays = deloadDays(HOME_DAYS),
        ),
    ),
)

// ─── Phase cycle math ─────────────────────────────────────────────────────

private const val WEEK_MS = 604_800_000L
private const val BUILD_WEEKS = 5
private const val CYCLE_WEEKS = 6 // 5 build + 1 deload

/**
 * The cycleStartDate under which [getActivePhase] reads week [weekInCycle] of cycle
 * [cycleNumber] during the week that holds [dateMs]. The inverse of the math below.
 *
 * Used once on a fresh install: every synced session carries its cycle position, but
 * the start date never leaves the phone, so a new phone would otherwise begin at week 1
 * of cycle 1 while the old one is weeks further on. Calendar steps, like weekStart, so a
 * DST change in between cannot shift the Monday.
 */
fun cycleStartFor(dateMs: Long, weekInCycle: Int, cycleNumber: Int): Long {
    val weeksBefore = (maxOf(1, cycleNumber) - 1) * CYCLE_WEEKS + (weekInCycle.coerceIn(1, CYCLE_WEEKS) - 1)
    val c = Calendar.getInstance()
    c.timeInMillis = weekStart(dateMs)
    c.add(Calendar.DAY_OF_MONTH, -7 * weeksBefore)
    return c.timeInMillis
}

fun getActivePhase(program: WorkoutProgram, now: Long): ActivePhaseInfo {
    // The real elapsed-week math runs first and ALWAYS. Pinning a phase changes
    // WHICH plan gets run, it never restarts the clock, so weekInCycle and
    // cycleNumber stay true under an override too.
    //
    // floor() on a Double rather than Long division: Kotlin truncates toward
    // zero, so a `now` before the start date would round the wrong way. The
    // clamp is what makes anything before the start read as week 1 of cycle 1
    // instead of wrapping backwards into a phantom cycle 0.
    val raw = floor((now - program.cycleStartDate).toDouble() / WEEK_MS)
    val elapsed = maxOf(0L, raw.toLong())
    val weekInCycle = (elapsed % CYCLE_WEEKS).toInt() + 1 // 1..6
    val cycleNumber = (elapsed / CYCLE_WEEKS).toInt() + 1

    val pinned = program.phaseOverride
    if (pinned != null) {
        // A pinned phase keeps counting, wrapped through that phase's own
        // length, so a 1-week deload never reads "week 4/1".
        val weeks = maxOf(1, program.phases[pinned]?.weeks ?: 1)
        return ActivePhaseInfo(
            phase = pinned,
            weekInCycle = weekInCycle,
            weekInPhase = (elapsed % weeks).toInt() + 1,
            totalInPhase = weeks,
            cycleNumber = cycleNumber,
            isOverride = true,
        )
    }
    if (weekInCycle <= BUILD_WEEKS) {
        return ActivePhaseInfo(PhaseKey.BUILD, weekInCycle, weekInCycle, BUILD_WEEKS, cycleNumber, false)
    }
    return ActivePhaseInfo(PhaseKey.DELOAD, weekInCycle, 1, 1, cycleNumber, false)
}

// ─── The end-of-block max test (v20) ──────────────────────────────────────

/**
 * Wednesday of the last build week. Tuesday is fully off, so it is the
 * freshest day of the week, and the deload right after it soaks up the
 * all-out sets.
 */
val MAX_TEST_DAY = DayKey.WEDNESDAY

/**
 * One all-out set each. Their own names, so each test keeps its own record
 * and never feeds a working lift's progression. Fixed ids rather than eid():
 * the test is not stored in the program, so a minted id would change between
 * launches and a live session could not find its slot again.
 */
val MAX_TESTS: List<PlannedExercise> = listOf(
    PlannedExercise(
        id = "ex_maxtest_pullup", name = "Max Pull-Up Test", sets = 1, reps = "Max", kind = ExerciseKind.MAIN, rest = 180, rir = "0",
        note = "One all-out set. Dead hang at the bottom, chin over the bar, no kip. The set ends at the first unclean rep",
    ),
    // v21: on the gym's dip bars. No test had been run on rings yet, so the
    // rename costs no history. The first number to beat still comes from his
    // ring dips.
    PlannedExercise(
        id = "ex_maxtest_dip", name = "Max Dip Test", sets = 1, reps = "Max", kind = ExerciseKind.MAIN, rest = 180, rir = "0",
        note = "One all-out set on the bars. Shoulders below the elbows, lock out at the top. The set ends at the first short rep",
    ),
    PlannedExercise(
        id = "ex_maxtest_pushup", name = "Max Push-Up Test", sets = 1, reps = "Max", kind = ExerciseKind.MAIN, rest = 180, rir = "0",
        note = "One all-out set on the floor. Chest to the floor, body straight. The set ends when the hips sag",
    ),
)

/** Where a test with no history of its own takes its first number to beat. */
fun maxTestBase(name: String): String? = when (norm(name)) {
    "maxpulluptest" -> PULL_UP
    "maxdiptest", "maxringdiptest" -> RING_DIP
    "maxpushuptest" -> "Push-Up"
    else -> null
}

fun isMaxTest(name: String): Boolean = maxTestBase(name) != null

/** The heavy compounds the test takes the place of, so the elbows are not loaded twice that day. */
// v38: the Wednesday muscle-up too, so the pull-up test is run fresh.
private val REPLACED_BY_TEST = setOf("handstandpushup", "weightedpullup", "weighteddip", "muscleup")

/** The day with the tests straight after the warm-up and handstand block, while fresh. */
fun maxTestDay(day: DayPlan): DayPlan {
    val kept = day.exercises.filter { norm(it.name) !in REPLACED_BY_TEST }
    val at = kept.indexOfLast { it.kind == ExerciseKind.WARMUP || norm(it.name) == "chesttowallhandstand" } + 1
    return day.copy(
        focus = listOfNotNull("Max-rep test", day.focus).joinToString(" · "),
        exercises = kept.take(at) + MAX_TESTS + kept.drop(at),
    )
}

/**
 * THE DAY AS IT RUNS IN A GIVEN WEEK. Every place that turns a day into a
 * session or a list reads it through here, so the test day shows the same on
 * Home, in the runner and in the reminder. The title never changes: history,
 * ticks and the saved order all key off it.
 */
fun dayFor(
    program: WorkoutProgram,
    phase: PhaseKey,
    dayKey: DayKey,
    weekInCycle: Int,
    venue: Venue = Venue.GYM,
): DayPlan? {
    val plan = program.phases[phase] ?: return null
    // v21: the home twin when he picked home for the day. A day with no twin
    // (a rest day) is the same wherever he is.
    if (venue == Venue.HOME) plan.homeDays[dayKey]?.let { return it }
    val day = plan.days[dayKey] ?: return null
    // The test needs a bar and rings, so it only ever runs at the gym. At home
    // the test day is the ordinary home twin, and the test waits for the gym.
    val testWeek = phase == PhaseKey.BUILD && weekInCycle == BUILD_WEEKS
    return if (testWeek && dayKey == MAX_TEST_DAY && !day.isRest) maxTestDay(day) else day
}

/** True when the day has a home twin to switch to. */
fun hasHomeTwin(program: WorkoutProgram, phase: PhaseKey, dayKey: DayKey): Boolean =
    program.phases[phase]?.homeDays?.get(dayKey)?.isRest == false

// ─── Core stat groups for the Progress charts ─────────────────────────────

data class CoreStat(val key: String, val label: String, val match: (String) -> Boolean)

/** Order is the display order. Every predicate runs on norm(name). */
val CORE_STATS: List<CoreStat> = listOf(
    // Bodyweight pull-ups only. norm("Weighted Pull-Up") is "weightedpullup"
    // and contains "pullup", so these two exclusions are the only thing keeping
    // this stat and the next from counting the same set twice.
    CoreStat("pullup", "Pull-Up") { n ->
        val k = norm(n)
        k.contains("pullup") && !k.contains("weighted") && !k.contains("muscleup")
    },
    CoreStat("weightedpullup", "Weighted Pull-Up") { n -> norm(n).contains("weightedpullup") },
    // The "support" exclusion keeps a support-hold spelling out of dip volume.
    CoreStat("dip", "Dip") { n ->
        val k = norm(n)
        k.contains("dip") && !k.contains("support")
    },
    CoreStat("muscleup", "Muscle-Up") { n -> norm(n).contains("muscleup") },
    // Exact match on the bodyweight "Squat" plus any back squat spelling.
    // contains("squat") would swallow the Bulgarian split squat as well.
    CoreStat("squat", "Squat") { n ->
        val k = norm(n)
        k == "squat" || k.contains("backsquat")
    },
    // v21: the gym week's quad lift and the upper chest press.
    CoreStat("hacksquat", "Hack Squat") { n -> norm(n) == "hacksquat" },
    CoreStat("rdl", "Romanian DL") { n ->
        val k = norm(n)
        k == "dumbbellromaniandeadlift"
    },
    CoreStat("incline", "Incline Press") { n ->
        val k = norm(n)
        k.contains("incline") && k.contains("press")
    },
    CoreStat("ohp", "Overhead Press") { n -> norm(n).contains("overheadpress") },
    CoreStat("lateralraise", "Lateral Raise") { n -> norm(n).contains("lateralraise") },
)

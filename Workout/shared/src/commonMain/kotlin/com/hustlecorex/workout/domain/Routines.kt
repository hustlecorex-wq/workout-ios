package com.hustlecorex.workout.domain

/**
 * SHORT GUIDED ROUTINES that live on the week tracker rather than in the lifting
 * plan: the neck session and the mobility routine. Tapping one on Home opens the
 * same sheet runner the lifting days use, and finishing it ticks the item.
 *
 * They log as ordinary "Workout" rows so the history, the trend chips and the
 * load suggestions all work on them for free. The TITLE is what tells them apart
 * from a lifting day: Home decides "was today lifted" by the day's own title, so
 * a neck session can never tick off a Friday leg day by accident. ROUTINE_TITLES
 * is the list anything else needs to filter them with.
 */
data class Routine(
    val id: String,
    val title: String,
    val focus: String,
    val exercises: List<PlannedExercise>,
)

private fun rx(
    name: String,
    sets: Int,
    reps: String,
    note: String,
    weighted: Boolean = false,
    timed: Boolean = false,
    rest: Int = 45,
) = PlannedExercise(
    // Stable ids, not eid(): a live routine session maps a set back to its slot
    // by planId, and a routine is rebuilt from this table on every start.
    id = "rt_" + norm(name),
    name = name,
    sets = sets,
    reps = reps,
    note = note,
    kind = if (timed) ExerciseKind.CORE else ExerciseKind.ACCESSORY,
    weighted = weighted,
    timed = timed,
    rest = rest,
)

/**
 * THE NECK SESSION. About 10 minutes, three times a week (Thu, Sat, Mon).
 *
 * Why this shape:
 *   - Neck muscle does not grow from compound lifting alone. Conley 1997: 12
 *     weeks of squats, deadlifts and rows grew no neck muscle, while adding
 *     3 x 10 head extensions 3 days a week grew it about 13% and extension
 *     strength 34%.
 *     https://link.springer.com/content/pdf/10.1007/s004210050186.pdf
 *   - All four directions are trained, because a Muay Thai clinch and a punch
 *     load the neck from the front, the back and the sides.
 *   - Higher reps (12-20) with a plate or a towel, never heavy singles. The
 *     neck responds well to reps, and a heavy neck set is the one set in the
 *     week that is not worth the risk.
 *   - v31: the shrugs are NOT here any more. They need dumbbells heavier than
 *     the ones at home, so they close Monday's, Thursday's and Saturday's
 *     lifting sessions at the gym (and their home twins), and this routine is
 *     the plate-and-towel work he does at home.
 * Two sets a direction per session is six a week per direction, inside the
 * 10-plus weekly sets the hypertrophy research favours once the shrugs and the
 * heavy pulls are counted.
 */
val NECK_ROUTINE = Routine(
    id = "neck",
    title = "Neck Session",
    focus = "Flexion, extension, sides",
    exercises = listOf(
        rx(
            "Lying Neck Flexion", 2, "12-20", weighted = true, rest = 45,
            note = "On your back, head off the end of a bench, plate on a folded towel on the forehead. Chin to chest, slow",
        ),
        rx(
            "Lying Neck Extension", 2, "12-20", weighted = true, rest = 45,
            note = "Face down, head off the bench, plate on a towel on the back of the head. Look up, slow lower",
        ),
        rx(
            "Side-Lying Neck Raise", 2, "12-15", weighted = true, rest = 30,
            note = "Reps PER SIDE. On your side, head off the bench, ear to shoulder. Light plate or none",
        ),
    ),
)

/**
 * MOBILITY (v34, 2026-11-23): Flexibility and Neck & Posture merged into one
 * routine at his ask, about 24 minutes, Mon, Fri and Sun straight after the
 * sauna while warm. Mon and Fri also carry a 6 minute primer, so no day goes
 * past 30 minutes of mobility.
 *
 * Neck and shoulder blades first (deep neck flexor endurance, the tuck then
 * look up for the neck he feels is straight, lower traps for the shoulders he
 * wants set back), then the stretches for what he said is tight: psoas and
 * lower back, the straddle, the hamstrings, the lats that make the back arch
 * overhead, a left shoulder far worse than the right, and the chest. Each tight
 * area gets 2.5 to 3 minutes a session, 7.5 to 9 a week, most of the gain the
 * 10 minute ceiling gives (Mobility.kt has the source). One-sided stretches
 * alternate sides set by set, so every set is one timed hold. Stretch times
 * never grow: past the dose more time buys nothing, depth is the progress.
 * The chin tuck hold does grow, 20 s to 45 s.
 *
 * Out since v33: neck turns, dead bug (the Upper Primer's hollow hold drills the
 * same ribs-down overhead line), frog, behind-back shoulder, open book, 90/90
 * hold, side bend, calf stretch. Those areas are not on his list, or the
 * primers already move them.
 */
val MOBILITY_ROUTINE = Routine(
    id = "mobility",
    title = "Mobility",
    focus = "Neck, shoulder blades, hips, straddle, lats, shoulders",
    exercises = listOf(
        rx("Chin Tuck Hold", 2, "20", timed = true, rest = 10, note = "Head 2 to 3 cm up, chin tucked. Stop when the chin pokes up"),
        rx("Chin Tuck and Look Up", 1, "8", rest = 10, note = "Tuck first, then look up slowly. Stop if an arm tingles"),
        rx("Prone Y Raise", 2, "10", rest = 15, note = "Shoulder blades down and back first, 2 s hold at the top"),
        rx("Couch Stretch", 4, "75", timed = true, rest = 10, note = "Sets alternate sides: left, right, left, right. Glute squeezed the whole time"),
        rx("Straddle Fold", 2, "90", timed = true, rest = 10, note = "Knees up, walk the hands forward with a flat back. Last 15 s: hands up"),
        rx("Pike Fold", 2, "75", timed = true, rest = 10, note = "Fold from the hips, chest to knees. Last 15 s: heel lifts"),
        rx("Bench Lat Stretch", 2, "75", timed = true, rest = 10, note = "Elbows on the bench, sit back, ribs tucked. Last 10 s: press and sink"),
        rx("Towel Shoulder Stretch", 2, "40", timed = true, rest = 10, note = "Set 1 right arm on top, set 2 left. 20 s pull up, 20 s pull down"),
        rx("Sleeper Stretch", 3, "30", timed = true, rest = 10, note = "Sets 1 and 3 left, set 2 right. Stretch, never a pinch"),
        rx("Corner Pec Stretch", 1, "60", timed = true, rest = 10, note = "Forearms on the walls at shoulder height, step through"),
    ),
)

val ROUTINES: List<Routine> = listOf(NECK_ROUTINE, MOBILITY_ROUTINE)

/**
 * "posture" was the daily Neck & Posture routine until v34. An untouched one
 * left open across the update is rebuilt as the merged Mobility routine, which
 * holds all of its exercises that are still in the plan.
 */
fun routineById(id: String?): Routine? =
    ROUTINES.firstOrNull { it.id == id } ?: if (id == "posture") MOBILITY_ROUTINE else null

/** Which routine a week-tracker item opens, by its kind. */
fun routineForActivity(kind: String): Routine? = when (kind) {
    "neck" -> NECK_ROUTINE
    "mobility", "posture" -> MOBILITY_ROUTINE
    else -> null
}

/**
 * norm()ed titles of logs that are routines, not lifting days. The old titles
 * stay so those logs still never count as a lifting day: "Mobility Routine"
 * (before 2026-11-22), "Flexibility" and "Neck & Posture" (2026-11-22 to v34).
 */
val ROUTINE_TITLES: Set<String> =
    ROUTINES.map { norm(it.title) }.toSet() + listOf("Mobility Routine", "Flexibility", "Neck & Posture").map { norm(it) }

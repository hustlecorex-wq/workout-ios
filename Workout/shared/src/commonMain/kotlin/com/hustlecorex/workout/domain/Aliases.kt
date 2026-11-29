package com.hustlecorex.workout.domain

/**
 * EXERCISES THAT WERE RENAMED, AND THE HISTORY THAT GOT STRANDED BEHIND.
 *
 * History is matched on norm(name), exact key, never a substring - a substring
 * matcher would happily decide "Dip" and "Weighted Dip" are the same lift, and
 * that is a decision nobody made. The cost of being exact is that renaming an
 * exercise in the program silently orphans every session logged under the old
 * name: the lift shows "First time - set a baseline" while months of real sets
 * sit in the database under a name nothing looks up any more.
 *
 * Two of those are real in this log, and both are the SAME movement under a
 * different label rather than a different movement:
 *
 *   "Back Squat (Heavy)" -> "Back Squat"
 *       9 sessions at 70-90 kg. The parenthetical was a programming note, not
 *       a different lift, and the 2 sessions logged as plain "Back Squat" sit
 *       in the same 60-80 kg band.
 *
 *   "Ring Muscle-Up" (and its Negative, Jumping and Strict levels) -> the same
 *       name without "Ring" (v25)
 *       He swapped the ring muscle-up for the normal one on the bar. The 16
 *       old "Muscle-Up" sessions at 1-5 kg on the belt already used the plain
 *       name, and the ring sessions are the same skill, so they all read as
 *       one history. The ladder re-places him anyway.
 *
 * WHAT IS DELIBERATELY NOT ALIASED, because guessing here would corrupt the
 * numbers rather than rescue them:
 *
 *   "Dip" (14 sessions at 15 kg) is NOT folded into "Weighted Dip" (30 kg) or
 *   "Ring Dip". The program now carries both, the loads are nowhere near each
 *   other, and quietly merging them would hand the progression rule a 15 kg
 *   "last time" for a lift last done at 30.
 *
 *   "Push-Up" and "Weighted Push-Up" are NOT folded into "Ring Push-Up". Rings
 *   are a different movement, not a relabelled one.
 *
 *   "Bicep Curl" is NOT folded into "Ring Curl". Same reasoning.
 *
 * This runs on READ, never on import. The rows in Supabase keep the names they
 * were logged under, so nothing here can rewrite training history - it only
 * changes which bucket the app reads it into.
 */
private val HISTORY_ALIASES: Map<String, String> = mapOf(
    norm("Back Squat (Heavy)") to "Back Squat",
    // v25: the ring muscle-up became the normal muscle-up.
    norm("Ring Muscle-Up Negative") to "Muscle-Up Negative",
    norm("Jumping Ring Muscle-Up") to "Jumping Muscle-Up",
    norm("Ring Muscle-Up") to "Muscle-Up",
    norm("Strict Ring Muscle-Up") to "Strict Muscle-Up",
    // v26: the home "Rear Delt Raise" is the same dumbbell lift as the gym's new
    // rear delt fly, so its sessions start the fly from a real load.
    norm("Rear Delt Raise") to "Rear Delt Fly",
    // v28: the same row on the same machine, now named for it. 30 kg carries over.
    norm("Chest-Supported Row") to "Machine Chest-Supported Row",
    // v28: the old home lift is the gym's new extension, both hands on one dumbbell
    // (16 kg x 13 in October). The cable extension's 12 kg is a stack number and
    // stays behind under its own name.
    norm("Overhead Triceps Extension") to "Dumbbell Overhead Triceps Extension",
)

/**
 * The name an old logged exercise should be read as today. Returns the input
 * unchanged when there is no alias, which is the case for all but a handful.
 */
fun aliasExerciseName(name: String): String = HISTORY_ALIASES[norm(name)] ?: name

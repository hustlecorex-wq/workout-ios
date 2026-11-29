package com.hustlecorex.workout.domain

/**
 * THE CORE LIFTS ON HOME: the handful of numbers that say whether the body is
 * getting stronger, read straight off the log.
 *
 * Each tile shows what was LAST done (the working set to beat next time), not
 * an all-time record: the record lives in Progress, and the question on Home
 * is "where am I now". The trend chip says which way it is moving.
 */
data class CoreLiftSpec(val label: String, val match: (String) -> Boolean)

// v21: the gym week's main lift per pattern. The back squat and the overhead
// press left the plan, so their tiles would have frozen on old numbers.
val HOME_CORE_LIFTS: List<CoreLiftSpec> = listOf(
    CoreLiftSpec("Weighted Pull-Up") { it == "weightedpullup" },
    CoreLiftSpec("Weighted Dip") { it == "weighteddip" },
    CoreLiftSpec("Hack Squat") { it == "hacksquat" },
    CoreLiftSpec("Incline Dumbbell Press") { it == "inclinedumbbellpress" },
    CoreLiftSpec("Cable Lateral Raise") { it == "cablelateralraise" },
    CoreLiftSpec("Handstand Push-Up") { ladderFor(it)?.id == "hspu" },
)

data class CoreLift(
    val label: String,
    /** trendKey of the exercise shown, for opening it in Progress. */
    val key: String,
    /** The exercise as last logged, e.g. a ladder level's name. */
    val name: String,
    val mode: LoadMode,
    /** "28 kg x 3", "15 reps", "40 s". */
    val headline: String,
    /** Estimated 1RM in kg where it can be trusted, counting body mass on calisthenics. */
    val e1rm: Double?,
    val trend: ExerciseTrend?,
    val lastDate: String,
)

fun coreLifts(logs: List<ActivityLog>, trends: Map<String, ExerciseTrend>): List<CoreLift> {
    val workouts = logs.filter { it.activityType == "Workout" }
        .sortedWith(compareByDescending<ActivityLog> { it.date }.thenByDescending { it.createdAt })
    return HOME_CORE_LIFTS.mapNotNull { spec ->
        for (log in workouts) {
            val ex = logExercises(log).firstOrNull { spec.match(norm(it.name)) && it.sets.any { s -> s.completed && s.reps > 0 } }
                ?: continue
            val done = ex.sets.filter { it.completed && it.reps > 0 }
            val mode = loggedMode(ex)
            val key = trendKey(ex.name, mode)
            val headline: String
            var e1rm: Double? = null
            if (ex.timed) {
                headline = "${done.maxOf { it.secs?.takeIf { s -> s > 0 } ?: it.reps }} s"
            } else if (mode == LoadMode.MACHINE) {
                val work = done.maxOf { it.weight }
                headline = "${stackNo(work)} × ${done.filter { it.weight == work }.maxOf { it.reps }}"
            } else if (mode == LoadMode.WEIGHTED) {
                val work = done.maxOf { it.weight }
                val best = done.filter { it.weight == work }.maxOf { it.reps }
                headline = "${kg(work)} kg × $best"
                val body = if (isLoadedBodyweight(ex.name)) BodyMass.kg else 0.0
                if (best <= E1RM_MAX_REPS) e1rm = round1((work + body) * (1 + best / 30.0))
            } else {
                headline = "${done.maxOf { it.reps }} reps"
            }
            return@mapNotNull CoreLift(spec.label, key, ex.name, mode, headline, e1rm, trends[key], log.date)
        }
        null
    }
}

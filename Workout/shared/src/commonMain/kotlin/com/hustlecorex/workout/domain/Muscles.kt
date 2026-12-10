package com.hustlecorex.workout.domain

/**
 * WEEKLY SETS PER MUSCLE, counted the way the research counts them
 * (Pelland 2026): a set counts 1 for the muscle that does the work and 0.5
 * for a muscle that helps. v21 targets come from the hybrid research pass:
 * growth keeps rising with sets, with smaller returns past about 20, so the
 * priority muscles (side delts, lats, arms) get the wider, higher bands.
 */
enum class Muscle(val label: String, val targetLo: Int, val targetHi: Int, val hex: Long) {
    SIDE_DELTS("Side delts", 16, 24, 0xFFD2F65A),
    LATS("Lats & upper back", 16, 22, 0xFF3FE0D0),
    CHEST("Chest", 12, 18, 0xFFFF4F8B),
    BICEPS("Biceps", 14, 20, 0xFFA28BFF),
    // Arms scored lowest on the photos. The skills (muscle-up, HSPU) add half
    // sets on top of the direct work, so the band runs higher than biceps.
    TRICEPS("Triceps", 14, 22, 0xFF5AA9FF),
    REAR_DELTS("Rear delts", 8, 14, 0xFFFFB547),
    QUADS("Quads", 10, 14, 0xFFD2F65A),
    HAMSTRINGS("Hamstrings", 8, 12, 0xFF3FE0D0),
    GLUTES("Glutes", 6, 10, 0xFFFF4F8B),
    CALVES("Calves", 8, 12, 0xFFA28BFF),
    ABS("Abs", 6, 10, 0xFF5AA9FF),
    NECK("Neck", 6, 9, 0xFFFFB547),
    // v39: direct work only; 10 sets while ramping in, 16 after.
    FOREARMS("Forearms", 8, 16, 0xFF3FE0D0),
}

private val P = 1.0
private val S = 0.5

/** Per exercise, by norm(name): muscle -> share of a set. */
private val MAP: Map<String, Map<Muscle, Double>> = mapOf(
    "lateralraise" to mapOf(Muscle.SIDE_DELTS to P),
    "reardeltraise" to mapOf(Muscle.REAR_DELTS to P),
    "reardeltfly" to mapOf(Muscle.REAR_DELTS to P),
    "overheadpress" to mapOf(Muscle.TRICEPS to S, Muscle.SIDE_DELTS to S),
    "handstandpushup" to mapOf(Muscle.TRICEPS to S, Muscle.SIDE_DELTS to S),
    "deficithandstandpushup" to mapOf(Muscle.TRICEPS to S, Muscle.SIDE_DELTS to S),
    "pikepushup" to mapOf(Muscle.TRICEPS to S, Muscle.SIDE_DELTS to S),
    "elevatedpikepushup" to mapOf(Muscle.TRICEPS to S, Muscle.SIDE_DELTS to S),
    "weightedpullup" to mapOf(Muscle.LATS to P, Muscle.BICEPS to S),
    "pullup" to mapOf(Muscle.LATS to P, Muscle.BICEPS to S),
    "muscleupnegative" to mapOf(Muscle.LATS to P, Muscle.TRICEPS to S),
    "jumpingmuscleup" to mapOf(Muscle.LATS to P, Muscle.TRICEPS to S),
    "muscleup" to mapOf(Muscle.LATS to P, Muscle.TRICEPS to S),
    "strictmuscleup" to mapOf(Muscle.LATS to P, Muscle.TRICEPS to S),
    "ringhandstandpushup" to mapOf(Muscle.TRICEPS to S, Muscle.SIDE_DELTS to S),
    "onearmdumbbellrow" to mapOf(Muscle.LATS to P, Muscle.BICEPS to S, Muscle.REAR_DELTS to S),
    "ringrow" to mapOf(Muscle.LATS to P, Muscle.BICEPS to S, Muscle.REAR_DELTS to S),
    "feetelevatedringrow" to mapOf(Muscle.LATS to P, Muscle.BICEPS to S, Muscle.REAR_DELTS to S),
    "archerringrow" to mapOf(Muscle.LATS to P, Muscle.BICEPS to S, Muscle.REAR_DELTS to S),
    "straightarmpullover" to mapOf(Muscle.LATS to P),
    "inclinedumbbellpress" to mapOf(Muscle.CHEST to P, Muscle.TRICEPS to S),
    "weighteddip" to mapOf(Muscle.CHEST to P, Muscle.TRICEPS to S),
    "ringdip" to mapOf(Muscle.CHEST to P, Muscle.TRICEPS to S),
    // v20: the end-of-block max tests count like the lifts they test.
    "maxpulluptest" to mapOf(Muscle.LATS to P, Muscle.BICEPS to S),
    "maxringdiptest" to mapOf(Muscle.CHEST to P, Muscle.TRICEPS to S),
    "maxpushuptest" to mapOf(Muscle.CHEST to P, Muscle.TRICEPS to S),
    "ringpushup" to mapOf(Muscle.CHEST to P, Muscle.TRICEPS to S),
    "feetelevatedringpushup" to mapOf(Muscle.CHEST to P, Muscle.TRICEPS to S),
    "rtoringpushup" to mapOf(Muscle.CHEST to P, Muscle.TRICEPS to S),
    "archerringpushup" to mapOf(Muscle.CHEST to P, Muscle.TRICEPS to S),
    "dumbbellfly" to mapOf(Muscle.CHEST to P),
    // Rings EVO's rep ladders (v15). The holds (support, levers) are
    // deliberately not mapped: seconds of straight-arm hold do not fit the
    // weekly sets-per-muscle research counts.
    "inclineringfly" to mapOf(Muscle.CHEST to P),
    "ringfly" to mapOf(Muscle.CHEST to P),
    "feetelevatedringfly" to mapOf(Muscle.CHEST to P),
    "ringkneeraise" to mapOf(Muscle.ABS to P),
    "ringlegraise" to mapOf(Muscle.ABS to P),
    "ringtoestorings" to mapOf(Muscle.ABS to P),
    "standingringfacepull" to mapOf(Muscle.REAR_DELTS to P),
    "ringfacepull" to mapOf(Muscle.REAR_DELTS to P),
    "lowringfacepull" to mapOf(Muscle.REAR_DELTS to P),
    "feetelevatedringfacepull" to mapOf(Muscle.REAR_DELTS to P),
    "inclinedumbbellcurl" to mapOf(Muscle.BICEPS to P),
    "hammercurl" to mapOf(Muscle.BICEPS to P),
    "ringcurl" to mapOf(Muscle.BICEPS to P),
    "lowringcurl" to mapOf(Muscle.BICEPS to P),
    "onearmringcurl" to mapOf(Muscle.BICEPS to P),
    "onearmoverheadtricepsextension" to mapOf(Muscle.TRICEPS to P),
    "overheadtricepsextension" to mapOf(Muscle.TRICEPS to P),
    "dumbbelloverheadtricepsextension" to mapOf(Muscle.TRICEPS to P),
    "ringtricepsextension" to mapOf(Muscle.TRICEPS to P),
    "lowringtricepsextension" to mapOf(Muscle.TRICEPS to P),
    "feetelevatedringtricepsextension" to mapOf(Muscle.TRICEPS to P),
    "backsquat" to mapOf(Muscle.QUADS to P, Muscle.GLUTES to S),
    "squat" to mapOf(Muscle.QUADS to P, Muscle.GLUTES to S),
    "legextension" to mapOf(Muscle.QUADS to P),
    "bulgariansplitsquat" to mapOf(Muscle.QUADS to P, Muscle.GLUTES to P),
    "romaniandeadlift" to mapOf(Muscle.HAMSTRINGS to P, Muscle.GLUTES to S),
    "dumbbellromaniandeadlift" to mapOf(Muscle.HAMSTRINGS to P, Muscle.GLUTES to S),
    "deadlift" to mapOf(Muscle.HAMSTRINGS to S, Muscle.GLUTES to P),
    "singlelegromaniandeadlift" to mapOf(Muscle.HAMSTRINGS to P, Muscle.GLUTES to S),
    "seatedlegcurl" to mapOf(Muscle.HAMSTRINGS to P),
    "lyinglegcurl" to mapOf(Muscle.HAMSTRINGS to P),
    "standingsinglelegcurl" to mapOf(Muscle.HAMSTRINGS to P),
    "standingcalfraise" to mapOf(Muscle.CALVES to P),
    "singlelegcalfraise" to mapOf(Muscle.CALVES to P),
    "hanginglegraise" to mapOf(Muscle.ABS to P),
    "hangingkneeraise" to mapOf(Muscle.ABS to P),
    "toestobar" to mapOf(Muscle.ABS to P),
    "abwheelrollout" to mapOf(Muscle.ABS to P),
    "abwheelrollouttowall" to mapOf(Muscle.ABS to P),
    "standingabwheelrollout" to mapOf(Muscle.ABS to P),
    // v21: the gym days. Cables and machines count like the free-weight lift they replace.
    "chestsupportedrow" to mapOf(Muscle.LATS to P, Muscle.BICEPS to S, Muscle.REAR_DELTS to S),
    "machinechestsupportedrow" to mapOf(Muscle.LATS to P, Muscle.BICEPS to S, Muscle.REAR_DELTS to S),
    "latpulldown" to mapOf(Muscle.LATS to P, Muscle.BICEPS to S),
    "seatedcablerow" to mapOf(Muscle.LATS to P, Muscle.BICEPS to S, Muscle.REAR_DELTS to S),
    "straightarmcablepulldown" to mapOf(Muscle.LATS to P),
    "cablelateralraise" to mapOf(Muscle.SIDE_DELTS to P),
    "machinelateralraise" to mapOf(Muscle.SIDE_DELTS to P),
    "reversepecdeck" to mapOf(Muscle.REAR_DELTS to P),
    "bayesiancablecurl" to mapOf(Muscle.BICEPS to P),
    "preachercurl" to mapOf(Muscle.BICEPS to P),
    "overheadcabletricepsextension" to mapOf(Muscle.TRICEPS to P),
    "tricepspushdown" to mapOf(Muscle.TRICEPS to P),
    "skullcrusher" to mapOf(Muscle.TRICEPS to P),
    "lowtohighcablefly" to mapOf(Muscle.CHEST to P),
    "inclinesmithpress" to mapOf(Muscle.CHEST to P, Muscle.TRICEPS to S),
    "hacksquat" to mapOf(Muscle.QUADS to P, Muscle.GLUTES to S),
    "seatedcalfraise" to mapOf(Muscle.CALVES to P),
    "cablecrunch" to mapOf(Muscle.ABS to P),
    "maxdiptest" to mapOf(Muscle.CHEST to P, Muscle.TRICEPS to S),
    // v21: the home twins. The two body-line holds are not mapped, like every hold.
    "chestsupporteddumbbellrow" to mapOf(Muscle.LATS to P, Muscle.BICEPS to S, Muscle.REAR_DELTS to S),
    "inclinedumbbellfly" to mapOf(Muscle.CHEST to P),
    // v36: Monday's pec deck (the chest machine, not the reverse one).
    "pecdeck" to mapOf(Muscle.CHEST to P),
    // v37: Friday's cable rear delt fly.
    "cablereardeltfly" to mapOf(Muscle.REAR_DELTS to P),
    "dumbbellskullcrusher" to mapOf(Muscle.TRICEPS to P),
    "dumbbellpreachercurl" to mapOf(Muscle.BICEPS to P),
    "cyclistsquat" to mapOf(Muscle.QUADS to P, Muscle.GLUTES to S),
    "reversenordic" to mapOf(Muscle.QUADS to P),
    "slidinglegcurl" to mapOf(Muscle.HAMSTRINGS to P),
    "reversecrunch" to mapOf(Muscle.ABS to P),
    // v39: the forearm lifts.
    "dumbbellwristcurl" to mapOf(Muscle.FOREARMS to P),
    "reversecurl" to mapOf(Muscle.FOREARMS to P),
    "dumbbellreversecurl" to mapOf(Muscle.FOREARMS to P),
    "reversewristcurl" to mapOf(Muscle.FOREARMS to P),
    "weightedcrunch" to mapOf(Muscle.ABS to P),
    "deficitpushup" to mapOf(Muscle.CHEST to P, Muscle.TRICEPS to S),
    // The neck target is per direction, so each of the three directions
    // counts a third: 2 sets x 3 directions x 3 sessions reads as 6.
    "lyingneckflexion" to mapOf(Muscle.NECK to 1.0 / 3),
    "lyingneckextension" to mapOf(Muscle.NECK to 1.0 / 3),
    "sidelyingneckraise" to mapOf(Muscle.NECK to 1.0 / 3),
)

fun musclesOf(name: String): Map<Muscle, Double> = MAP[norm(name)] ?: emptyMap()

/** Fractional sets per muscle done in logs dated from..to (inclusive). */
fun weeklyMuscleSets(logs: List<ActivityLog>, from: String, to: String): Map<Muscle, Double> {
    val out = LinkedHashMap<Muscle, Double>()
    logs.filter { it.activityType == "Workout" && it.date in from..to }.forEach { log ->
        logExercises(log).forEach { ex ->
            val n = ex.sets.count { it.completed && it.reps > 0 }
            if (n == 0) return@forEach
            musclesOf(ex.name).forEach { (m, share) -> out[m] = (out[m] ?: 0.0) + n * share }
        }
    }
    return out
}

/** Fractional sets per muscle the plan asks for in one build week (neck from the 3 neck sessions). */
fun plannedMuscleSets(program: WorkoutProgram): Map<Muscle, Double> {
    val out = LinkedHashMap<Muscle, Double>()
    val days = program.phases[PhaseKey.BUILD]?.days ?: BUILD_DAYS
    days.values.flatMap { it.exercises }.forEach { ex ->
        musclesOf(ex.name).forEach { (m, share) -> out[m] = (out[m] ?: 0.0) + ex.sets * share }
    }
    // Three neck sessions a week, two sets a direction each.
    NECK_ROUTINE.exercises.forEach { ex ->
        musclesOf(ex.name).forEach { (m, share) -> out[m] = (out[m] ?: 0.0) + ex.sets * share * 3 }
    }
    return out
}

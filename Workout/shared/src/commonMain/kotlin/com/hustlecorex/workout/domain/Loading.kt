package com.hustlecorex.workout.domain

import kotlin.math.max
import kotlin.math.roundToInt
import com.hustlecorex.workout.platform.Math
import kotlin.concurrent.Volatile

/**
 * WHAT CAN ACTUALLY BE LOADED, AND WITH WHAT.
 *
 * Every load in this app is a WHOLE NUMBER OF KILOS: the smallest thing that
 * can be hung on the belt is a 1 kg plate. A suggestion of 42.5 kg is an
 * instruction that cannot be carried out.
 *
 * v12 adds the IMPLEMENT behind each lift, because the implement decides two
 * things the old table could not:
 *   - the jump: 1 kg on dumbbells and the belt, 5 kg on a barbell squat.
 *   - the ceiling: the dumbbells stop at 16 kg and the vest at whatever the
 *     vest holds. Past the ceiling the lift does not stall, it switches to the
 *     capped ladder in Progression.kt (more reps, then slower reps, then
 *     partials, then myo-reps).
 *
 * Every stepper in the app moves 1 kg / 1 s / 1 rep. Holding a button repeats
 * and accelerates, so a big change is one hold, not a coarse 5 kg button.
 */
const val FINE_STEP_KG: Double = 1.0

/** Reps never move by more than one at a time on a stepper. */
const val REP_STEP: Double = 1.0

/**
 * The finest load the app keeps (v25): a quarter kilo, so 2.5, 1.25 and 0.5 kg
 * plates are all loads he can log and the next session starts from. Before v25
 * every load snapped to a whole kilo and 22.5 became 23.
 */
const val LOAD_GRID_KG: Double = 0.25

/** Snaps a load to the 0.25 kg grid, never negative. Rounds half up. */
fun roundToPlate(kg: Double): Double {
    if (!kg.isFinite()) return 0.0
    return max(0.0, Math.floor(kg / LOAD_GRID_KG + 0.5) * LOAD_GRID_KG)
}

/**
 * Snaps to a whole number, never negative. For the numbers that are not kilos
 * (a machine's stack number) and for loads worked out from a formula, which
 * land on an arbitrary decimal that no plate makes.
 */
fun roundWhole(kg: Double): Double {
    if (!kg.isFinite()) return 0.0
    return max(0.0, kg.roundToInt().toDouble())
}

enum class Implement { BARBELL, DUMBBELL, BELT, VEST, MACHINE, PLATE, BODY }

/**
 * What his kit can do. Stored in Settings, passed into every suggestion.
 * Defaults are what he told us on 2026-10-12: dumbbells top out at 16 kg.
 */
data class Equipment(
    val dumbbellMaxKg: Double = 16.0,
    val vestMaxKg: Double = 20.0,
    /** The smallest change the vest allows. */
    val vestStepKg: Double = 1.0,
    /** Every vest load in one session stays within this of the others, so the vest is set once. */
    val vestSpreadKg: Double = 10.0,
    /** v21: the gap between two dumbbells on the rack. 1 kg on his adjustable pair at home. */
    val dumbbellStepKg: Double = 1.0,
    /**
     * v32: the smallest plate there is. A belt goes up one plate, a barbell or a
     * sled (hack squat, Smith) one plate on each side. 1 kg at home.
     */
    val plateKg: Double = 1.0,
    /**
     * v32: the jump on a cable or a kg-labelled machine stack when his own log
     * has not shown it yet. Once two loads are logged on a lift, the gap between
     * them is used instead (learnedStep).
     */
    val cableStepKg: Double = GYM_CABLE_STEP_KG,
    /** v32: THE GYM's kit, set in Settings. Used on gym days by at(GYM). */
    val gymDumbbellStepKg: Double = GYM_DUMBBELL_STEP_KG,
    val gymDumbbellMaxKg: Double = GYM_DUMBBELL_MAX_KG,
    val gymPlateKg: Double = GYM_PLATE_KG,
) {
    /** The heaviest load this lift can take, or null when there is no ceiling worth modelling. */
    fun capFor(name: String): Double? = when (implementOf(name)) {
        Implement.DUMBBELL -> dumbbellMaxKg
        Implement.VEST -> vestMaxKg
        else -> null
    }

    /** v32: the smallest real jump on this lift with this kit (RepOut.kt, loadLadderFor). */
    fun stepFor(name: String): Double =
        loadLadderFor(name, false, this, emptyList())?.step ?: ruleIncrement(name)

    /**
     * The kit at one venue. Home is what Settings says. The gym rack goes far
     * past anything he lifts, in 2 kg steps, so a gym dumbbell never hits the
     * capped ladder (more reps, slow reps, partials) that the 16 kg pair needs.
     * The vest is his own vest wherever he trains.
     */
    fun at(venue: Venue): Equipment = when (venue) {
        Venue.HOME -> this
        Venue.GYM -> copy(
            dumbbellMaxKg = max(dumbbellMaxKg, gymDumbbellMaxKg),
            dumbbellStepKg = gymDumbbellStepKg,
            plateKg = gymPlateKg,
        )
    }
}

/** The heaviest dumbbell a commercial gym rack is assumed to hold. */
const val GYM_DUMBBELL_MAX_KG: Double = 50.0

/**
 * Fixed gym dumbbells step 2 kg (16, 18, 20...). His log agrees: 8, 10, 12,
 * 14, 16, 18, 20, 22, 24 and 32, never an odd kilo.
 */
const val GYM_DUMBBELL_STEP_KG: Double = 2.0

/** The smallest plate in a commercial gym: 1.25 kg. */
const val GYM_PLATE_KG: Double = 1.25

/** A cable or machine stack with nothing logged yet: 2.5 kg a plate. */
const val GYM_CABLE_STEP_KG: Double = 2.5

private val DUMBBELL = setOf(
    "lateralraise", "reardeltraise", "inclinedumbbellcurl", "hammercurl", "bicepcurl",
    "onearmdumbbellrow", "inclinedumbbellpress", "overheadpress", "overheadtricepsextension",
    "onearmoverheadtricepsextension", "straightarmpullover", "singlelegromaniandeadlift",
    "singlelegcalfraise", "bulgariansplitsquat", "dumbbellshrug", "dumbbellfly",
    // v21: the home twins' dumbbell lifts.
    "chestsupporteddumbbellrow", "inclinedumbbellfly", "dumbbellskullcrusher", "dumbbellpreachercurl",
    "cyclistsquat", "weightedcrunch",
    // v25: the Romanian deadlift is a pair of dumbbells now; the load is per dumbbell.
    "dumbbellromaniandeadlift",
    // v26: the rear delt fly, gym and home.
    "reardeltfly",
    // v28: Wednesday's triceps extension, both hands on one dumbbell.
    "dumbbelloverheadtricepsextension",
    // v39: the forearm lifts.
    "dumbbellwristcurl", "dumbbellreversecurl", "reversewristcurl",
)
// v21: the Smith machine and the EZ bar count as barbells: plates, no ceiling.
private val BARBELL = setOf("backsquat", "squat", "romaniandeadlift", "deadlift", "frontsquat", "inclinesmithpress", "skullcrusher", "reversecurl")
private val BELT = setOf("weightedpullup", "weighteddip", "deadhang", "muscleup", "jumpingmuscleup")
private val MACHINE = setOf(
    "legextension", "seatedlegcurl", "lyinglegcurl", "standingcalfraise",
    // v21: the gym's cables and machines. A stack has no ceiling worth modelling.
    "chestsupportedrow", "latpulldown", "seatedcablerow", "cablelateralraise", "machinelateralraise",
    "reversepecdeck", "bayesiancablecurl", "preachercurl", "overheadcabletricepsextension",
    "tricepspushdown", "lowtohighcablefly", "hacksquat", "seatedcalfraise", "cablecrunch",
    "straightarmcablepulldown",
    // v28: the chest-supported row, named for the machine.
    "machinechestsupportedrow",
    // v32: the standing single-leg curl replaced the lying curl. The number is per leg.
    "standingsinglelegcurl",
    // v36: Monday's pec deck.
    "pecdeck",
    // v37: Friday's cable rear delt fly.
    "cablereardeltfly",
)
private val PLATE = setOf("lyingneckflexion", "lyingneckextension", "sidelyingneckraise")
private val VEST = setOf(
    "ringdip", "pullup", "chinup", "dip",
    "ringpushup", "feetelevatedringpushup", "rtoringpushup", "archerringpushup",
    "ringrow", "feetelevatedringrow", "archerringrow", "invertedrow",
    "pushup", "weightedpushup", "pistolsquat", "ringsupporthold", "rtosupporthold",
    "inclineringfly", "ringfly", "feetelevatedringfly",
    "ringkneeraise", "ringlegraise", "ringtoestorings",
    "standingringfacepull", "ringfacepull", "lowringfacepull", "feetelevatedringfacepull",
)

fun implementOf(name: String): Implement {
    val k = norm(name)
    return when (k) {
        in DUMBBELL -> Implement.DUMBBELL
        in BARBELL -> Implement.BARBELL
        in BELT -> Implement.BELT
        in MACHINE -> Implement.MACHINE
        in PLATE -> Implement.PLATE
        in VEST -> Implement.VEST
        else -> Implement.BODY
    }
}

/**
 * The jump the PROGRESSION RULE adds once the top of the range is earned, in
 * whole kilos. The smallest real step for the implement, except the big
 * barbell lifts, where 1 kg would never catch up with what the legs can do.
 *
 * The range has to be wide enough to absorb the jump (about 4% of load per
 * rep, so width >= ceil(jump% / 4) + 1). 5 kg on an 80 kg squat is 6%, which a
 * 3-6 range covers.
 */
fun ruleIncrement(name: String): Double {
    val k = norm(name)
    return when {
        k == "backsquat" || k == "deadlift" || k == "romaniandeadlift" || k == "frontsquat" -> 5.0
        // v21: a 1.25 kg plate a side is the smallest step on these.
        k == "hacksquat" || k == "inclinesmithpress" -> 5.0
        k == "skullcrusher" -> 2.0
        k == "squat" -> 2.0
        else -> when (implementOf(name)) {
            Implement.MACHINE -> 2.0
            else -> 1.0
        }
    }
}

/** Kept under its old name because other files call it. */
fun increment(name: String): Double = ruleIncrement(name)

/**
 * Body mass assumed under added load on calisthenics. A guess in the right
 * band is far better than zero: without it a 1 kg jump on a 28 kg weighted
 * pull-up reads as 4% when the arms are really moving 108 kg and it is 1%.
 */
const val BODY_MASS_KG: Double = 80.0

/**
 * The body mass the maths actually uses: his latest weigh-in, set by the
 * session builder before it builds anything. Defaults to BODY_MASS_KG so a
 * fresh install and the JVM tests behave as before. At 73 kg the old fixed 80
 * overstated every pull-up and dip load jump by about a tenth.
 */
object BodyMass {
    @Volatile var kg: Double = BODY_MASS_KG
}

private val LOADED_BODYWEIGHT: Set<String> = setOf(
    "pullup", "weightedpullup", "chinup",
    "dip", "weighteddip", "ringdip",
    "pushup", "weightedpushup", "ringpushup",
    "muscleup", "jumpingmuscleup",
    "ringrow", "invertedrow",
    "handstandpushup", "pistolsquat", "hanginglegraise",
    "archerringpushup", "rtoringpushup", "feetelevatedringpushup",
    "deficithandstandpushup", "archerringrow", "feetelevatedringrow",
    "toestobar", "hangingkneeraise",
)

fun isLoadedBodyweight(name: String): Boolean = norm(name) in LOADED_BODYWEIGHT

/**
 * Bodyweight moves that take added load once the reps run out, rather than a
 * harder variation: pull-ups and dips on the belt or vest, push-ups and rows
 * in the vest. The research call (2026-10-12): for growth, add load first.
 */
fun takesAddedLoad(name: String): Boolean = when (implementOf(name)) {
    Implement.VEST, Implement.BELT -> true
    else -> false
}

/** The kilo step for adding load to a bodyweight move. */
fun addedLoadStep(name: String, eq: Equipment): Double =
    if (implementOf(name) == Implement.VEST) eq.vestStepKg else eq.plateKg

/**
 * Dumbbell compounds stop extending reps at 20: a 30-rep Bulgarian split squat
 * ends on breath, not on the legs. Isolation work extends to 30, where the
 * research says growth still matches heavier sets when taken close to failure.
 */
private val CAPPED_COMPOUNDS = setOf(
    "onearmdumbbellrow", "inclinedumbbellpress", "overheadpress", "bulgariansplitsquat",
    "singlelegromaniandeadlift", "ringdip", "pullup", "feetelevatedringpushup", "feetelevatedringrow",
    // v21: the home twins' compounds.
    "chestsupporteddumbbellrow", "cyclistsquat", "deficitpushup",
)

fun cappedRepCeiling(name: String): Int = if (norm(name) in CAPPED_COMPOUNDS) 20 else 30

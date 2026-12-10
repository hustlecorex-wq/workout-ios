package com.hustlecorex.workout.domain

import kotlinx.serialization.Serializable

/**
 * EVERY TYPE THE TRAINING LOGIC TOUCHES, and nothing else.
 *
 * This is a transcription of the dashboard's TypeScript model, not a redesign.
 * The field names, the optionality and the units are all deliberately
 * identical to client/src/pages/admin/workout/{program,progression,prs}.ts and
 * shared.tsx, because the same history has to read the same way in both
 * places. Where a name here looks odd, it is odd there too and matching it is
 * the point.
 *
 * TWO UNIT TRAPS, both inherited and both load-bearing:
 *   - SetEntry.reps HOLDS SECONDS for a timed exercise. `secs` is the newer
 *     explicit field and is only trusted when it is a real number above zero.
 *   - weight is ADDED load in kg. Zero means bodyweight, and that zero is what
 *     decides load mode - never the `weighted` flag. See loggedMode().
 */

enum class PhaseKey(val wire: String) {
    BUILD("build"), DELOAD("deload");

    companion object {
        fun from(s: String?): PhaseKey? = when (s) {
            "build" -> BUILD
            "deload" -> DELOAD
            else -> null
        }
    }
}

/**
 * Monday-first, matching DAY_ORDER in program.ts.
 *
 * BEWARE: there are THREE weekday conventions in this domain and they do not
 * agree. This one is Monday-first. java.util.Calendar and JS getDay() are
 * Sunday-first. The dashboard's training_activities.weekday column is also
 * Sunday-first (0 = Sunday). Convert explicitly at every boundary; never pass
 * an ordinal straight through.
 */
enum class DayKey(val wire: String, val short: String, val long: String) {
    MONDAY("monday", "Mon", "Monday"),
    TUESDAY("tuesday", "Tue", "Tuesday"),
    WEDNESDAY("wednesday", "Wed", "Wednesday"),
    THURSDAY("thursday", "Thu", "Thursday"),
    FRIDAY("friday", "Fri", "Friday"),
    SATURDAY("saturday", "Sat", "Saturday"),
    SUNDAY("sunday", "Sun", "Sunday");

    /** Sunday-first index, for the activities table and Calendar interop. */
    val sundayFirstIndex: Int
        get() = when (this) {
            SUNDAY -> 0
            MONDAY -> 1
            TUESDAY -> 2
            WEDNESDAY -> 3
            THURSDAY -> 4
            FRIDAY -> 5
            SATURDAY -> 6
        }

    companion object {
        val ORDER: List<DayKey> = listOf(
            MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY,
        )

        fun from(s: String?): DayKey? = ORDER.firstOrNull { it.wire == s }

        /** Sunday-first index, as JS getDay() and the activities table both use. */
        fun fromSundayFirst(i: Int): DayKey? = when (i) {
            0 -> SUNDAY
            1 -> MONDAY
            2 -> TUESDAY
            3 -> WEDNESDAY
            4 -> THURSDAY
            5 -> FRIDAY
            6 -> SATURDAY
            else -> null
        }
    }
}

/**
 * WHERE A SESSION IS TRAINED (v21). The gym is the plan. Home is its twin for
 * a day he cannot get there: dumbbells up to the cap in Settings, a bench and
 * the floor, same muscles, same set counts. One tap on Home picks it for a date.
 */
enum class Venue(val wire: String, val label: String) {
    GYM("gym", "Gym"), HOME("home", "Home");

    companion object {
        fun from(s: String?): Venue = entries.firstOrNull { it.wire == s } ?: GYM
    }
}

enum class ExerciseKind(val wire: String) {
    WARMUP("warmup"), MAIN("main"), ACCESSORY("accessory"), CORE("core");

    companion object {
        fun from(s: String?): ExerciseKind =
            entries.firstOrNull { it.wire == s } ?: ACCESSORY
    }
}

/**
 * MACHINE (2026-10-29): the weight field holds the NUMBER on a machine's stack, not
 * kilos. One number is often 5-10 kg, so it has its own history and its own
 * progression rule (Progression.kt, machineStack). It cannot be read off the
 * weight the way the other two are, so a logged machine exercise carries
 * `machine = true`.
 */
enum class LoadMode(val wire: String) {
    BODYWEIGHT("bodyweight"), WEIGHTED("weighted"), MACHINE("machine");

    companion object {
        fun from(s: String?): LoadMode = when (s) {
            "weighted" -> WEIGHTED
            "machine" -> MACHINE
            else -> BODYWEIGHT
        }
    }
}

// ─── The program ──────────────────────────────────────────────────────────

@Serializable
data class PlannedExercise(
    val id: String,
    val name: String,
    /** Working sets. */
    val sets: Int,
    /** Target as written: "3-6", "Max", "Failure", "10-15 min", "Full routine". */
    val reps: String,
    val note: String? = null,
    val kind: ExerciseKind,
    val weighted: Boolean = false,
    val timed: Boolean = false,
    /** Rest in SECONDS. Null means the caller's default (90). */
    val rest: Int? = null,
    /** Consecutive exercises sharing this id are a superset. */
    val ssGroup: String? = null,
    /** Reps in reserve to aim for, as written: "1-2", "0-1". */
    val rir: String? = null,
    /**
     * v26: rest in SECONDS after a set of this lift when the PARTNER's set is
     * next. `rest` stays the rest it gets alone (the extra set, or straight
     * sets when the other station is taken). Null means `rest`.
     */
    val ssRest: Int? = null,
    /**
     * v35: the LAST set comes off the belt: bodyweight, as many reps as he
     * can. The sets before it are the weighted lift as usual (his ask,
     * 2026-12-02, for Wednesday's weighted pull-ups and dips).
     */
    val bwFinisher: Boolean = false,
)

@Serializable
data class DayPlan(
    val key: DayKey,
    val title: String,
    val focus: String? = null,
    val rest: Boolean = false,
    val exercises: List<PlannedExercise> = emptyList(),
) {
    /** A day with no exercises is a rest day whatever the flag says. */
    val isRest: Boolean get() = rest || exercises.isEmpty()
}

@Serializable
data class PhasePlan(
    val key: PhaseKey,
    val label: String,
    val short: String,
    val weeks: Int,
    /** Hex, as authored. Drives the phase accent in the UI. */
    val accent: String,
    val blurb: String,
    /** The gym plan. The one every week is built from. */
    val days: Map<DayKey, DayPlan>,
    /** v21: each lifting day's home twin, by the same key. A day missing here trains as `days`. */
    val homeDays: Map<DayKey, DayPlan> = emptyMap(),
)

@Serializable
data class WorkoutProgram(
    val version: Int = PROGRAM_VERSION,
    val phases: Map<PhaseKey, PhasePlan>,
    /** Epoch ms, always snapped to Monday 00:00 LOCAL by weekStart(). */
    val cycleStartDate: Long,
    val phaseOverride: PhaseKey? = null,
    /** key `${phase}:${dayKey}` -> ISO dates. Migrated but never written. */
    val completedDates: Map<String, List<String>> = emptyMap(),
    /** key = norm(name). A personal note on an exercise. */
    val exerciseNotes: Map<String, String> = emptyMap(),
    /**
     * key = norm(day title), value = norm(plan name) in the order he dragged
     * them into in the runner. Applied every time that day is built, so a
     * reorder sticks for every session after. Keyed by TITLE, not weekday, so
     * it follows the workout if the day moves. A name missing from the list
     * (a new exercise in a plan revision) keeps its plan position at the end.
     */
    val exerciseOrder: Map<String, List<String>> = emptyMap(),
)

@Serializable
data class ActivePhaseInfo(
    val phase: PhaseKey,
    /** 1..6 across the whole loop. */
    val weekInCycle: Int,
    /** 1..5 in build, always 1 in deload. */
    val weekInPhase: Int,
    val totalInPhase: Int,
    val cycleNumber: Int,
    val isOverride: Boolean,
)

// ─── Progression ──────────────────────────────────────────────────────────

/** max is POSITIVE_INFINITY for "Max"/"Failure". Never compared - see suggestSet. */
@Serializable
data class RepRange(val min: Int, val max: Double, val open: Boolean)

@Serializable
data class PrevSet(
    val reps: Int,
    val weight: Double,
    val rpe: Int? = null,
    /** The technique the set was done with on a capped lift: "slow", "partials", "myo". */
    val tempo: String? = null,
    /** v25: the assistance band the set was done on, "thick:red". Null = no band. See Bands.kt. */
    val band: String? = null,
    /** v32: the set was the rep-out set (as many reps as possible). See Progression.kt. */
    val out: Boolean = false,
)

enum class Tone(val wire: String, val hex: String) {
    UP("up", "#10b981"), HOLD("hold", "#FF7A00"), DOWN("down", "#f43f5e")
}

@Serializable
data class Suggestion(
    val reps: Int,
    val weight: Double,
    val reason: String,
    val tone: Tone,
    /** True only when a model pass refined the deterministic rule. */
    val ai: Boolean = false,
    /** A capped lift's technique for this set. See TECHNIQUES. */
    val technique: String? = null,
    /** Set when the rule wants the other load mode: bodyweight to vest, a hold taking load. */
    val mode: LoadMode? = null,
    /** v32: the rep-out set. `reps` is the least to get, then as many as he can. */
    val repOut: Boolean = false,
    /** v35: the bodyweight max-reps set after a weighted lift. The live adjust leaves it alone. */
    val finisher: Boolean = false,
)

enum class TrendDirection { UP, FLAT, DOWN, NEW }

enum class TrendMetric(val label: String, val unit: String) {
    HOLD("longest hold", "s"),
    EST1RM("est. 1RM", "kg"),
    REPS("best set", ""),
    VOLUME("volume", "kg"),
}

@Serializable
data class ExerciseTrend(
    val direction: TrendDirection,
    /** Signed percent against the mean of up to the 3 sessions before the last. */
    val deltaPct: Double,
    val metric: TrendMetric,
    val lastValue: Double,
    val prevValue: Double,
    val sessions: Int,
    /** Last 6 session values, oldest first. */
    val points: List<Double>,
    val lastDate: String,
)

// ─── A live session ───────────────────────────────────────────────────────

@Serializable
data class SetEntry(
    /** SECONDS when the exercise is timed. Reps otherwise. */
    val reps: Int = 0,
    /** Added load in kg. 0 = bodyweight. */
    val weight: Double = 0.0,
    val done: Boolean = false,
    /** 6..10. Null means not recorded, and must behave exactly as pre-RPE. */
    val rpe: Int? = null,
    /** Explicit isometric seconds. Only trusted when > 0. */
    val secs: Int? = null,
    val tempo: String? = null,
    val note: String? = null,
    /** Logged in machine mode: `weight` is the stack number. Stamped when the set is logged. */
    val machine: Boolean = false,
    /** v25: the band this set was done on. Stamped when the set is logged, like `machine`. */
    val band: String? = null,
    /** v32: the rep-out set: `reps` is the least, he goes on until the effort target. */
    val out: Boolean = false,
)

/** Everything needed to render one exercise's "last time" and suggestions. */
@Serializable
data class ModeRef(
    val prevSets: List<PrevSet> = emptyList(),
    val prevSets2: List<PrevSet> = emptyList(),
    val prevDate: String? = null,
    /** False when this came from the name-only fallback, not the same weekday. */
    val prevSameSession: Boolean = false,
    val suggestions: List<Suggestion> = emptyList(),
    /**
     * The sessions the suggestions were read from, NEWEST FIRST, as logged and
     * NOT padded. prevSets repeats the final set to fill a longer session,
     * which is right for a suggestion and wrong for "last time: -" on a set
     * that was never done.
     */
    val history: List<List<PrevSet>> = emptyList(),
    /**
     * v32: the loads this lift can really move to in this mode (Progression.kt,
     * LoadLadder) and his own rep curve for it. The runner reads them to adjust
     * the rest of the sets after each logged set. Null step = no live adjusting.
     */
    val loadStep: Double? = null,
    val loadGrid: Boolean = false,
    val loadMax: Double? = null,
    val repCurve: Double = EPLEY_C,
)

@Serializable
data class SessionExercise(
    val planId: String,
    val name: String,
    /** The target as written, for display. */
    val reps: String,
    val note: String? = null,
    val myNote: String? = null,
    val kind: ExerciseKind,
    val weighted: Boolean = false,
    val timed: Boolean = false,
    val rest: Int? = null,
    val ssGroup: String? = null,
    /** v26: the rest when the superset partner's set is next. See PlannedExercise.ssRest. */
    val ssRest: Int? = null,
    val sets: List<SetEntry> = emptyList(),
    val canSwitchMode: Boolean = false,
    val byMode: Map<LoadMode, ModeRef> = emptyMap(),
    /** The plan's own name when `name` is a ladder level. Notes and the plan lookup key off this. */
    val planName: String? = null,
    /** Set on a ladder move: which ladder, which level (0-based), how many levels. */
    val ladderId: String? = null,
    val level: Int? = null,
    val levelCount: Int? = null,
    /** A note about the load, e.g. the vest held to stay within 10 kg of the other vest moves. */
    val shared: String? = null,
    /** Reps in reserve to aim for, from the plan. */
    val rir: String? = null,
    /** The technique this session asks for on a capped lift: "slow", "partials", "myo". */
    val technique: String? = null,
    /** Machine mode: the weight field is a machine's stack number. Wins over `weighted`. */
    val machine: Boolean = false,
    /** The mode toggle offers Machine. Not on holds or ladder moves. */
    val canUseMachine: Boolean = false,
    /** v25: the assistance band in use, "thick:red", or null for no band. Remembered per exercise. */
    val band: String? = null,
    /** v25: this lift can be done with a band under it (muscle-ups, pull-ups, dips). Bodyweight mode only. */
    val canUseBand: Boolean = false,
) {
    val mode: LoadMode get() = when {
        machine -> LoadMode.MACHINE
        weighted -> LoadMode.WEIGHTED
        else -> LoadMode.BODYWEIGHT
    }
    val ref: ModeRef get() = byMode[mode] ?: ModeRef()
}

@Serializable
data class ActiveSession(
    val phase: PhaseKey,
    val dayKey: DayKey,
    val title: String,
    val focus: String? = null,
    val startedAt: Long,
    /** The day this is logged AGAINST. Null = today. Set when catching a day up. */
    val date: String? = null,
    val exercises: List<SessionExercise> = emptyList(),
    val weekInPhase: Int = 1,
    val totalInPhase: Int = 1,
    val weekInCycle: Int = 1,
    val cycleNumber: Int = 1,
    /**
     * Which suggestion rule built this session. 0 is anything from before the
     * field existed. A session that nothing has been logged in yet is rebuilt
     * on launch when this is behind SUGGESTION_RULE_VERSION.
     */
    val ruleVersion: Int = 0,
    /** Set when this is a short routine (neck, mobility) rather than a lifting day. */
    val routineId: String? = null,
    /** The week-tracker item finishing this ticks, when it was started from one. */
    val activityRefId: String? = null,
    /** v21: gym or home. Which twin of the day this session was built from. */
    val venue: Venue = Venue.GYM,
)

/** Bump when the suggestion rule changes enough that an untouched live session should be rebuilt. */
// 5 (v11 plan): rebuilds an untouched session so it loses its supersets and
// the skill work / dead hang the plan dropped.
// 6 (v12): the research rewrite. Kind-aware tops, capped ladder, holds +2-3 s.
// 7: deload holds, fit-to-range re-base, real body mass.
// 8 (v14): Rings EVO became hold ladders, so an untouched Thursday session
// is rebuilt instead of keeping the old single "Full routine" row.
// 9 (v15): Rings EVO is a hybrid, three holds plus the ring fly and face pull ladders.
// 10 (v16): Rings EVO is rings only, level 1 of every ladder set from his logs.
// 11 (v17): Wednesday, Friday and Sunday open with the handstand ladder, and a mastered hold
// asks for one set, so an untouched live session is rebuilt on the new plan.
// 12 (v18): no planche, the muscle-up ladder moved from Saturday to Thursday.
// 13 (v19): Saturday swaps its press and pullover, Friday and Sunday gain a lift.
// 14 (v20): Block 1 skill practice on Saturday and Sunday, and the max-test rule.
// 15 (v21): the gym plan with a home twin per day, gym dumbbells uncapped in 2 kg steps.
// 16 (v22): the review pass. A light Thursday, HSPU at 3-6, the German hang passes at 20 s.
// 17 (v23): Upper C moved from Sunday to Monday, conditioning to Sunday.
// 18: machine mode. An untouched session is rebuilt so the toggle has machine numbers.
// 19 (v24): Friday's Smith press and cable fly became an incline dumbbell press and fly.
// 20 (v25): muscle-up instead of ring muscle-up, dumbbell Romanian deadlift, lying leg curl,
// and bands on the assisted lifts. An untouched session is rebuilt onto the new names.
// 21 (v26): supersets and the rear delt fly. An untouched session is rebuilt with the pairs.
// 22 (v27): Monday's lateral raise is the cable raise and the overhead triceps extension gets a fourth set.
// 23 (v28): Wednesday's row is the machine row and its triceps extension a dumbbell lift.
// 24 (v29): Friday's incline dumbbell fly and triceps pushdown get a fourth set.
// 25 (v30): Saturday's leg extension is 3 sets, like Thursday's.
// 26 (v31): the shrugs moved from the Neck Session to the end of Monday, Thursday and Saturday.
// 27 (v32): the rep-out progression. The last set of a lift is reps out, loads come from the
// real kit, and the sets left adjust after each logged set. An untouched session is rebuilt.
// 28: no more "Same reps. Beat the last set". Every set in the range adds a rep.
// 29 (v32): the lying leg curl is the standing single-leg curl on Thursday and Saturday.
// 30 (v33): the mobility primer after every warm-up, stretches hold a fixed time.
// 31 (v34): the primers keep only gym-normal moves, one Mobility routine replaces two.
// 32 (v35): Wednesday's belt-off max set after the pull-ups and dips.
// 33 (v36): the pec deck on Monday, a second cable curl on Saturday, rest by the research.
// 34 (v37): the cable rear delt fly on Friday.
// 35 (v38): the handstand every lifting day, the muscle-up Wednesday and Saturday.
// 36 (v39): forearms on Monday and Wednesday.
const val SUGGESTION_RULE_VERSION = 36

// ─── What gets logged ─────────────────────────────────────────────────────

@Serializable
data class LoggedSet(
    val reps: Int,
    val weight: Double,
    val completed: Boolean = true,
    val rpe: Int? = null,
    val secs: Int? = null,
    val tempo: String? = null,
    val note: String? = null,
    /** v25: the assistance band this set was done on, "thick:red". Written only when one was used. */
    val band: String? = null,
    /** v32: true on the rep-out set. Written only then, so other rows keep their JSON shape. */
    val out: Boolean? = null,
)

@Serializable
data class LoggedExercise(
    val name: String,
    val timed: Boolean = false,
    /** Copied off the plan and therefore UNTRUSTWORTHY for classification. */
    val weighted: Boolean = false,
    val sets: List<LoggedSet> = emptyList(),
    /**
     * Machine mode: true when every set's `weight` is a machine's stack number, not kg.
     * Null otherwise, so every other row keeps the exact shape it always had
     * (explicitNulls = false leaves it out of the JSON).
     */
    val machine: Boolean? = null,
)

@Serializable
data class ActivityLog(
    val id: String,
    /** YYYY-MM-DD, local. */
    val date: String,
    val createdAt: Long,
    val activityType: String = "Workout",
    val workoutName: String,
    val phase: String? = null,
    val dayKey: String? = null,
    /** MINUTES, clamped 1..90. */
    val duration: Int,
    val exercises: List<LoggedExercise> = emptyList(),
    val weekInPhase: Int? = null,
    val totalInPhase: Int? = null,
    val weekInCycle: Int? = null,
    val cycleNumber: Int? = null,
)

// ─── Personal records ─────────────────────────────────────────────────────

enum class PRKind(val wire: String, val label: String, val short: String) {
    MAX_WEIGHT("max_weight", "Heaviest set", "Weight"),
    MAX_REPS("max_reps", "Most reps", "Reps"),
    EST_1RM("est_1rm", "Est. 1RM", "1RM"),
    SESSION_VOLUME("session_volume", "Session volume", "Volume");

    companion object {
        /** Order is load-bearing: it is the sort order for a session's records. */
        val ORDER: List<PRKind> = listOf(MAX_WEIGHT, MAX_REPS, EST_1RM, SESSION_VOLUME)
    }
}

@Serializable
data class PRRecord(
    /** `${exercise}|${mode}|${kind}` */
    val key: String,
    /** `${exercise}|${mode}|${kind}|${date}` */
    val id: String,
    /** norm(name) */
    val exercise: String,
    /** The spelling used in the session that set it. */
    val displayName: String,
    val mode: LoadMode,
    val kind: PRKind,
    val value: Double,
    val unit: String,
    val reps: Int? = null,
    val weight: Double? = null,
    /** Null means this is the first one on the board. */
    val previousValue: Double? = null,
    val date: String,
    val sessionId: String,
    val timed: Boolean = false,
)

// ─── The week tracker: everything that is training but not lifting ────────

enum class ActivityKind(val wire: String, val label: String, val hex: String) {
    RUN("run", "Run", "#34D399"),
    ROPE("rope", "Jump rope", "#FBBF24"),
    BOXING("boxing", "Boxing", "#F472B6"),
    NECK("neck", "Neck", "#A78BFA"),
    SAUNA("sauna", "Sauna", "#FB7185"),
    MOBILITY("mobility", "Mobility", "#3B9EFF"),
    POSTURE("posture", "Posture", "#5EEAD4"),
    SKILL("skill", "Skill", "#22D3EE"),
    REST("rest", "Rest", "#8B93A7"),
    OTHER("other", "Other", "#A855F7");

    companion object {
        fun from(s: String?): ActivityKind =
            entries.firstOrNull { it.wire == s } ?: OTHER
    }
}

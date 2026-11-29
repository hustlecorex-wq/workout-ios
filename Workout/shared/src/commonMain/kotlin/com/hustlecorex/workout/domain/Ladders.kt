package com.hustlecorex.workout.domain

/**
 * LADDERS - how a bodyweight move gets harder.
 *
 * TWO KINDS, picked per ladder (v12, from the research pass):
 *
 *   SKILL  Handstand push-ups, muscle-ups, leg raises, the ab wheel, ring
 *          curls and ring triceps extensions. Double progression inside a
 *          level; the top of the range ONCE moves to the next level at the
 *          bottom of the range (twice when the set was taken to failure, since
 *          a ground-out top is not owned). The top level then takes load if
 *          it can, or slows the lowering if it cannot. Short of the bottom
 *          twice steps back a level.
 *
 *   LOAD   Ring push-ups and ring rows. These are muscle builders, and the
 *          research call is that load beats a harder variation for growth.
 *          The ladder climbs to the level the PLAN names, then the vest goes
 *          on: the top of the range adds the vest's smallest step. At the
 *          vest's ceiling the next level opens at bodyweight.
 *
 * HOLD LADDERS (ring support -> rings turned out) do the same in seconds.
 *
 * v12 DROPPED THE SHARED-LOAD GROUPS. Delts and curls no longer share a pair of
 * dumbbells, and the circuit vest no longer waits for the weaker move. Every
 * lift progresses on its own; the vest is kept within 10 kg across one session
 * by the session builder (see applyVestSpread in Repository), which is all the
 * sharing that was ever needed.
 *
 * Everything here is pure. Same logs in, same prescription out.
 */

data class LadderLevel(val name: String, val cue: String)

enum class LadderMode { SKILL, LOAD }

data class Ladder(
    val id: String,
    /** Easiest first. A level's name IS the exercise name it is logged under. */
    val levels: List<LadderLevel>,
    /** Kilos per jump once the top level is owned (SKILL) or for the vest (LOAD). Null = never takes load. */
    val topLoadStepKg: Double?,
    val mode: LadderMode = LadderMode.SKILL,
)

val LADDERS: List<Ladder> = listOf(
    Ladder(
        "pushup",
        listOf(
            LadderLevel("Ring Push-Up", "Rings a few cm off the floor, body straight, chest to the rings"),
            LadderLevel("Feet-Elevated Ring Push-Up", "Feet on a bench or chair, chest to the rings, slow lowering"),
            LadderLevel("RTO Ring Push-Up", "Feet elevated, turn the rings out at the top of every rep"),
            LadderLevel("Archer Ring Push-Up", "One arm works, the other slides out straight. Reps per side"),
        ),
        topLoadStepKg = 1.0,
        mode = LadderMode.LOAD,
    ),
    Ladder(
        "hspu",
        listOf(
            LadderLevel("Pike Push-Up", "Hips high, head to the floor in front of the hands"),
            LadderLevel("Elevated Pike Push-Up", "Feet on a bench so the torso is near vertical"),
            LadderLevel("Handstand Push-Up", "Against a wall, head touches the floor"),
            LadderLevel("Deficit Handstand Push-Up", "Hands on parallettes or plates, head below the hands"),
            LadderLevel("Ring Handstand Push-Up", "Rings just off the floor, feet on the wall, rings turned in. The mastery press"),
        ),
        topLoadStepKg = null,
    ),
    Ladder(
        "ringrow",
        listOf(
            LadderLevel("Ring Row", "Feet on the floor, body straight, pull the rings to the ribs"),
            LadderLevel("Feet-Elevated Ring Row", "Feet on a bench, body horizontal, squeeze at the top"),
            LadderLevel("Archer Ring Row", "One arm pulls, the other straightens out. Reps per side"),
        ),
        topLoadStepKg = 1.0,
        mode = LadderMode.LOAD,
    ),
    Ladder(
        "muscleup",
        listOf(
            LadderLevel("Muscle-Up Negative", "Jump to the top of the bar, chest over it, 4-5 s down through the transition"),
            LadderLevel("Jumping Muscle-Up", "Small jump to help the pull, then a slow negative"),
            LadderLevel("Muscle-Up", "Pull to the lower chest, lean over the bar, press to support"),
            LadderLevel("Strict Muscle-Up", "No kip, no leg drive. Slow pull, 2 s through the transition, lock out on top"),
        ),
        topLoadStepKg = 1.0,
    ),
    Ladder(
        "legraise",
        listOf(
            LadderLevel("Hanging Knee Raise", "Knees to chest, no swing"),
            LadderLevel("Hanging Leg Raise", "Legs straight to hip height or higher, no swing"),
            LadderLevel("Toes-to-Bar", "Straight legs, toes touch the bar, control the way down"),
        ),
        topLoadStepKg = 1.0,
    ),
    Ladder(
        "abwheel",
        listOf(
            LadderLevel("Ab Wheel Rollout", "From the knees, as far as the back stays flat"),
            LadderLevel("Ab Wheel Rollout to Wall", "From standing, roll out until the wheel hits a wall"),
            LadderLevel("Standing Ab Wheel Rollout", "From standing, full range"),
        ),
        topLoadStepKg = null,
    ),
    Ladder(
        "ringcurl",
        listOf(
            LadderLevel("Ring Curl", "Body at about 45 degrees, elbows stay high"),
            LadderLevel("Low Ring Curl", "Walk the feet forward until the body is nearly flat"),
            LadderLevel("One-Arm Ring Curl", "One hand on one ring, body angled. Reps per side"),
        ),
        topLoadStepKg = null,
    ),
    Ladder(
        "ringtri",
        listOf(
            LadderLevel("Ring Triceps Extension", "Rings at chest height, lean in, elbows forward, forehead to the hands"),
            LadderLevel("Low Ring Triceps Extension", "Rings at hip height, body more horizontal"),
            LadderLevel("Feet-Elevated Ring Triceps Extension", "Feet on a bench, rings low, full stretch"),
        ),
        topLoadStepKg = null,
    ),
    // Thursday's muscle-building half (v15). Isolation, so it adds chest and
    // rear-delt volume without adding more elbow-and-triceps fatigue to a week
    // that already presses on Wednesday, Saturday and Sunday.
    Ladder(
        "ringfly",
        listOf(
            LadderLevel("Incline Ring Fly", "Rings at hip height, lean in on the toes, arms wide and slightly bent, chest down between the rings"),
            LadderLevel("Ring Fly", "Rings just off the floor, push-up position, arms wide, deep stretch, hips in line"),
            LadderLevel("Feet-Elevated Ring Fly", "Feet on a bench, rings low, arms wide, deep stretch on the upper chest"),
        ),
        topLoadStepKg = 1.0,
    ),
    Ladder(
        "ringfacepull",
        listOf(
            LadderLevel("Standing Ring Face Pull", "Rings at head height, lean back about 30 degrees, hands to the ears, elbows high and wide"),
            LadderLevel("Ring Face Pull", "Body at about 45 degrees, hands to the ears, pause 1 s and squeeze"),
            LadderLevel("Low Ring Face Pull", "Rings low, body near horizontal, hands to the ears, elbows high"),
            LadderLevel("Feet-Elevated Ring Face Pull", "Feet on a bench, body horizontal, hands to the ears, pause and squeeze"),
        ),
        topLoadStepKg = 1.0,
    ),
    // Core on the rings (the L-raise appears in the intermediate ring programs).
    // Abs sat at the bottom of their weekly range. At the top level the next
    // step is a slower lowering, not a vest.
    Ladder(
        "ringlraise",
        listOf(
            LadderLevel("Ring Knee Raise", "Hang from the rings, knees to the chest, no swing, lower for 2 s"),
            LadderLevel("Ring Leg Raise", "Legs straight, raise to hip height or higher, rings steady, no swing"),
            LadderLevel("Ring Toes-to-Rings", "Straight legs, toes touch the rings, 3 s lowering. The mastery raise"),
        ),
        topLoadStepKg = null,
    ),
)

/**
 * Hold ladders: each level is a hold with its own start and ceiling in seconds.
 * The ceiling is the PASS MARK: every set has to reach it before the next level
 * opens, at that level's own (shorter) start. The top level's ceiling is the
 * mastery standard and is simply kept.
 */
data class HoldLevel(
    val name: String,
    val cue: String,
    val startSecs: Int,
    val capSecs: Int,
    /**
     * How many sets must reach the pass mark. Null = every set, which is right
     * for a lever or a planche (a hold the body either owns or does not). A
     * balance skill falls out of its attempts for reasons that are noise, so it
     * passes on "3 of 5 attempts", not on its worst one.
     */
    val passSets: Int? = null,
)

data class HoldLadder(val id: String, val levels: List<HoldLevel>)

/**
 * THE RINGS EVO SESSION (v18, Thursday) is rings only. Its two hold ladders
 * (support to the RTO L-sit, and the front lever) each end at the element that
 * means the move is mastered on the rings, and the muscle-up ladder is on this
 * day too. Level 1 of each is something he can do now (his logs: 21 ring dips,
 * 7 muscle-ups, a 39 s support hold, no planche, so there is no planche in the
 * plan), so nothing starts out of reach and the hard levels are the long game. Pass marks follow the
 * usual gymnastic-strength gates (support 30-60 s, tuck lever 20-30 s, advanced
 * tuck 10-15 s, one-leg and straddle 10 s) and are set a little lower on the
 * hard levels because a ring is less stable than a bar. The muscle-building
 * half of the day is rep ladders in LADDERS (ring fly, ring L-raise, ring face pull).
 *
 * What the other days already cover, so it is NOT here: bent-arm pulling and
 * pushing on rings (Saturday's push-up, row, curl and triceps ladders,
 * Sunday's dip and row) and the handstand press (Wednesday). Ladder
 * names are unique across every ladder in this file: a name in two ladders
 * would give one logged set two levels.
 */
val HOLD_LADDERS: List<HoldLadder> = listOf(
    HoldLadder(
        "support",
        listOf(
            HoldLevel("Ring Support Hold", "Arms locked, shoulders down, rings close to the body", 20, 40),
            HoldLevel("RTO Support Hold", "Rings turned out, elbows locked. The base for the muscle-up", 10, 30),
            HoldLevel("Tuck Ring L-Sit", "Support, knees pulled to the chest, hips just off the rings", 8, 20),
            HoldLevel("Ring L-Sit", "Support, legs straight out in front, toes at hip height or higher", 6, 20),
            HoldLevel("RTO Ring L-Sit", "L-sit with the rings turned out and the elbows locked. The mastery support", 5, 15),
        ),
    ),
    HoldLadder(
        "frontlever",
        listOf(
            HoldLevel("Hollow Ring Hang", "Hang with the shoulders pulled down, ribs down, knees at 90 degrees, hips tucked. The on-ramp", 15, 30),
            HoldLevel("Tuck Front Lever", "Hang, knees tucked, back flat, hips level with the shoulders. Arms straight", 8, 20),
            HoldLevel("Advanced Tuck Front Lever", "Hips open so the thighs are flat, back parallel to the floor", 6, 15),
            HoldLevel("One-Leg Front Lever", "One leg straight, one tucked. Swap legs every set", 5, 12),
            HoldLevel("Straddle Front Lever", "Both legs straight and wide, body horizontal", 4, 10),
            HoldLevel("Full Front Lever", "Body straight and horizontal, arms locked, rings by the hips. The mastery lever", 3, 8),
        ),
    ),
    // Handstand (v17). The one BALANCE skill in the plan, so it is the one hold
    // ladder done three times a week (Monday, Wednesday, Friday) in short blocks
    // instead of once on Thursday: balance is learned by frequent short practice,
    // while straight-arm strength holds load the tendons and stay weekly.
    // Gates follow the coaching consensus: about 30 s chest-to-wall and a
    // bail-out before any freestanding attempt, then 10 s, 30 s, and a minute.
    // Levels 2 to 5 pass on a count of attempts (see HoldLevel.passSets).
    HoldLadder(
        "handstand",
        listOf(
            HoldLevel("Chest-to-Wall Handstand", "Kick up so chest and toes touch the wall, hands 15 cm from it. Push the floor away, ribs in, head between the arms", 15, 30),
            HoldLevel("Heel-Pull Handstand", "Chest to the wall, lift one heel off it, then both. Hips stay over the shoulders. This is where balance starts", 5, 15, passSets = 3),
            HoldLevel("Kick-Up Balance", "Kick up a hand's width from the wall and let go of it. Only seconds with no wall contact count", 2, 10, passSets = 3),
            HoldLevel("Freestanding Handstand", "Kick up, stack the line, steer with the fingertips. Bail out by cartwheel when it goes", 10, 30, passSets = 3),
            HoldLevel("One-Minute Handstand", "A freestanding handstand held for a full minute. The mastery balance", 30, 60, passSets = 2),
        ),
    ),
    // Back lever (v21, his ask). The German hang is the on-ramp: it opens the
    // shoulder into extension and loads the biceps tendon gently before any
    // lever puts bodyweight through it. v22 set its pass at 20 s: trained once a
    // week, 30 s at +2 s a session would have kept the lever away for ten weeks,
    // and 10-20 s holds are the prep the review pass asked for. Gates follow the
    // usual coaching ladder (tuck 20 s, advanced tuck 15 s, one leg and
    // straddle about 12 s, full 10 s).
    // The back lever is easier than the front lever, so the top hold is longer.
    HoldLadder(
        "backlever",
        listOf(
            HoldLevel("German Hang", "From a skin-the-cat, lower the feet behind you, arms straight, shoulders open. Breathe and relax into it", 10, 20),
            HoldLevel("Tuck Back Lever", "Inverted, knees tucked, back flat and facing up, hips level with the shoulders. Arms locked", 8, 20),
            HoldLevel("Advanced Tuck Back Lever", "Hips open so the thighs are in line with the torso, back flat. Arms locked", 6, 15),
            HoldLevel("One-Leg Back Lever", "One leg straight, one tucked, body horizontal. Swap legs every set", 5, 12),
            HoldLevel("Straddle Back Lever", "Both legs straight and wide, body horizontal, glutes tight", 4, 12),
            HoldLevel("Full Back Lever", "Legs together, one straight line from the shoulders to the toes, face down. The mastery lever", 3, 10),
        ),
    ),
)

private val LADDER_BY_NAME: Map<String, Pair<Ladder, Int>> =
    LADDERS.flatMap { l -> l.levels.mapIndexed { i, lv -> norm(lv.name) to (l to i) } }.toMap()

private val HOLD_LADDER_BY_NAME: Map<String, Pair<HoldLadder, Int>> =
    HOLD_LADDERS.flatMap { l -> l.levels.mapIndexed { i, lv -> norm(lv.name) to (l to i) } }.toMap()

fun ladderFor(name: String): Ladder? = LADDER_BY_NAME[norm(name)]?.first

fun ladderById(id: String?): Ladder? = LADDERS.firstOrNull { it.id == id }

fun ladderLevelOf(name: String): Int? = LADDER_BY_NAME[norm(name)]?.second ?: HOLD_LADDER_BY_NAME[norm(name)]?.second

fun holdLadderFor(name: String): HoldLadder? = HOLD_LADDER_BY_NAME[norm(name)]?.first

fun holdLadderById(id: String?): HoldLadder? = HOLD_LADDERS.firstOrNull { it.id == id }

/** Every logged name that belongs to some ladder. */
fun isLadderName(name: String): Boolean = norm(name) in LADDER_BY_NAME || norm(name) in HOLD_LADDER_BY_NAME

// ─── Reading the history ──────────────────────────────────────────────────

/** One past session of one exercise, completed sets with reps only. */
data class PastSession(
    val date: String,
    val createdAt: Long,
    /** norm()ed exercise name as logged. */
    val key: String,
    val sets: List<PrevSet>,
    val deload: Boolean,
) {
    val workKg: Double get() = sets.maxOf { it.weight }
    val working: List<PrevSet> get() = sets.filter { it.weight == workKg }
    val firstReps: Int get() = working.first().reps
}

/**
 * Past sessions for any of `names`, NEWEST FIRST. Today's logs are skipped:
 * a second run of today's session is measured against last week. The same
 * exercise twice on one date is one session.
 */
fun pastSessions(logs: List<ActivityLog>, names: Collection<String>, today: String?): List<PastSession> {
    val keys = names.map { norm(it) }.toSet()
    val seen = HashSet<String>()
    val out = ArrayList<PastSession>()
    logs
        .filter { it.activityType == "Workout" && it.date != today }
        .sortedWith(compareByDescending<ActivityLog> { it.date }.thenByDescending { it.createdAt })
        .forEach { log ->
            logExercises(log).forEach inner@{ ex ->
                val k = norm(ex.name)
                if (k !in keys) return@inner
                val done = ex.sets
                    .filter { it.completed && it.reps in 1..TYPO_REPS }
                    .map { PrevSet(it.reps, it.weight, it.rpe, it.tempo, it.band) }
                if (done.isEmpty()) return@inner
                if (!seen.add(log.date + "|" + k)) return@inner
                out.add(PastSession(log.date, log.createdAt, k, done, log.phase == PhaseKey.DELOAD.wire))
            }
        }
    return out
}

/** No ladder move in this plan is ever done for more reps (or seconds) than this in one set. */
private const val TYPO_REPS = 300

private fun pickSet(sets: List<PrevSet>, i: Int): PrevSet = sets.getOrNull(i) ?: sets.last()

private fun clampInto(reps: Int, range: RepRange): Int = minOf(range.max.toInt(), maxOf(range.min, reps))

/** What the next session of one exercise should be. */
data class Prescription(
    /** The exercise to do, which for a ladder is the level's name. */
    val name: String,
    /** Added kg. 0 = bodyweight. */
    val loadKg: Double,
    /** One entry per set. Seconds for a hold. */
    val reps: List<Int>,
    val reason: String,
    val tone: Tone,
    val ladderId: String? = null,
    val level: Int? = null,
    val levelCount: Int? = null,
    val levelCue: String? = null,
    /** A note about the load. */
    val shared: String? = null,
    val technique: String? = null,
)

/** Reps for set i when the load and the level stay put: the double progression step. */
private fun inRangeStep(last: PrevSet, range: RepRange, topNote: String): Pair<Int, String> {
    val max = range.max.toInt()
    return when {
        (last.rpe ?: 0) >= 10 && last.reps < max -> last.reps to "Failure last time. Repeat"
        last.reps >= max -> max to topNote
        last.reps < range.min -> minOf(max, last.reps + 1) to "Build to ${range.min}"
        else -> (last.reps + 1) to "${last.reps} last time. One more"
    }
}

// ─── Ladders ──────────────────────────────────────────────────────────────

/**
 * The next session of a ladder move.
 *
 * `planName` is where a ladder with no history starts, and for a LOAD ladder
 * the level at which the vest goes on. `forcedLevel` is the picker in the
 * runner: a level chosen by hand is taken as given.
 */
fun prescribeLadder(
    ladder: Ladder,
    planName: String,
    target: String,
    sets: Int,
    logs: List<ActivityLog>,
    today: String?,
    deload: Boolean,
    forcedLevel: Int? = null,
    kind: ExerciseKind = ExerciseKind.ACCESSORY,
    equipment: Equipment = Equipment(),
): Prescription {
    val n = maxOf(1, sets)
    val range = parseRepTarget(target)?.takeIf { !it.open } ?: RepRange(8, 12.0, false)
    val max = range.max.toInt()
    val top = ladder.levels.lastIndex
    val all = pastSessions(logs, ladder.levels.map { it.name }, today)

    val planLevel = ladder.levels.indexOfFirst { norm(it.name) == norm(planName) }.coerceAtLeast(0)
    val current = (forcedLevel ?: all.firstOrNull()?.let { ladderLevelOf(it.key) } ?: planLevel).coerceIn(0, top)

    fun at(level: Int, kg: Double, reps: List<Int>, reason: String, tone: Tone, technique: String? = null) = Prescription(
        name = ladder.levels[level].name,
        loadKg = kg,
        reps = reps,
        reason = reason,
        tone = tone,
        ladderId = ladder.id,
        level = level,
        levelCount = ladder.levels.size,
        levelCue = ladder.levels[level].cue,
        technique = technique,
    )

    val atLevel = all.filter { ladderLevelOf(it.key) == current }
    val last = atLevel.firstOrNull()
        ?: return at(
            current, 0.0, List(n) { range.min },
            if (forcedLevel != null) "New level. Start at ${range.min}" else "First time. Start at ${range.min}",
            Tone.HOLD,
        )
    val workKg = last.workKg
    val tech = last.working.first().tempo

    if (deload) {
        return at(current, workKg, List(n) { i -> pickSet(last.working, i).reps }, "Deload. Same level, same reps", Tone.HOLD, tech)
    }
    if (forcedLevel != null) {
        val reps = List(n) { i -> inRangeStep(pickSet(last.working, i), range, "At the top. Hold $max").first }
        return at(current, workKg, reps, "Level picked by hand", Tone.HOLD, tech)
    }

    val recent = atLevel.filter { !it.deload && it.workKg == workKg }.take(2)
    val topNow = reachedTop(last.working, range, kind)
    val groundOut = last.working.any { (it.rpe ?: 0) >= 10 }
    // Owned: the top once, or twice when it was a grind to failure.
    val owned = topNow && (!groundOut || (recent.size == 2 && recent.all { reachedTop(it.working, range, kind) }))

    val loadMode = ladder.mode == LadderMode.LOAD && current >= planLevel && ladder.topLoadStepKg != null

    // v25: the top of the range on a BAND is not a harder level or a vest, it is
    // a lighter band. Same level, the reps start again at the bottom.
    val bandUsed = commonBand(last.working)
    if (owned && !last.deload && bandUsed != null) {
        return at(
            current, workKg, List(n) { range.min },
            "Top of range on the " + bandLabel(bandUsed)!!.lowercase() + ". Go one band lighter",
            Tone.UP, tech,
        )
    }

    if (owned && !last.deload) {
        if (loadMode) {
            val vestMax = equipment.vestMaxKg
            if (workKg < vestMax) {
                val nextKg = if (workKg <= 0.0) {
                    val want = clampInto(range.min + 1, range)
                    val est = roundWhole(loadForReps(ladder.levels[current].name, last.firstReps, 0.0, want))
                    maxOf(equipment.vestStepKg, minOf(est, roundWhole(BodyMass.kg * 0.10)))
                } else roundToPlate(workKg + equipment.vestStepKg)
                val kgNext = minOf(nextKg, vestMax)
                val reps = List(n) { i ->
                    clampInto(predictReps(ladder.levels[current].name, pickSet(last.working, i).reps, workKg, kgNext), range)
                }
                val why = if (workKg <= 0.0) "Top of range. Vest on: ${kg(kgNext)} kg" else "Top of range. Vest +${kg(kgNext - workKg)} kg"
                return at(current, kgNext, reps, why, Tone.UP)
            }
            if (current < top) {
                return at(current + 1, 0.0, List(n) { range.min }, "Vest maxed at ${kg(vestMax)} kg. Next level, bodyweight", Tone.UP)
            }
            return at(current, workKg, List(n) { max }, "Top level, vest maxed. Slow the lowering", Tone.HOLD, "slow")
        }
        if (current < top) {
            return at(current + 1, 0.0, List(n) { range.min }, "Top of range owned. Next level", Tone.UP)
        }
        val step = ladder.topLoadStepKg
        if (step != null) {
            val nextKg = roundToPlate(workKg + step)
            val reps = List(n) { i ->
                clampInto(predictReps(ladder.levels[current].name, pickSet(last.working, i).reps, workKg, nextKg), range)
            }
            return at(current, nextKg, reps, if (workKg > 0) "Top of range. +${kg(step)} kg" else "Top level owned. Add ${kg(step)} kg", Tone.UP)
        }
        return at(current, 0.0, List(n) { max }, "Top level, top of range. Slow the lowering", Tone.HOLD, "slow")
    }

    if (recent.size == 2 && recent.all { it.firstReps < range.min }) {
        if (workKg > 0) {
            val stepDown = if (loadMode) equipment.vestStepKg else (ladder.topLoadStepKg ?: 1.0)
            val nextKg = maxOf(0.0, roundToPlate(workKg - stepDown))
            return at(current, nextKg, List(n) { range.min }, "Short of ${range.min} twice. Drop to ${kg(nextKg)} kg", Tone.DOWN)
        }
        if (current > 0) {
            val mid = (range.min + max) / 2
            return at(current - 1, 0.0, List(n) { mid }, "Short of ${range.min} twice. One level back", Tone.DOWN)
        }
    }

    val topNote = when {
        loadMode -> "At the top. Vest next"
        current < top -> "At the top. Next level once it is clean"
        ladder.topLoadStepKg != null -> "At the top. Load next"
        else -> "At the top. Slow the lowering"
    }
    var tone = Tone.HOLD
    var reason = topNote
    val reps = List(n) { i ->
        val p = pickSet(last.working, i)
        val (r, why) = inRangeStep(p, range, topNote)
        if (i == 0) {
            reason = why
            tone = if (r > p.reps) Tone.UP else Tone.HOLD
        }
        r
    }
    return at(current, workKg, reps, reason, tone, tech)
}

/**
 * The next session of a hold ladder: +2 s a session (+3 s past 30 s) up to
 * the level's ceiling, then the next level at its own start.
 */
fun prescribeHoldLadder(
    ladder: HoldLadder,
    planName: String,
    sets: Int,
    logs: List<ActivityLog>,
    today: String?,
    deload: Boolean,
    forcedLevel: Int? = null,
): Prescription {
    val n = maxOf(1, sets)
    val top = ladder.levels.lastIndex
    val all = pastSessions(logs, ladder.levels.map { it.name }, today)
    val planLevel = ladder.levels.indexOfFirst { norm(it.name) == norm(planName) }.coerceAtLeast(0)
    val current = (forcedLevel ?: all.firstOrNull()?.let { ladderLevelOf(it.key) } ?: planLevel).coerceIn(0, top)
    val lv = ladder.levels[current]

    fun at(level: Int, secs: Int, reason: String, tone: Tone, count: Int = n) = Prescription(
        name = ladder.levels[level].name,
        loadKg = 0.0,
        reps = List(count) { secs },
        reason = reason,
        tone = tone,
        ladderId = ladder.id,
        level = level,
        levelCount = ladder.levels.size,
        levelCue = ladder.levels[level].cue,
    )

    val last = all.firstOrNull { ladderLevelOf(it.key) == current }
        ?: return at(
            current, lv.startSecs,
            if (forcedLevel != null) "New level. Hold ${lv.startSecs}s" else "First time. Hold ${lv.startSecs}s. Harder if easy",
            Tone.HOLD,
        )
    // What the last session earned at this level. A lever or planche is owned
    // only when its WEAKEST set holds, so that is the number. A balance level
    // passes on a count of attempts, so it is the passSets-th best attempt: one
    // good attempt cannot drag the target up and two early falls cannot hold
    // the level back.
    val held = last.sets.map { it.reps }.sortedDescending()
    val need = lv.passSets
    val earned = if (need == null) held.last() else held.getOrElse(need - 1) { held.last() }
    val enough = need == null || held.size >= need
    if (deload || forcedLevel != null) return at(current, earned, if (deload) "Deload. Same hold" else "Level picked by hand", Tone.HOLD)
    // Falling is how a balance attempt ends, so only a strength hold reads RPE 10 as a failure set.
    if (need == null && last.sets.any { (it.rpe ?: 0) >= 10 }) return at(current, earned, "Failure last time. Match ${earned}s", Tone.HOLD)
    if (enough && earned >= lv.capSecs) {
        if (current < top) {
            val nx = ladder.levels[current + 1]
            return at(current + 1, nx.startSecs, "${lv.capSecs}s owned. Next: ${nx.name}", Tone.UP)
        }
        // Mastered: one hold keeps it, and the rest of the time goes to the next skill.
        return at(current, lv.capSecs, "Mastered. One ${lv.capSecs}s hold keeps it", Tone.HOLD, count = 1)
    }
    val raw = minOf(lv.capSecs, earned + holdStep(earned))
    val next = if (need != null) maxOf(raw, lv.startSecs) else raw
    val reason = when {
        need == null -> "${earned}s last time. +${next - earned}s"
        !enough -> "Only ${held.size} attempts logged. Log $need to pass. Aim ${next}s"
        else -> "$need attempts held ${earned}s. Aim ${next}s"
    }
    return at(current, next, reason, Tone.UP)
}

// ─── Entry point ──────────────────────────────────────────────────────────

/**
 * The prescription for one planned exercise, or null when it is not a ladder
 * move - those keep the per-lift rule in Progression.kt.
 */
fun prescribe(
    @Suppress("UNUSED_PARAMETER") program: WorkoutProgram,
    p: PlannedExercise,
    logs: List<ActivityLog>,
    today: String?,
    deload: Boolean,
    forcedLevel: Int? = null,
    equipment: Equipment = Equipment(),
): Prescription? {
    if (p.kind == ExerciseKind.WARMUP) return null
    if (p.timed) {
        val hl = holdLadderFor(p.name) ?: return null
        return prescribeHoldLadder(hl, p.name, p.sets, logs, today, deload, forcedLevel)
    }
    val ladder = ladderFor(p.name) ?: return null
    return prescribeLadder(ladder, p.name, p.reps, p.sets, logs, today, deload, forcedLevel, p.kind, equipment)
}

/**
 * norm()ed names that appear on more than one lifting day WITH THE SAME TARGET.
 * Those share one history across the week: the lateral raise on three days at
 * 12-20 is one load that progresses three times a week. The weighted pull-up
 * at 6-10 on Wednesday and 3-6 on Saturday is two tracks, each read off its
 * own day, or the heavy day would look like a miss on the light one.
 */
fun sharedAcrossDays(program: WorkoutProgram, venue: Venue = Venue.GYM): Set<String> {
    val build = program.phases[PhaseKey.BUILD]
    val gym = build?.days ?: BUILD_DAYS
    // v21: a home session reads the home week. A day with no twin is the gym day.
    val days = if (venue == Venue.HOME) gym + (build?.homeDays ?: HOME_DAYS) else gym
    val targets = HashMap<String, MutableSet<String>>()
    val count = HashMap<String, Int>()
    DayKey.ORDER.forEach { d ->
        days[d]?.exercises?.forEach { ex ->
            val k = norm(ex.name)
            targets.getOrPut(k) { HashSet() }.add(ex.reps.trim())
        }
        days[d]?.exercises?.map { norm(it.name) }?.toSet()?.forEach { k -> count[k] = (count[k] ?: 0) + 1 }
    }
    return count.filter { (k, c) -> c > 1 && (targets[k]?.size ?: 0) == 1 }.keys
}

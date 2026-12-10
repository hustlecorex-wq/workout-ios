package com.hustlecorex.workout

import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.Equipment
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.HOLD_LADDERS
import com.hustlecorex.workout.domain.HOME_DAYS
import com.hustlecorex.workout.domain.Implement
import com.hustlecorex.workout.domain.LADDERS
import com.hustlecorex.workout.domain.LoggedExercise
import com.hustlecorex.workout.domain.LoggedSet
import com.hustlecorex.workout.domain.Muscle
import com.hustlecorex.workout.domain.PROGRAM_VERSION
import com.hustlecorex.workout.domain.PhaseKey
import com.hustlecorex.workout.domain.PlannedExercise
import com.hustlecorex.workout.domain.Tone
import com.hustlecorex.workout.domain.Venue
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.buildLastUsedMap
import com.hustlecorex.workout.domain.dayFor
import com.hustlecorex.workout.domain.hasHomeTwin
import com.hustlecorex.workout.domain.holdLadderFor
import com.hustlecorex.workout.domain.implementOf
import com.hustlecorex.workout.domain.isLadderName
import com.hustlecorex.workout.domain.isMaxTest
import com.hustlecorex.workout.domain.ladderFor
import com.hustlecorex.workout.domain.maxTestBase
import com.hustlecorex.workout.domain.musclesOf
import com.hustlecorex.workout.domain.norm
import com.hustlecorex.workout.domain.normalizeProgram
import com.hustlecorex.workout.domain.orderedExercises
import com.hustlecorex.workout.domain.plannedMuscleSets
import com.hustlecorex.workout.domain.prescribe
import com.hustlecorex.workout.domain.sharedAcrossDays
import com.hustlecorex.workout.domain.suggestExercise
import com.hustlecorex.workout.domain.PrevSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The ladder rules and the v21 plan's shape. Same idea as ProgressionTest:
 * every case here is one where a wrong answer would still look plausible.
 *
 * The ladder MECHANICS run on fixed fixtures (the planned exercise as v20 wrote
 * it), so a plan change cannot quietly change what a mechanics test proves.
 * The PLAN tests read BUILD_DAYS and HOME_DAYS as they stand.
 */
class LaddersTest {

    private val program = buildDefaultProgram(0L)

    private var clock = 1_000L

    private fun log(date: String, title: String, vararg ex: LoggedExercise, phase: String = "build") = ActivityLog(
        id = "l$date$title",
        date = date,
        createdAt = clock++,
        workoutName = title,
        phase = phase,
        dayKey = "monday",
        duration = 60,
        exercises = ex.toList(),
    )

    private fun ex(name: String, vararg reps: Int, kg: Double = 0.0, rpe: Int? = null) =
        LoggedExercise(name = name, sets = reps.map { LoggedSet(reps = it, weight = kg, rpe = rpe) })

    // ─── Fixtures: the planned exercises the mechanics tests were written on ─

    private fun fx(name: String, sets: Int, reps: String, kind: ExerciseKind = ExerciseKind.ACCESSORY, weighted: Boolean = false, timed: Boolean = false) =
        PlannedExercise(id = "fx_" + norm(name), name = name, sets = sets, reps = reps, kind = kind, weighted = weighted, timed = timed)

    private val hspu = fx("Handstand Push-Up", 3, "4-8", ExerciseKind.MAIN)
    private val ringCurl = fx("Ring Curl", 3, "8-15")
    private val muscleUp = fx("Muscle-Up", 3, "3-5", ExerciseKind.MAIN)
    private val ringPushUp = fx("Feet-Elevated Ring Push-Up", 3, "8-15")
    private val support = fx("Ring Support Hold", 2, "40", ExerciseKind.CORE, timed = true)
    private val frontLever = fx("Tuck Front Lever", 3, "20", ExerciseKind.MAIN, timed = true)
    private val ringLegRaise = fx("Ring Leg Raise", 3, "8-15", ExerciseKind.CORE)
    private val ringFly = fx("Incline Ring Fly", 3, "8-15")
    private val facePull = fx("Standing Ring Face Pull", 2, "12-20")

    // In training order: Wed, Thu, Fri, Sat, then Monday (v23).
    private val LIFT_DAYS = listOf(DayKey.WEDNESDAY, DayKey.THURSDAY, DayKey.FRIDAY, DayKey.SATURDAY, DayKey.MONDAY)

    private fun plan(day: DayKey, name: String) = BUILD_DAYS.getValue(day).exercises.first { norm(it.name) == norm(name) }

    /** Which skill ladders a day trains, in order. */
    private fun skillIds(day: DayKey, days: Map<DayKey, com.hustlecorex.workout.domain.DayPlan> = BUILD_DAYS) =
        days.getValue(day).exercises.mapNotNull { if (it.timed) holdLadderFor(it.name)?.id else ladderFor(it.name)?.id }

    // ─── The plan itself (v21) ────────────────────────────────────────────

    @Test
    fun `v21 is the gym week, upper and lower in turn, each lifting day with a home twin`() {
        assertEquals(39, PROGRAM_VERSION)
        assertEquals(listOf("Upper A", "Lower A", "Upper B", "Lower B", "Upper C"), LIFT_DAYS.map { BUILD_DAYS.getValue(it).title })
        assertEquals(LIFT_DAYS.map { BUILD_DAYS.getValue(it).title + " · Home" }, LIFT_DAYS.map { HOME_DAYS.getValue(it).title })
        assertTrue(BUILD_DAYS.getValue(DayKey.SUNDAY).isRest)
        assertTrue(BUILD_DAYS.getValue(DayKey.TUESDAY).isRest)
        assertEquals(LIFT_DAYS.toSet(), HOME_DAYS.keys)
        LIFT_DAYS.forEach { assertTrue("$it has a twin", hasHomeTwin(program, PhaseKey.BUILD, it)) }
        listOf(DayKey.SUNDAY, DayKey.TUESDAY).forEach { assertTrue("$it has no twin", !hasHomeTwin(program, PhaseKey.BUILD, it)) }
    }

    @Test
    fun `priority muscles get the volume the research asked for`() {
        val all = BUILD_DAYS.values.flatMap { it.exercises }
        fun sets(vararg names: String) = all.filter { norm(it.name) in names.map(::norm) }.sumOf { it.sets }
        // Side delts on all five days.
        assertEquals(18, sets("Cable Lateral Raise", "Machine Lateral Raise", "Lateral Raise"))
        assertEquals(5, LIFT_DAYS.count { d -> BUILD_DAYS.getValue(d).exercises.any { musclesOf(it.name)[Muscle.SIDE_DELTS] == 1.0 } })
        // Arms: the weakest part of the photos. v36: a second Bayesian curl on Saturday.
        assertEquals(14, sets("Bayesian Cable Curl", "Incline Dumbbell Curl", "Hammer Curl"))
        assertEquals(11, sets("Dumbbell Overhead Triceps Extension", "Triceps Pushdown", "One-Arm Overhead Triceps Extension"))
        // Upper chest pressed twice at 30 degrees, plus the incline fly (v24: all dumbbells, v29: fly at 4 sets).
        assertEquals(11, sets("Incline Dumbbell Press", "Incline Dumbbell Fly"))
        // v36: the pec deck for the middle and lower chest. Chest lands at 18, the top of its band.
        assertEquals(3, sets("Pec Deck"))
        assertEquals(18.0, plannedMuscleSets(program)[Muscle.CHEST]!!, 0.01)
        assertEquals(19.0, plannedMuscleSets(program)[Muscle.BICEPS]!!, 0.01)
        // v22: one hard day each for the muscle-up and the HSPU.
        assertEquals(7, sets("Muscle-Up")) // v38: Wednesday 3 + Saturday 4
        assertEquals(3, sets("Handstand Push-Up"))
        assertEquals(8, sets("Standing Calf Raise"))
    }

    @Test
    fun `every muscle lands inside its weekly band at the gym and at home`() {
        val gym = plannedMuscleSets(program)
        Muscle.entries.forEach { m ->
            val v = gym[m] ?: 0.0
            assertTrue("gym ${m.label} $v not in ${m.targetLo}-${m.targetHi}", v >= m.targetLo && v <= m.targetHi)
        }
        // The home week, the same way: every lifting day swapped for its twin.
        val home = program.copy(phases = program.phases.mapValues { (_, p) -> p.copy(days = p.days + p.homeDays) })
        val atHome = plannedMuscleSets(home)
        Muscle.entries.forEach { m ->
            val v = atHome[m] ?: 0.0
            assertTrue("home ${m.label} $v not in ${m.targetLo}-${m.targetHi}", v >= m.targetLo && v <= m.targetHi)
        }
    }

    @Test
    fun `each home twin trains the same muscles as its gym day, within a few sets`() {
        LIFT_DAYS.forEach { d ->
            fun perMuscle(days: Map<DayKey, com.hustlecorex.workout.domain.DayPlan>): Map<Muscle, Double> {
                val out = HashMap<Muscle, Double>()
                days.getValue(d).exercises.forEach { e -> musclesOf(e.name).forEach { (m, s) -> out[m] = (out[m] ?: 0.0) + e.sets * s } }
                return out
            }
            val gym = perMuscle(BUILD_DAYS)
            val home = perMuscle(HOME_DAYS)
            Muscle.entries.forEach { m ->
                val g = gym[m] ?: 0.0
                val h = home[m] ?: 0.0
                // A muscle the gym day trains with 3+ sets is trained at home too.
                if (g >= 3.0) assertTrue("$d ${m.label}: gym $g, home $h", h >= g - 4.0)
            }
        }
    }

    @Test
    fun `the home twins need nothing but dumbbells, a bench and the floor`() {
        val gymOnly = setOf(Implement.MACHINE, Implement.BARBELL, Implement.BELT, Implement.VEST)
        HOME_DAYS.values.flatMap { it.exercises }.forEach { e ->
            assertTrue("${e.name} needs gym kit", implementOf(e.name) !in gymOnly)
            assertTrue("${e.name} needs rings or a bar", !e.name.contains("Ring") && !e.name.contains("Pull-Up") && !e.name.contains("Lever"))
        }
        // The handstand still moves forward at home: same block, same days (v38: every lifting day).
        LIFT_DAYS.forEach { d ->
            assertEquals("handstand", skillIds(d, HOME_DAYS).first())
        }
    }

    @Test
    fun `the skills sit first, and Thursday gives the elbows a light day`() {
        val days = LIFT_DAYS.associateWith { skillIds(it) }
        fun on(id: String) = LIFT_DAYS.filter { id in days.getValue(it) }
        // v38, his ask: the handstand every lifting day until mastered.
        assertEquals(LIFT_DAYS, on("handstand"))
        assertEquals(listOf(DayKey.WEDNESDAY, DayKey.SATURDAY), on("frontlever"))
        // v22, from the review pass: the back lever starts from zero, so once a week this block.
        assertEquals(listOf(DayKey.MONDAY), on("backlever"))
        // v38: the muscle-up twice a week, 72 h apart.
        assertEquals(listOf(DayKey.WEDNESDAY, DayKey.SATURDAY), on("muscleup"))
        assertEquals(listOf(DayKey.FRIDAY), on("hspu"))
        // Thursday trains no elbow skill: only the wall handstand (v38). Its warm-up practises the transition, feet down.
        assertTrue(days.getValue(DayKey.THURSDAY).none { it != "legraise" && it != "handstand" })
        assertTrue(BUILD_DAYS.getValue(DayKey.THURSDAY).exercises.first().note!!.contains("transitions"))
        // Every skill comes before every plain lift of its day.
        LIFT_DAYS.forEach { d ->
            val ex = BUILD_DAYS.getValue(d).exercises.filter { it.kind != ExerciseKind.WARMUP }
            val firstPlain = ex.indexOfFirst { holdLadderFor(it.name) == null && ladderFor(it.name)?.id !in setOf("muscleup", "hspu") }
            val lastSkill = ex.indexOfLast { holdLadderFor(it.name) != null || ladderFor(it.name)?.id in setOf("muscleup", "hspu") }
            assertTrue("$d has a lift before a skill", lastSkill < firstPlain)
        }
    }

    @Test
    fun `the two levers never share a session, and the back lever never follows curls`() {
        LIFT_DAYS.forEach { d ->
            val ids = skillIds(d)
            assertTrue("$d has both levers", !("frontlever" in ids && "backlever" in ids))
            val ex = BUILD_DAYS.getValue(d).exercises
            val bl = ex.indexOfFirst { holdLadderFor(it.name)?.id == "backlever" }
            if (bl >= 0) assertTrue("$d curls before the back lever", ex.take(bl).none { musclesOf(it.name)[Muscle.BICEPS] == 1.0 })
            // The muscle-up never comes after heavy pulling, the HSPU never after heavy pressing.
            val mu = ex.indexOfFirst { ladderFor(it.name)?.id == "muscleup" }
            if (mu >= 0) assertTrue(ex.take(mu).none { musclesOf(it.name)[Muscle.LATS] == 1.0 })
            val press = ex.indexOfFirst { ladderFor(it.name)?.id == "hspu" }
            if (press >= 0) assertTrue(ex.take(press).none { musclesOf(it.name)[Muscle.CHEST] == 1.0 })
        }
    }

    @Test
    fun `the back lever starts at the German hang and ends at the full lever`() {
        val bl = HOLD_LADDERS.first { it.id == "backlever" }.levels.map { it.name }
        assertEquals("German Hang", bl.first())
        assertEquals("Full Back Lever", bl.last())
        val start = prescribe(program, plan(DayKey.MONDAY, "German Hang"), emptyList(), "2026-11-02", false)!!
        assertEquals("German Hang", start.name)
        assertEquals(listOf(10, 10, 10), start.reps)
        // 20 s on every set opens the tuck lever at its own start.
        val owned = listOf(log("2026-10-25", "Upper C", ex("German Hang", 20, 21, 20)))
        val next = prescribe(program, plan(DayKey.MONDAY, "German Hang"), owned, "2026-11-02", false)!!
        assertEquals("Tuck Back Lever", next.name)
        assertEquals(listOf(8, 8, 8), next.reps)
    }

    @Test
    fun `the gym racks are uncapped in 2 kg steps, home keeps the Settings cap`() {
        val home = Equipment()
        val gym = home.at(Venue.GYM)
        assertEquals(16.0, home.capFor("Incline Dumbbell Press")!!, 0.0)
        assertEquals(1.0, home.stepFor("Incline Dumbbell Press"), 0.0)
        assertEquals(50.0, gym.capFor("Incline Dumbbell Press")!!, 0.0)
        assertEquals(2.0, gym.stepFor("Incline Dumbbell Press"), 0.0)
        // The vest is his own vest wherever he trains.
        assertEquals(home.vestMaxKg, gym.vestMaxKg, 0.0)
        // v32: a sled moves one plate a side, 2 x 1.25 at the gym.
        assertEquals(2.5, gym.stepFor("Hack Squat"), 0.0)
        // At the gym, 16 kg is not the top: no capped ladder. At 12 reps 18 kg
        // (+12.5%) would land under 8, so the reps climb first, then 18.
        val atGym = suggestExercise("Incline Dumbbell Press", "8-12", 3, weighted = true, history = listOf(List(3) { PrevSet(12, 16.0) }), equipment = gym)
        assertEquals(16.0, atGym[0].weight, 0.0)
        assertEquals(null, atGym[0].technique)
        assertTrue(atGym[0].reason, atGym[0].reason.startsWith("18 kg after"))
        val past = suggestExercise("Incline Dumbbell Press", "8-12", 3, weighted = true, history = listOf(List(2) { PrevSet(14, 16.0) } + PrevSet(15, 16.0, out = true)), equipment = gym)
        assertEquals(18.0, past[0].weight, 0.0)
        val atHome = suggestExercise("Incline Dumbbell Press", "8-12", 3, weighted = true, history = listOf(List(3) { PrevSet(12, 16.0) }), equipment = home)
        assertEquals(16.0, atHome[0].weight, 0.0)
    }

    @Test
    fun `picking home swaps the whole day for its twin, and the max test waits for the gym`() {
        val build = PhaseKey.BUILD
        assertEquals(HOME_DAYS.getValue(DayKey.FRIDAY), dayFor(program, build, DayKey.FRIDAY, 2, Venue.HOME))
        assertEquals(BUILD_DAYS.getValue(DayKey.FRIDAY), dayFor(program, build, DayKey.FRIDAY, 2, Venue.GYM))
        // Test week: the gym Wednesday is the test, the home Wednesday is the plain twin.
        assertTrue(dayFor(program, build, DayKey.WEDNESDAY, 5)!!.exercises.any { isMaxTest(it.name) })
        assertEquals(HOME_DAYS.getValue(DayKey.WEDNESDAY), dayFor(program, build, DayKey.WEDNESDAY, 5, Venue.HOME))
        // A rest day is the same wherever he is.
        assertTrue(dayFor(program, build, DayKey.TUESDAY, 2, Venue.HOME)!!.isRest)
        // The deload twin is derived like the gym deload.
        val d = dayFor(program, PhaseKey.DELOAD, DayKey.WEDNESDAY, 6, Venue.HOME)!!
        assertEquals("Upper A · Home", d.title)
        assertEquals(3, d.exercises.first { it.name == "Chest-to-Wall Handstand" }.sets)
        assertEquals(2, d.exercises.first { it.name == "One-Arm Dumbbell Row" }.sets)
    }

    @Test
    fun `the v21 migration drops the old day orders and keeps everything that is his`() {
        val old = program.copy(
            version = 20,
            exerciseNotes = mapOf("lateralraise" to "door frame"),
            completedDates = mapOf("build:wednesday" to listOf("2026-10-21")),
            exerciseOrder = mapOf("upperhorizontal" to listOf("quickwarmup", "weighteddip"), "uppervertical" to listOf("quickwarmup")),
            phases = program.phases.mapValues { (_, p) -> p.copy(homeDays = emptyMap()) },
        )
        val up = normalizeProgram(old)
        assertEquals(PROGRAM_VERSION, up.version)
        assertTrue(up.exerciseOrder.isEmpty())
        assertEquals(old.exerciseNotes, up.exerciseNotes)
        assertEquals(old.completedDates, up.completedDates)
        assertEquals(HOME_DAYS, up.phases.getValue(PhaseKey.BUILD).homeDays)
        // Already on v21: nothing is rewritten.
        val mine = program.copy(exerciseOrder = mapOf("uppera" to listOf("quickwarmup", "weighteddip")))
        assertEquals(mine, normalizeProgram(mine))
    }

    // ─── v20: the end-of-block max test ──────────────────────────────────

    @Test
    fun `Wednesday of the last build week is the max test and every other day stays the plan`() {
        val build = PhaseKey.BUILD
        val wed = BUILD_DAYS.getValue(DayKey.WEDNESDAY)
        val test = dayFor(program, build, DayKey.WEDNESDAY, 5)!!
        val names = test.exercises.map { norm(it.name) }
        // Fresh: straight after the warm-up and the handstand block.
        assertEquals(listOf("quickwarmup", "upperprimer", "chesttowallhandstand", "maxpulluptest", "maxdiptest", "maxpushuptest"), names.take(6))
        // The heavy compounds it replaces are gone that day, nothing else is (v38: the muscle-up too).
        assertTrue(names.none { it in setOf("handstandpushup", "weightedpullup", "weighteddip", "muscleup") })
        assertEquals(wed.exercises.size - 3 + 3, test.exercises.size)
        // Same title, so history, ticks and the saved order still line up.
        assertEquals(wed.title, test.title)
        assertTrue(test.focus!!.startsWith("Max-rep test"))
        assertTrue(test.exercises.filter { isMaxTest(it.name) }.all { it.sets == 1 && it.reps == "Max" })
        // Every other week, day and phase is the plan as written.
        assertEquals(wed, dayFor(program, build, DayKey.WEDNESDAY, 4))
        assertEquals(BUILD_DAYS.getValue(DayKey.SATURDAY), dayFor(program, build, DayKey.SATURDAY, 5))
        val deload = dayFor(program, PhaseKey.DELOAD, DayKey.WEDNESDAY, 6)!!
        assertTrue(deload.exercises.none { isMaxTest(it.name) })
        // A saved Wednesday order still puts the tests first, after the handstand.
        val saved = listOf("quickwarmup", "chesttowallhandstand", "tuckfrontlever", "machinechestsupportedrow", "weightedpullup", "cablelateralraise")
        val mine = program.copy(exerciseOrder = mapOf("uppera" to saved))
        val ordered = orderedExercises(mine, test).map { norm(it.name) }
        assertEquals(listOf("quickwarmup", "upperprimer", "chesttowallhandstand", "maxpulluptest", "maxdiptest", "maxpushuptest"), ordered.take(6))
    }

    @Test
    fun `a max test always asks to beat the last test, even after a set to failure`() {
        val after = suggestExercise(
            "Max Pull-Up Test", "Max", 1,
            history = listOf(listOf(PrevSet(18, 0.0, rpe = 10))),
        )
        assertEquals(1, after.size)
        assertEquals(19, after[0].reps)
        assertTrue(after[0].reason.startsWith("Beat 18"))
        val first = suggestExercise("Max Dip Test", "Max", 1)
        assertTrue(first[0].reason.startsWith("First test"))
        assertEquals("Pull-Up", maxTestBase("Max Pull-Up Test"))
        assertEquals("Ring Dip", maxTestBase("Max Dip Test"))
        assertNull(maxTestBase("Pull-Up"))
    }

    @Test
    fun `every ladder and hold in the plan resolves`() {
        (BUILD_DAYS.values + HOME_DAYS.values).flatMap { it.exercises }.forEach { e ->
            if (e.name in setOf("Tuck Front Lever", "German Hang", "Chest-to-Wall Handstand")) assertNotNull(e.name, holdLadderFor(e.name))
            if (e.name in setOf("Muscle-Up", "Handstand Push-Up", "Hanging Leg Raise")) assertNotNull(e.name, ladderFor(e.name))
        }
        listOf(
            "Feet-Elevated Ring Push-Up", "Handstand Push-Up", "Ring Row", "Feet-Elevated Ring Row",
            "Muscle-Up Negative", "Hanging Leg Raise", "Ab Wheel Rollout", "Ring Curl", "Ring Triceps Extension",
        ).forEach { assertNotNull(it, ladderFor(it)) }
        assertNotNull(holdLadderFor("Ring Support Hold"))
    }

    @Test
    fun `every lift in the plan counts toward a muscle, holds and warm-ups aside`() {
        (BUILD_DAYS.values + HOME_DAYS.values).flatMap { it.exercises }
            // The shrugs were never counted (they lived in the Neck Session) and still are not: no traps row.
            .filter { it.kind != ExerciseKind.WARMUP && !it.timed && it.name != "Dumbbell Shrug" }
            .forEach { assertTrue("${it.name} counts for nothing", musclesOf(it.name).isNotEmpty()) }
    }

    @Test
    fun `a lift shares one history across days only when the target matches`() {
        val gym = sharedAcrossDays(program)
        assertTrue("cablelateralraise" in gym)
        assertTrue("standingsinglelegcurl" in gym)
        assertTrue("standingcalfraise" in gym)
        assertTrue("reardeltfly" in gym)
        // v38: Wednesday and Saturday run one muscle-up track.
        assertTrue("muscleup" in gym)
        // One day each at the gym: their own track.
        assertTrue("handstandpushup" !in gym)
        assertTrue("weightedpullup" !in gym)
        // v24: Monday and Friday both press the 30 degree bench at 8-12, one track.
        assertTrue("inclinedumbbellpress" in gym)
        // The home week shares its own repeats.
        val home = sharedAcrossDays(program, Venue.HOME)
        assertTrue("onearmdumbbellrow" in home)
        assertTrue("inclinedumbbellpress" in home)
        assertTrue("lateralraise" in home)
    }

    @Test
    fun `there is no planche anywhere in the plan and the front lever has an on-ramp`() {
        assertTrue(HOLD_LADDERS.none { it.id == "planche" })
        assertTrue(HOLD_LADDERS.all { l -> l.levels.none { it.name.contains("Planche", ignoreCase = true) } })
        assertTrue((BUILD_DAYS.values + HOME_DAYS.values).all { d -> d.exercises.none { it.name.contains("Planche", ignoreCase = true) } })
        val fl = HOLD_LADDERS.first { it.id == "frontlever" }.levels.map { it.name }
        assertEquals("Hollow Ring Hang", fl.first())
        assertEquals("Full Front Lever", fl.last())
    }

    @Test
    fun `the muscle-up opens Saturday and starts at the plan's own level with no history`() {
        // v33: the lower primer sits between the warm-up and the skills. v38: the handstand comes first.
        assertEquals(listOf("Quick Warm Up", "Lower Primer", "Chest-to-Wall Handstand", "Muscle-Up"), BUILD_DAYS.getValue(DayKey.SATURDAY).exercises.map { it.name }.take(4))
        val start = prescribe(program, plan(DayKey.SATURDAY, "Muscle-Up"), emptyList(), "2026-10-29", false)!!
        assertEquals("Muscle-Up", start.name)
        assertEquals(listOf(2, 2, 2, 2), start.reps)
        // His real log: 4 negatives a set, the top of 2-4, so the jumping muscle-up opens.
        val negatives = listOf(log("2026-10-17", "Upper - Vertical", ex("Muscle-Up Negative", 4, 4)))
        val next = prescribe(program, plan(DayKey.SATURDAY, "Muscle-Up"), negatives, "2026-10-29", false)!!
        assertEquals("Jumping Muscle-Up", next.name)
    }

    // ─── SKILL ladders ────────────────────────────────────────────────────

    @Test
    fun `handstand push-up history maps to its own level`() {
        val logs = listOf(log("2026-09-20", "Upper - Horizontal", ex("Handstand Push-Up", 6, 5, 5)))
        val rx = prescribe(program, hspu, logs, "2026-10-01", false)!!
        assertEquals("Handstand Push-Up", rx.name)
        assertEquals(2, rx.level)
        assertEquals(listOf(7, 6, 6), rx.reps)
    }

    @Test
    fun `a skill level owned once moves on at the bottom of the range`() {
        val logs = listOf(log("2026-09-28", "x", ex("Ring Curl", 15, 15, 14)))
        val rx = prescribe(program, ringCurl, logs, "2026-10-01", false)!!
        assertEquals("Low Ring Curl", rx.name)
        assertEquals(listOf(8, 8, 8), rx.reps)
        assertEquals(Tone.UP, rx.tone)
    }

    @Test
    fun `a top ground out to failure has to be done twice`() {
        val once = listOf(log("2026-09-28", "x", ex("Ring Curl", 15, 15, 15, rpe = 10)))
        val held = prescribe(program, ringCurl, once, "2026-10-01", false)!!
        assertEquals("Ring Curl", held.name)

        val twice = listOf(
            log("2026-09-21", "x", ex("Ring Curl", 15, 15, 15, rpe = 10)),
            log("2026-09-28", "x", ex("Ring Curl", 15, 15, 15, rpe = 10)),
        )
        val moved = prescribe(program, ringCurl, twice, "2026-10-01", false)!!
        assertEquals("Low Ring Curl", moved.name)
    }

    @Test
    fun `short of the range twice steps back a level`() {
        val logs = listOf(
            log("2026-09-21", "x", ex("Low Ring Curl", 7, 6, 6)),
            log("2026-09-28", "x", ex("Low Ring Curl", 7, 7, 6)),
        )
        val rx = prescribe(program, ringCurl, logs, "2026-10-01", false)!!
        assertEquals("Ring Curl", rx.name)
        assertEquals(Tone.DOWN, rx.tone)
    }

    @Test
    fun `a top level with no load slows the lowering`() {
        val logs = listOf(log("2026-09-28", "x", ex("One-Arm Ring Curl", 15, 15, 15)))
        val rx = prescribe(program, ringCurl, logs, "2026-10-01", false)!!
        assertEquals("One-Arm Ring Curl", rx.name)
        assertEquals("slow", rx.technique)
    }

    @Test
    fun `an owned muscle-up opens the strict one, and the strict top level takes a kilo`() {
        val logs = listOf(log("2026-09-28", "x", ex("Muscle-Up", 5, 5, 5)))
        val next = prescribe(program, muscleUp, logs, "2026-10-01", false)!!
        assertEquals("Strict Muscle-Up", next.name)
        assertEquals(0.0, next.loadKg, 0.0)
        assertEquals(listOf(3, 3, 3), next.reps)

        val strict = listOf(log("2026-09-28", "x", ex("Strict Muscle-Up", 5, 5, 5)))
        val rx = prescribe(program, muscleUp, strict, "2026-10-01", false)!!
        assertEquals("Strict Muscle-Up", rx.name)
        assertEquals(1.0, rx.loadKg, 0.0)
    }

    // ─── LOAD ladders: the vest ───────────────────────────────────────────

    @Test
    fun `no history starts at the plan's own level`() {
        val rx = prescribe(program, ringPushUp, emptyList(), "2026-10-01", false)!!
        assertEquals("Feet-Elevated Ring Push-Up", rx.name)
        assertEquals(1, rx.level)
        assertEquals(listOf(8, 8, 8), rx.reps)
    }

    @Test
    fun `below the plan's level a load ladder climbs levels`() {
        val logs = listOf(log("2026-09-28", "x", ex("Ring Push-Up", 15, 15, 15)))
        val rx = prescribe(program, ringPushUp, logs, "2026-10-01", false)!!
        assertEquals("Feet-Elevated Ring Push-Up", rx.name)
        assertEquals(0.0, rx.loadKg, 0.0)
    }

    @Test
    fun `at the plan's level the top of the range puts the vest on`() {
        val logs = listOf(log("2026-09-28", "x", ex("Feet-Elevated Ring Push-Up", 15, 15, 15)))
        val rx = prescribe(program, ringPushUp, logs, "2026-10-01", false)!!
        assertEquals("Feet-Elevated Ring Push-Up", rx.name)
        // Epley says about 12 kg for 9 reps; the first vest load is capped at 10% of bodyweight.
        assertEquals(8.0, rx.loadKg, 0.0)
        assertTrue(rx.reps.all { it in 8..15 })
    }

    @Test
    fun `with the vest on the next top adds its smallest step`() {
        val logs = listOf(log("2026-09-28", "x", ex("Feet-Elevated Ring Push-Up", 15, 15, 14, kg = 8.0)))
        val rx = prescribe(program, ringPushUp, logs, "2026-10-01", false)!!
        assertEquals(9.0, rx.loadKg, 0.0)
    }

    @Test
    fun `a maxed vest opens the next level at bodyweight`() {
        val logs = listOf(log("2026-09-28", "x", ex("Feet-Elevated Ring Push-Up", 15, 15, 15, kg = 10.0)))
        val rx = prescribe(program, ringPushUp, logs, "2026-10-01", false, equipment = Equipment(vestMaxKg = 10.0))!!
        assertEquals("RTO Ring Push-Up", rx.name)
        assertEquals(0.0, rx.loadKg, 0.0)
    }

    // ─── Shared rules ─────────────────────────────────────────────────────

    @Test
    fun `a level picked by hand is never moved on top of`() {
        val logs = listOf(log("2026-09-28", "x", ex("Ring Curl", 15, 15, 15)))
        val rx = prescribe(program, ringCurl, logs, "2026-10-01", false, forcedLevel = 0)!!
        assertEquals("Ring Curl", rx.name)
        assertEquals(15, rx.reps[0])
    }

    @Test
    fun `a deload week holds level and reps`() {
        val logs = listOf(log("2026-09-28", "x", ex("Ring Curl", 12, 11, 11)))
        val rx = prescribe(program, ringCurl, logs, "2026-10-01", true)!!
        assertEquals(listOf(12, 11, 11), rx.reps)
        assertEquals(Tone.HOLD, rx.tone)
    }

    @Test
    fun `today's own log is not last week`() {
        val logs = listOf(
            log("2026-09-28", "x", ex("Ring Curl", 11, 11, 11)),
            log("2026-10-01", "x", ex("Ring Curl", 13, 13, 13)),
        )
        val rx = prescribe(program, ringCurl, logs, "2026-10-01", false)!!
        assertEquals(12, rx.reps[0])
    }

    @Test
    fun `plain load lifts are left to the per-lift rule`() {
        assertNull(prescribe(program, plan(DayKey.THURSDAY, "Hack Squat"), emptyList(), "2026-10-01", false))
        assertNull(prescribe(program, plan(DayKey.WEDNESDAY, "Weighted Dip"), emptyList(), "2026-10-01", false))
        assertNull(prescribe(program, plan(DayKey.WEDNESDAY, "Cable Lateral Raise"), emptyList(), "2026-10-01", false))
    }

    // ─── Hold ladders ─────────────────────────────────────────────────────

    @Test
    fun `the support hold climbs 3 s at a time to 40, then turns the rings out`() {
        val climbing = listOf(log("2026-09-28", "x", ex("Ring Support Hold", 38, 38, 39)))
        val a = prescribe(program, support, climbing, "2026-10-01", false)!!
        assertEquals(listOf(40, 40), a.reps)

        val owned = listOf(log("2026-09-28", "x", ex("Ring Support Hold", 40, 41, 40)))
        val b = prescribe(program, support, owned, "2026-10-01", false)!!
        assertEquals("RTO Support Hold", b.name)
        assertEquals(listOf(10, 10), b.reps)
    }

    @Test
    fun `each ladder ends at the mastery element`() {
        fun last(id: String) = HOLD_LADDERS.first { it.id == id }.levels.last().name
        assertEquals("RTO Ring L-Sit", last("support"))
        assertEquals("Full Front Lever", last("frontlever"))
        assertEquals("Full Back Lever", last("backlever"))
        assertEquals("Feet-Elevated Ring Fly", LADDERS.first { it.id == "ringfly" }.levels.last().name)
        assertEquals("Feet-Elevated Ring Face Pull", LADDERS.first { it.id == "ringfacepull" }.levels.last().name)
        assertEquals("Ring Toes-to-Rings", LADDERS.first { it.id == "ringlraise" }.levels.last().name)
        assertEquals("Strict Muscle-Up", ladderFor("Muscle-Up")!!.levels.last().name)
        assertEquals("Ring Handstand Push-Up", ladderFor("Handstand Push-Up")!!.levels.last().name)
    }

    @Test
    fun `no level name sits in two ladders and every level starts below its pass mark`() {
        val names = LADDERS.flatMap { l -> l.levels.map { norm(it.name) } } +
            HOLD_LADDERS.flatMap { l -> l.levels.map { norm(it.name) } }
        assertEquals(names.size, names.toSet().size)
        HOLD_LADDERS.forEach { l -> l.levels.forEach { assertTrue(it.name + " start below pass mark", it.startSecs < it.capSecs) } }
    }

    @Test
    fun `a new hold ladder starts at its own first level`() {
        val rx = prescribe(program, frontLever, emptyList(), "2026-10-22", false)!!
        assertEquals("Tuck Front Lever", rx.name)
        assertEquals(listOf(8, 8, 8), rx.reps)
        assertEquals(1, rx.level)
        assertEquals(6, rx.levelCount)
    }

    @Test
    fun `the lever climbs 2 s a session to the pass mark then opens the next lever at its own start`() {
        val climbing = listOf(log("2026-10-15", "x", ex("Tuck Front Lever", 16, 16, 17)))
        val a = prescribe(program, frontLever, climbing, "2026-10-22", false)!!
        assertEquals("Tuck Front Lever", a.name)
        assertEquals(listOf(18, 18, 18), a.reps)

        val owned = listOf(log("2026-10-15", "x", ex("Tuck Front Lever", 20, 21, 20)))
        val b = prescribe(program, frontLever, owned, "2026-10-22", false)!!
        assertEquals("Advanced Tuck Front Lever", b.name)
        assertEquals(listOf(6, 6, 6), b.reps)
        assertEquals(2, b.level)
    }

    @Test
    fun `one set short of the pass mark holds the level`() {
        val logs = listOf(log("2026-10-15", "x", ex("Tuck Front Lever", 20, 20, 16)))
        val rx = prescribe(program, frontLever, logs, "2026-10-22", false)!!
        assertEquals("Tuck Front Lever", rx.name)
        assertEquals(listOf(18, 18, 18), rx.reps)
    }

    @Test
    fun `the ring leg raise starts straight-legged, walks up to toes to the rings, and stays on its own track`() {
        val start = prescribe(program, ringLegRaise, emptyList(), "2026-10-22", false)!!
        assertEquals("Ring Leg Raise", start.name)
        assertEquals(listOf(8, 8, 8), start.reps)
        assertEquals(3, start.levelCount)
        val owned = listOf(log("2026-10-15", "x", ex("Ring Leg Raise", 15, 15, 15)))
        val next = prescribe(program, ringLegRaise, owned, "2026-10-22", false)!!
        assertEquals("Ring Toes-to-Rings", next.name)
        assertEquals(listOf(8, 8, 8), next.reps)
        // The top level slows the lowering instead of taking a vest.
        val top = listOf(log("2026-10-15", "x", ex("Ring Toes-to-Rings", 15, 15, 15)))
        val slow = prescribe(program, ringLegRaise, top, "2026-10-22", false)!!
        assertEquals("Ring Toes-to-Rings", slow.name)
        assertEquals(0.0, slow.loadKg, 0.0)
    }

    @Test
    fun `the support ladder runs support, rings out, then the L-sit levels`() {
        val ladder = HOLD_LADDERS.first { it.id == "support" }.levels.map { it.name }
        assertEquals(
            listOf("Ring Support Hold", "RTO Support Hold", "Tuck Ring L-Sit", "Ring L-Sit", "RTO Ring L-Sit"),
            ladder,
        )
        val owned = listOf(log("2026-10-15", "x", ex("RTO Support Hold", 30, 31, 30)))
        val rx = prescribe(program, support, owned, "2026-10-22", false)!!
        assertEquals("Tuck Ring L-Sit", rx.name)
    }

    @Test
    fun `the top level is mastery and stays put, and a deload repeats the hold`() {
        val master = listOf(log("2026-10-15", "x", ex("Full Front Lever", 8, 9, 8)))
        val top = prescribe(program, frontLever, master, "2026-10-22", false)!!
        assertEquals("Full Front Lever", top.name)
        // Mastered: one hold at the pass mark keeps it, the time goes to the next skill.
        assertEquals(listOf(8), top.reps)
        assertTrue(top.reason.startsWith("Mastered"))

        val mid = listOf(log("2026-10-15", "x", ex("Straddle Front Lever", 6, 6, 6)))
        val d = prescribe(program, frontLever, mid, "2026-10-22", true)!!
        assertEquals("Straddle Front Lever", d.name)
        assertEquals(listOf(6, 6, 6), d.reps)
    }

    @Test
    fun `a failure set repeats the hold instead of climbing`() {
        val logs = listOf(log("2026-10-15", "x", ex("Tuck Front Lever", 14, 14, 14, rpe = 10)))
        val rx = prescribe(program, frontLever, logs, "2026-10-22", false)!!
        assertEquals(listOf(14, 14, 14), rx.reps)
    }

    // ─── Ring rep ladders (kept for when they come back) ──────────────────

    @Test
    fun `the ring fly starts on the incline level and walks up the levels before it takes a vest`() {
        val start = prescribe(program, ringFly, emptyList(), "2026-10-22", false)!!
        assertEquals("Incline Ring Fly", start.name)
        assertEquals(listOf(8, 8, 8), start.reps)
        assertEquals(0.0, start.loadKg, 0.0)

        // Top of 8-15 owned once: the next fly, at the bottom of the range, no vest yet.
        val owned = listOf(log("2026-10-15", "x", ex("Incline Ring Fly", 15, 15, 15)))
        val next = prescribe(program, ringFly, owned, "2026-10-22", false)!!
        assertEquals("Ring Fly", next.name)
        assertEquals(listOf(8, 8, 8), next.reps)
        assertEquals(0.0, next.loadKg, 0.0)

        // Only the hardest fly takes load.
        val top = listOf(log("2026-10-15", "x", ex("Feet-Elevated Ring Fly", 15, 15, 15)))
        val loaded = prescribe(program, ringFly, top, "2026-10-22", false)!!
        assertEquals("Feet-Elevated Ring Fly", loaded.name)
        assertEquals(1.0, loaded.loadKg, 0.0)
    }

    @Test
    fun `the face pull climbs inside 12-20 and opens a lower pull at the bottom of the range`() {
        val mid = listOf(log("2026-10-15", "x", ex("Standing Ring Face Pull", 14, 14)))
        val a = prescribe(program, facePull, mid, "2026-10-22", false)!!
        assertEquals("Standing Ring Face Pull", a.name)
        assertEquals(listOf(15, 15), a.reps)

        val owned = listOf(log("2026-10-15", "x", ex("Standing Ring Face Pull", 20, 20)))
        val b = prescribe(program, facePull, owned, "2026-10-22", false)!!
        assertEquals("Ring Face Pull", b.name)
        assertEquals(listOf(12, 12), b.reps)
    }

    @Test
    fun `the old single Rings EVO tick is not a ladder name so old history is just history`() {
        assertTrue(!isLadderName("Rings EVO"))
    }

    // ─── Saved order ──────────────────────────────────────────────────────

    @Test
    fun `new exercises slot in after their plan neighbour, not at the end`() {
        // An order he dragged before the plan gained its rows and the rear delt fly.
        val saved = listOf("quickwarmup", "chesttowallhandstand", "weightedpullup", "cablelateralraise", "tuckfrontlever", "bayesiancablecurl")
        val p = program.copy(exerciseOrder = mapOf(norm("Upper A") to saved))
        val order = orderedExercises(p, BUILD_DAYS.getValue(DayKey.WEDNESDAY)).map { it.name }
        assertEquals(
            listOf(
                "Quick Warm Up", "Upper Primer", "Chest-to-Wall Handstand", "Muscle-Up", "Weighted Pull-Up", "Weighted Dip", "Machine Chest-Supported Row",
                "Cable Lateral Raise", "Rear Delt Fly", "Tuck Front Lever", "Bayesian Cable Curl", "Dumbbell Overhead Triceps Extension",
                "Dumbbell Wrist Curl", "Reverse Curl", "Reverse Wrist Curl",
            ),
            order,
        )
    }

    // ─── Last time follows the session title, not the weekday ─────────────

    @Test
    fun `last time is matched by the session title after the day swap`() {
        val logs = listOf(
            ActivityLog("a", "2026-09-21", 1, workoutName = "Lower", dayKey = "monday", duration = 60,
                exercises = listOf(ex("Back Squat", 5, 5, 5, kg = 100.0))),
            ActivityLog("b", "2026-09-20", 2, workoutName = "Full Body", dayKey = "saturday", duration = 60,
                exercises = listOf(ex("Squat", 12, 12, 12, kg = 40.0))),
        )
        val map = buildLastUsedMap(logs, DayKey.FRIDAY, wantedTitle = "Lower")
        val squat = map.getValue("backsquat|weighted")
        assertTrue(squat.sameSession)
    }
}

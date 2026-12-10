package com.hustlecorex.workout

import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.Cue
import com.hustlecorex.workout.domain.CueSynth
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.DayPlan
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.HOME_DAYS
import com.hustlecorex.workout.domain.MAX_TEST_DAY
import com.hustlecorex.workout.domain.PROGRAM_VERSION
import com.hustlecorex.workout.domain.REAR_DELT_FLY
import com.hustlecorex.workout.domain.SessionExercise
import com.hustlecorex.workout.domain.SetEntry
import com.hustlecorex.workout.domain.SetRef
import com.hustlecorex.workout.domain.aliasExerciseName
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.deloadDays
import com.hustlecorex.workout.domain.implementOf
import com.hustlecorex.workout.domain.Implement
import com.hustlecorex.workout.domain.inSuperset
import com.hustlecorex.workout.domain.maxTestDay
import com.hustlecorex.workout.domain.musclesOf
import com.hustlecorex.workout.domain.nextInSuperset
import com.hustlecorex.workout.domain.norm
import com.hustlecorex.workout.domain.normalizeProgram
import com.hustlecorex.workout.domain.orderedExercises
import com.hustlecorex.workout.domain.restBefore
import com.hustlecorex.workout.domain.restCue
import com.hustlecorex.workout.domain.supersetLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v26 (2026-11-02): supersets on the gym days, the rear delt fly in place of
 * the reverse pec deck, and a 10 second heads-up on the rest clock.
 */
class V26Test {

    private fun day(k: DayKey): DayPlan = BUILD_DAYS.getValue(k)

    /** Each superset of a day as its lifts' names, in plan order. */
    private fun pairs(k: DayKey): Map<String, List<String>> =
        day(k).exercises.filter { it.ssGroup != null }.groupBy { it.ssGroup!! }.mapValues { (_, v) -> v.map { it.name } }

    private fun straight(k: DayKey): List<String> = day(k).exercises.filter { it.ssGroup == null }.map { it.name }

    // ─── The plan he signed off ───────────────────────────────────────────

    @Test
    fun `the pairs are the ones he agreed to`() {
        assertTrue(PROGRAM_VERSION >= 26)
        assertEquals(
            mapOf(
                "A" to listOf("Incline Dumbbell Press", "Straight-Arm Cable Pulldown"),
                "B" to listOf("Cable Lateral Raise", "Hammer Curl"),
                "C" to listOf("One-Arm Overhead Triceps Extension", REAR_DELT_FLY),
            ),
            pairs(DayKey.MONDAY),
        )
        assertEquals(
            mapOf(
                "A" to listOf("Weighted Pull-Up", "Weighted Dip"),
                "B" to listOf("Machine Chest-Supported Row", "Cable Lateral Raise"),
                "C" to listOf("Bayesian Cable Curl", "Dumbbell Overhead Triceps Extension"),
            ),
            pairs(DayKey.WEDNESDAY),
        )
        assertEquals(
            mapOf("A" to listOf("Leg Extension", "Standing Single-Leg Curl"), "B" to listOf("Standing Calf Raise", "Hanging Leg Raise")),
            pairs(DayKey.THURSDAY),
        )
        assertEquals(
            mapOf(
                "A" to listOf("Incline Dumbbell Press", "Lat Pulldown"),
                "B" to listOf("Incline Dumbbell Fly", "Incline Dumbbell Curl"),
                "C" to listOf("Cable Lateral Raise", "Triceps Pushdown"),
            ),
            pairs(DayKey.FRIDAY),
        )
        // His change: calves with the crunch. v36: the lateral raise pairs with the second cable curl.
        assertEquals(
            mapOf(
                "A" to listOf("Standing Single-Leg Curl", "Leg Extension"),
                "B" to listOf("Standing Calf Raise", "Cable Crunch"),
                "C" to listOf("Cable Lateral Raise", "Bayesian Cable Curl"),
            ),
            pairs(DayKey.SATURDAY),
        )
        assertTrue("Pec Deck" in straight(DayKey.MONDAY))
        assertTrue(REAR_DELT_FLY in straight(DayKey.WEDNESDAY))
        assertTrue("Machine Lateral Raise" in straight(DayKey.THURSDAY))
    }

    @Test
    fun `skills and the heavy leg lifts are never in a superset`() {
        val alone = setOf(
            "Quick Warm Up", "Chest-to-Wall Handstand", "German Hang", "Tuck Front Lever", "Muscle-Up", "Handstand Push-Up",
            "Hack Squat", "Dumbbell Romanian Deadlift", "Bulgarian Split Squat",
        )
        BUILD_DAYS.values.flatMap { it.exercises }.filter { it.name in alone }.forEach {
            assertNull("${it.name} is in a superset", it.ssGroup)
        }
        BUILD_DAYS.values.flatMap { it.exercises }.filter { it.timed || it.kind == ExerciseKind.WARMUP }.forEach {
            assertNull("${it.name} is in a superset", it.ssGroup)
        }
    }

    @Test
    fun `every superset is two lifts side by side that do not share a prime muscle`() {
        BUILD_DAYS.values.filter { !it.isRest }.forEach { d ->
            val groups = d.exercises.withIndex().filter { it.value.ssGroup != null }.groupBy { it.value.ssGroup }
            groups.forEach { (g, members) ->
                assertEquals("${d.title} $g", 2, members.size)
                assertEquals("${d.title} $g is split", members[0].index + 1, members[1].index)
                val a = musclesOf(members[0].value.name).filterValues { it == 1.0 }.keys
                val b = musclesOf(members[1].value.name).filterValues { it == 1.0 }.keys
                assertTrue("${d.title} $g: ${a intersect b}", (a intersect b).isEmpty())
            }
        }
    }

    @Test
    fun `the rest between partners still gives each lift its old rest`() {
        // A set takes about 40 s. Rest after me + the partner's set + rest after it.
        BUILD_DAYS.values.flatMap { it.exercises }.filter { it.ssGroup != null }.forEach { p ->
            val between = p.ssRest!!
            assertTrue("${p.name}: 2 x $between + 40 < ${p.rest}", 2 * between + 40 >= p.rest!!)
            assertTrue("${p.name} saves nothing", between < p.rest!!)
        }
    }

    @Test
    fun `deload keeps the pairs and the home twins stay straight`() {
        val deload = deloadDays(BUILD_DAYS)
        assertEquals(
            BUILD_DAYS.getValue(DayKey.FRIDAY).exercises.map { it.ssGroup },
            deload.getValue(DayKey.FRIDAY).exercises.map { it.ssGroup },
        )
        assertTrue(HOME_DAYS.values.flatMap { it.exercises }.all { it.ssGroup == null })
    }

    @Test
    fun `the max test week takes the pull-up and dip out and leaves no half pair`() {
        val test = maxTestDay(day(MAX_TEST_DAY))
        val groups = test.exercises.mapNotNull { it.ssGroup }.groupingBy { it }.eachCount()
        assertNull(groups["A"])
        assertTrue(groups.values.all { it == 2 })
    }

    // ─── Rear delt fly ────────────────────────────────────────────────────

    @Test
    fun `the rear delt fly replaces the reverse pec deck and reads the old raise history`() {
        val names = (BUILD_DAYS.values + HOME_DAYS.values).flatMap { it.exercises }.map { it.name }
        assertFalse("Reverse Pec Deck" in names)
        assertFalse("Rear Delt Raise" in names)
        assertEquals(2, BUILD_DAYS.values.flatMap { it.exercises }.count { it.name == REAR_DELT_FLY })
        assertEquals(3, HOME_DAYS.values.flatMap { it.exercises }.count { it.name == REAR_DELT_FLY }) // v37: + Friday
        assertEquals(REAR_DELT_FLY, aliasExerciseName("Rear Delt Raise"))
        // The machine's stack numbers are not dumbbell kilos, so they stay their own history.
        assertEquals("Reverse Pec Deck", aliasExerciseName("Reverse Pec Deck"))
        assertEquals(Implement.DUMBBELL, implementOf(REAR_DELT_FLY))
        assertTrue(musclesOf(REAR_DELT_FLY).isNotEmpty())
    }

    @Test
    fun `a stored v25 program moves his order and notes onto the rear delt fly`() {
        val old = buildDefaultProgram(0L).copy(
            version = 25,
            exerciseOrder = mapOf("uppera" to listOf("weightedpullup", "reversepecdeck", "bayesiancablecurl")),
            exerciseNotes = mapOf("reversepecdeck" to "seat 4"),
        )
        val up = normalizeProgram(old)
        assertEquals(PROGRAM_VERSION, up.version)
        assertEquals(listOf("weightedpullup", "reardeltfly", "bayesiancablecurl"), up.exerciseOrder.getValue("uppera"))
        assertEquals("seat 4", up.exerciseNotes["reardeltfly"])
    }

    // ─── The saved order keeps a pair together ────────────────────────────

    @Test
    fun `an old Friday order still puts the pulldown right after the press`() {
        val saved = listOf(
            "quickwarmup", "chesttowallhandstand", "handstandpushup", "inclinedumbbellpress", "inclinedumbbellfly",
            "latpulldown", "cablelateralraise", "tricepspushdown", "inclinedumbbellcurl",
        )
        val p = buildDefaultProgram(0L).copy(exerciseOrder = mapOf(norm("Upper B") to saved))
        assertEquals(
            listOf(
                "Quick Warm Up", "Upper Primer", "Chest-to-Wall Handstand", "Handstand Push-Up", "Incline Dumbbell Press", "Lat Pulldown",
                "Incline Dumbbell Fly", "Incline Dumbbell Curl", "Cable Lateral Raise", "Triceps Pushdown", "Cable Rear Delt Fly",
            ),
            orderedExercises(p, day(DayKey.FRIDAY)).map { it.name },
        )
    }

    @Test
    fun `a pair dragged apart comes back together where the first one sits`() {
        val saved = listOf("quickwarmup", "chesttowallhandstand", "germanhang", "hammercurl", "inclinedumbbellpress", "cablelateralraise")
        val p = buildDefaultProgram(0L).copy(exerciseOrder = mapOf(norm("Upper C") to saved))
        val order = orderedExercises(p, day(DayKey.MONDAY)).map { it.name }
        // B where the curl sat, C after it (new to that order, so after its plan neighbour), then A.
        assertEquals(
            // v31: the shrug follows the rear delt fly, its plan neighbour (a real saved order gets it appended last by normalizeProgram).
            listOf("Cable Lateral Raise", "Hammer Curl", "One-Arm Overhead Triceps Extension", REAR_DELT_FLY, "Dumbbell Wrist Curl", "Reverse Curl", "Reverse Wrist Curl", "Dumbbell Shrug", "Incline Dumbbell Press", "Straight-Arm Cable Pulldown", "Pec Deck"),
            // v33: the primer slots in after the warm-up, its plan neighbour.
            order.drop(4),
        )
    }

    // ─── Running a superset ───────────────────────────────────────────────

    private fun ex(name: String, sets: Int, group: String?, rest: Int = 60, ssRest: Int? = 30, done: Int = 0) = SessionExercise(
        planId = name, name = name, reps = "10", kind = ExerciseKind.ACCESSORY, rest = rest, ssGroup = group,
        ssRest = if (group != null) ssRest else null,
        sets = List(sets) { SetEntry(reps = 10, done = it < done) },
    )

    private fun log(exs: List<SessionExercise>, at: SetRef): List<SessionExercise> =
        exs.mapIndexed { i, e -> if (i != at.ex) e else e.copy(sets = e.sets.mapIndexed { j, s -> if (j == at.set) s.copy(done = true) else s }) }

    @Test
    fun `a superset goes round by round and the extra set runs alone at its own rest`() {
        // Monday C: triceps 3 sets, rear delt fly 4 sets.
        var exs = listOf(ex("Hammer Curl", 4, null), ex("Triceps", 3, "C"), ex("Rear Delt Fly", 4, "C"))
        val walk = mutableListOf<Pair<SetRef, Int?>>()
        var at: SetRef? = SetRef(1, 0)
        while (at != null) {
            exs = log(exs, at)
            val to = nextInSuperset(exs, at)
            walk += (to ?: at) to restBefore(exs, at, to)
            at = to
        }
        assertEquals(
            listOf(
                SetRef(2, 0) to 30, SetRef(1, 1) to 30, SetRef(2, 1) to 30, SetRef(1, 2) to 30,
                SetRef(2, 2) to 30,
                // The partner is done: the fourth fly set comes after the lift's own rest.
                SetRef(2, 3) to 60,
                // The superset is done: the caller moves on, after the lift's own rest.
                SetRef(2, 3) to 60,
            ),
            walk,
        )
    }

    @Test
    fun `labels follow the sheet, a lone member and a straight lift have none`() {
        val exs = listOf(ex("Press", 3, "A"), ex("Pulldown", 3, "A"), ex("Fly", 3, null), ex("Dip", 3, "B"))
        assertEquals("A1", supersetLabel(exs, 0))
        assertEquals("A2", supersetLabel(exs, 1))
        assertNull(supersetLabel(exs, 2))
        // B lost its partner (the max test week): it runs as a straight lift.
        assertNull(supersetLabel(exs, 3))
        assertFalse(inSuperset(exs, 3))
        assertNull(nextInSuperset(exs, SetRef(3, 0)))
        assertEquals(60, restBefore(exs, SetRef(3, 0), SetRef(3, 1)))
    }

    @Test
    fun `a skipped set inside the superset is picked up before moving on`() {
        // A1 set 1 was skipped. After A2's last set the sheet goes back to it.
        val exs = listOf(ex("Press", 2, "A"), ex("Pulldown", 2, "A", done = 1))
        val after = log(log(exs, SetRef(0, 1)), SetRef(1, 1))
        assertEquals(SetRef(0, 0), nextInSuperset(after, SetRef(1, 1)))
    }

    @Test
    fun `a pair split by a drag still runs as a pair`() {
        val exs = listOf(ex("Press", 2, "A"), ex("Fly", 2, null), ex("Pulldown", 2, "A"))
        assertEquals(SetRef(2, 0), nextInSuperset(log(exs, SetRef(0, 0)), SetRef(0, 0)))
        assertEquals("A2", supersetLabel(exs, 2))
    }

    // ─── The rest clock ───────────────────────────────────────────────────

    @Test
    fun `the rest clock warns at 10 seconds, counts 3 2 1 and rings`() {
        val heard = (30 downTo 0).associateWith { restCue(it, 30) }.filterValues { it != Cue.NONE }
        assertEquals(mapOf(10 to Cue.WARN, 3 to Cue.TICK, 2 to Cue.TICK, 1 to Cue.TICK, 0 to Cue.BELL), heard)
        // Too short a rest for a heads-up that would land on the ticks.
        assertEquals(Cue.NONE, restCue(10, 12))
        assertEquals(Cue.BELL, restCue(0, 12))
    }

    @Test
    fun `the heads-up is two notes, longer than a tick`() {
        assertTrue(CueSynth.warn.size > 2 * CueSynth.tick.size)
        assertTrue(CueSynth.warn.size < CueSynth.bell.size)
    }
}

package com.hustlecorex.workout

import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.HOME_DAYS
import com.hustlecorex.workout.domain.Implement
import com.hustlecorex.workout.domain.Muscle
import com.hustlecorex.workout.domain.PEC_DECK
import com.hustlecorex.workout.domain.PROGRAM_VERSION
import com.hustlecorex.workout.domain.CABLE_REAR_DELT_FLY
import com.hustlecorex.workout.domain.REAR_DELT_FLY
import com.hustlecorex.workout.domain.plannedMuscleSets
import com.hustlecorex.workout.domain.PlannedExercise
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.implementOf
import com.hustlecorex.workout.domain.musclesOf
import com.hustlecorex.workout.domain.normalizeProgram
import com.hustlecorex.workout.domain.orderedExercises
import com.hustlecorex.workout.domain.swapOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v36 (2026-12-03), his asks: chest and arms are weak points, so the pec deck on
 * Monday and a second cable curl on Saturday; and every rest by the research.
 */
class V36Test {

    private val all = BUILD_DAYS.values + HOME_DAYS.values

    /** One-arm or one-leg lifts: the other side's set is part of the rest. */
    private fun unilateral(e: PlannedExercise) =
        e.name.startsWith("One-Arm") || e.name.startsWith("Single-Leg") || e.name in setOf("Lateral Raise", "Bulgarian Split Squat")

    /** A lift with a helper muscle is a compound. Unmapped lifts (shrugs) count as isolation. */
    private fun compound(e: PlannedExercise) = musclesOf(e.name).values.any { it < 1.0 }

    @Test
    fun `every straight set rests as long as the research says`() {
        all.flatMap { it.exercises }
            .filter { it.ssGroup == null && it.kind != ExerciseKind.WARMUP && !it.timed }
            .forEach { e ->
                val floor = when {
                    compound(e) && unilateral(e) -> 120
                    compound(e) -> 150
                    unilateral(e) -> 60
                    else -> 90
                }
                assertTrue("${e.name} rests ${e.rest} s, needs $floor", (e.rest ?: 0) >= floor)
            }
    }

    @Test
    fun `in a superset each muscle still gets 90 s between its own sets`() {
        BUILD_DAYS.values.flatMap { it.exercises }.filter { it.ssGroup != null }.forEach { e ->
            // Both breaks plus the partner's set, about 40 s.
            assertTrue("${e.name}: ${e.ssRest}", 2 * e.ssRest!! + 40 >= 90)
        }
    }

    @Test
    fun `the pec deck is a chest machine with a dumbbell stand-in, and home has its fly`() {
        val mon = BUILD_DAYS.getValue(DayKey.MONDAY).exercises
        val deck = mon.single { it.name == PEC_DECK }
        assertEquals(3, deck.sets)
        assertEquals(null, deck.ssGroup)
        assertEquals(mapOf(Muscle.CHEST to 1.0), musclesOf(PEC_DECK))
        assertEquals(Implement.MACHINE, implementOf(PEC_DECK))
        assertEquals("Dumbbell Fly", swapOf(PEC_DECK)!!.name)
        // Right after superset A, never inside it: two chest lifts in a pair cost reps.
        assertEquals("Straight-Arm Cable Pulldown", mon[mon.indexOf(deck) - 1].name)
        assertTrue(HOME_DAYS.getValue(DayKey.MONDAY).exercises.any { it.name == "Dumbbell Fly" && it.sets == 3 })
    }

    @Test
    fun `Saturday's curl shares Wednesday's history and the home twin curls too`() {
        val wed = BUILD_DAYS.getValue(DayKey.WEDNESDAY).exercises.single { it.name == "Bayesian Cable Curl" }
        val sat = BUILD_DAYS.getValue(DayKey.SATURDAY).exercises.single { it.name == "Bayesian Cable Curl" }
        assertEquals(wed.reps, sat.reps)
        assertTrue(HOME_DAYS.getValue(DayKey.SATURDAY).exercises.any { it.name == "Incline Dumbbell Curl" && it.sets == 3 })
    }

    @Test
    fun `a v35 program with his saved orders gets both lifts in the right place`() {
        val v35 = buildDefaultProgram(0L).copy(
            version = 35,
            exerciseOrder = mapOf(
                "upperc" to listOf(
                    "quickwarmup", "upperprimer", "chesttowallhandstand", "germanhang", "inclinedumbbellpress",
                    "straightarmcablepulldown", "cablelateralraise", "hammercurl", "onearmoverheadtricepsextension",
                    "reardeltfly", "dumbbellshrug",
                ),
                "lowerb" to listOf(
                    "quickwarmup", "lowerprimer", "muscleup", "tuckfrontlever", "dumbbellromaniandeadlift",
                    "bulgariansplitsquat", "standingsinglelegcurl", "legextension", "standingcalfraise", "cablecrunch",
                    "cablelateralraise", "dumbbellshrug",
                ),
            ),
        )
        val up = normalizeProgram(v35)
        assertEquals(PROGRAM_VERSION, up.version)
        val mon = orderedExercises(up, BUILD_DAYS.getValue(DayKey.MONDAY)).map { it.name }
        assertEquals(mon.indexOf("Straight-Arm Cable Pulldown") + 1, mon.indexOf(PEC_DECK))
        val sat = orderedExercises(up, BUILD_DAYS.getValue(DayKey.SATURDAY)).map { it.name }
        assertEquals(sat.indexOf("Cable Lateral Raise") + 1, sat.indexOf("Bayesian Cable Curl"))
        assertEquals("Dumbbell Shrug", sat.last())
    }

    @Test
    fun `v37 the cable rear delt fly gives the rear delts a third day`() {
        val fri = BUILD_DAYS.getValue(DayKey.FRIDAY).exercises
        val fly = fri.single { it.name == CABLE_REAR_DELT_FLY }
        assertEquals(3, fly.sets)
        assertEquals(null, fly.ssGroup)
        assertEquals(fri.last(), fly)
        assertEquals(mapOf(Muscle.REAR_DELTS to 1.0), musclesOf(CABLE_REAR_DELT_FLY))
        assertEquals(Implement.MACHINE, implementOf(CABLE_REAR_DELT_FLY))
        assertEquals(REAR_DELT_FLY, swapOf(CABLE_REAR_DELT_FLY)!!.name)
        assertTrue(HOME_DAYS.getValue(DayKey.FRIDAY).exercises.any { it.name == REAR_DELT_FLY && it.sets == 3 })
        // Mon, Wed and Fri, 8.5 -> 11.5 weekly sets at the gym.
        assertEquals(11.5, plannedMuscleSets(buildDefaultProgram(0L))[Muscle.REAR_DELTS]!!, 0.01)
    }
}

package com.hustlecorex.workout

import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.Cue
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.HOME_DAYS
import com.hustlecorex.workout.domain.PROGRAM_VERSION
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.normalizeProgram
import com.hustlecorex.workout.domain.swapTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v27 (2026-11-02): Monday's side-delt raise is the cable raise, its overhead
 * triceps extension gets a fourth set, and the timer sounds stop doubling up on
 * the phone speaker and stop cutting the music.
 */
class V27Test {

    private val monday get() = BUILD_DAYS.getValue(DayKey.MONDAY).exercises

    @Test
    fun `no gym day has a dumbbell lateral raise, the dumbbell raise is only the replacement`() {
        BUILD_DAYS.values.flatMap { it.exercises }.forEach { assertNotEquals("Lateral Raise", it.name) }
        assertEquals(4, monday.first { it.name == "Cable Lateral Raise" }.sets)
        assertEquals("Lateral Raise", swapTarget("Cable Lateral Raise", null))
        // At home there are no cables, so the home twin keeps the dumbbell raise.
        assertTrue(HOME_DAYS.getValue(DayKey.MONDAY).exercises.any { it.name == "Lateral Raise" })
    }

    @Test
    fun `monday's triceps extension has four sets, the same as the rear delt fly it is paired with`() {
        val triceps = monday.first { it.name == "One-Arm Overhead Triceps Extension" }
        val fly = monday.first { it.ssGroup == triceps.ssGroup && it !== triceps }
        assertEquals(4, triceps.sets)
        assertEquals(triceps.sets, fly.sets)
        assertEquals(4, HOME_DAYS.getValue(DayKey.MONDAY).exercises.first { it.name == triceps.name }.sets)
    }

    @Test
    fun `a stored v26 program keeps his Upper C order on the cable raise and leaves other days alone`() {
        val old = buildDefaultProgram(0L).copy(
            version = 26,
            exerciseOrder = mapOf(
                "upperc" to listOf("quickwarmup", "lateralraise", "hammercurl"),
                "upperchome" to listOf("lateralraise", "hammercurl"),
            ),
        )
        val up = normalizeProgram(old)
        assertEquals(PROGRAM_VERSION, up.version)
        // v31 appends the shrugs to a saved Upper C order, gym and home.
        assertEquals(listOf("quickwarmup", "cablelateralraise", "hammercurl", "dumbbellshrug"), up.exerciseOrder.getValue("upperc"))
        assertEquals(listOf("lateralraise", "hammercurl", "dumbbellshrug"), up.exerciseOrder.getValue("upperchome"))
    }
}

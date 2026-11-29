package com.hustlecorex.workout

import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.Implement
import com.hustlecorex.workout.domain.PROGRAM_VERSION
import com.hustlecorex.workout.domain.aliasExerciseName
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.implementOf
import com.hustlecorex.workout.domain.musclesOf
import com.hustlecorex.workout.domain.normalizeProgram
import com.hustlecorex.workout.domain.swapTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v28 (2026-11-04): Wednesday's row is the machine chest-supported row and its
 * overhead triceps extension is done with a dumbbell instead of the cable.
 */
class V28Test {

    private val wednesday get() = BUILD_DAYS.getValue(DayKey.WEDNESDAY).exercises
    private val all get() = BUILD_DAYS.values.flatMap { it.exercises }.map { it.name }

    @Test
    fun `wednesday has the machine row and the dumbbell extension, and the old names are gone`() {
        val names = wednesday.map { it.name }
        assertTrue("Machine Chest-Supported Row" in names)
        assertTrue("Dumbbell Overhead Triceps Extension" in names)
        assertTrue("Chest-Supported Row" !in all)
        assertTrue("Overhead Cable Triceps Extension" !in all)
        assertEquals(Implement.MACHINE, implementOf("Machine Chest-Supported Row"))
        assertEquals(Implement.DUMBBELL, implementOf("Dumbbell Overhead Triceps Extension"))
        assertEquals(musclesOf("Chest-Supported Row"), musclesOf("Machine Chest-Supported Row"))
        assertEquals(1.0, musclesOf("Dumbbell Overhead Triceps Extension").values.max(), 0.0)
    }

    @Test
    fun `the pairs stay as they were`() {
        val row = wednesday.first { it.name == "Machine Chest-Supported Row" }
        val ext = wednesday.first { it.name == "Dumbbell Overhead Triceps Extension" }
        assertEquals("B", row.ssGroup)
        assertEquals("C", ext.ssGroup)
        assertEquals(3, row.sets)
        assertEquals(3, ext.sets)
    }

    @Test
    fun `his history follows the row and the dumbbell lift, never the cable stack`() {
        assertEquals("Machine Chest-Supported Row", aliasExerciseName("Chest-Supported Row"))
        assertEquals("Dumbbell Overhead Triceps Extension", aliasExerciseName("Overhead Triceps Extension"))
        // 12 kg on a cable stack says nothing about a dumbbell.
        assertEquals("Overhead Cable Triceps Extension", aliasExerciseName("Overhead Cable Triceps Extension"))
    }

    @Test
    fun `the machine row keeps its stand-in and the dumbbell extension needs none`() {
        assertEquals("Chest-Supported Dumbbell Row", swapTarget("Machine Chest-Supported Row", null))
        assertEquals("Machine Chest-Supported Row", swapTarget("Chest-Supported Dumbbell Row", "Machine Chest-Supported Row"))
        assertNull(swapTarget("Dumbbell Overhead Triceps Extension", null))
    }

    @Test
    fun `a stored v27 program moves his wednesday order and notes to the new names`() {
        val old = buildDefaultProgram(0L).copy(
            version = 27,
            exerciseOrder = mapOf("uppera" to listOf("quickwarmup", "chestsupportedrow", "overheadcabletricepsextension")),
            exerciseNotes = mapOf("chestsupportedrow" to "seat 4", "overheadcabletricepsextension" to "rope"),
        )
        val up = normalizeProgram(old)
        assertEquals(PROGRAM_VERSION, up.version)
        assertEquals(
            listOf("quickwarmup", "machinechestsupportedrow", "dumbbelloverheadtricepsextension"),
            up.exerciseOrder.getValue("uppera"),
        )
        assertEquals("seat 4", up.exerciseNotes["machinechestsupportedrow"])
        assertEquals("rope", up.exerciseNotes["dumbbelloverheadtricepsextension"])
    }
}

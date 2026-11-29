package com.hustlecorex.workout

import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.SWAPPABLE
import com.hustlecorex.workout.domain.musclesOf
import com.hustlecorex.workout.domain.norm
import com.hustlecorex.workout.domain.swapOf
import com.hustlecorex.workout.domain.swapTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwapsTest {

    private val cableWords = listOf("cable", "pushdown", "pulldown", "crunch")

    @Test
    fun `every cable exercise in the gym week has a stand-in`() {
        val cables = BUILD_DAYS.values.flatMap { it.exercises }.map { it.name }
            .filter { n -> cableWords.any { norm(n).contains(it) } && !norm(n).contains("weighted") }
            .distinct()
        // v28: six, since Wednesday's overhead extension is a dumbbell lift.
        assertTrue(cables.size >= 6)
        cables.forEach { assertNotNull("$it has no stand-in", swapOf(it)) }
    }

    @Test
    fun `a stand-in trains the same muscle and counts toward it`() {
        SWAPPABLE.forEach { from ->
            val to = swapOf(from)!!
            val a = musclesOf(from).filterValues { it == 1.0 }.keys
            val b = musclesOf(to.name).filterValues { it == 1.0 }.keys
            assertTrue("${to.name} counts for nothing", b.isNotEmpty())
            assertEquals("$from -> ${to.name} trains another muscle", a, b)
            assertTrue(to.cue.length > 20)
        }
    }

    @Test
    fun `replace goes to the stand-in and back to the plan lift`() {
        assertEquals("Lateral Raise", swapTarget("Cable Lateral Raise", null))
        assertEquals("Cable Lateral Raise", swapTarget("Lateral Raise", "Cable Lateral Raise"))
        // A plain dumbbell raise planned as itself has nothing to swap to.
        assertNull(swapTarget("Lateral Raise", null))
        assertNull(swapTarget("Weighted Pull-Up", null))
    }
}

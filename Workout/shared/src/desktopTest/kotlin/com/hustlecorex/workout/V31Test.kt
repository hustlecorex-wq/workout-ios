package com.hustlecorex.workout

import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.HOME_DAYS
import com.hustlecorex.workout.domain.NECK_ROUTINE
import com.hustlecorex.workout.domain.PROGRAM_VERSION
import com.hustlecorex.workout.domain.PhaseKey
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.musicForActivity
import com.hustlecorex.workout.domain.normalizeProgram
import com.hustlecorex.workout.domain.orderedExercises
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v31 (2026-11-09): the shrugs left the Neck Session and close Monday's, Thursday's and
 * Saturday's lifting day instead, so the Neck Session is only the work he does at home.
 * Jump rope also allows music now.
 */
class V31Test {

    private val neckDays = listOf(DayKey.MONDAY, DayKey.THURSDAY, DayKey.SATURDAY)
    private val shrug = "Dumbbell Shrug"

    @Test
    fun `the neck session no longer has the shrugs`() {
        assertEquals(
            listOf("Lying Neck Flexion", "Lying Neck Extension", "Side-Lying Neck Raise"),
            NECK_ROUTINE.exercises.map { it.name },
        )
    }

    @Test
    fun `the shrugs are the last lift on each neck day, gym and home twin, and on no other day`() {
        for (plan in listOf(BUILD_DAYS, HOME_DAYS)) {
            neckDays.forEach { d ->
                val last = plan.getValue(d).exercises.last()
                assertEquals("${plan.getValue(d).title} must end with the shrugs", shrug, last.name)
                assertEquals(2, last.sets)
                assertEquals("10-15", last.reps)
                assertTrue(last.weighted)
                assertEquals(null, last.ssGroup)
            }
            plan.filterKeys { it !in neckDays }.values.forEach { day ->
                assertFalse("${day.title} has no shrugs", day.exercises.any { it.name == shrug })
            }
        }
    }

    @Test
    fun `an order he already saved gets the shrugs appended last, once`() {
        val old = buildDefaultProgram(0L).copy(
            version = 30,
            exerciseOrder = mapOf(
                "upperc" to listOf("quickwarmup", "reardeltfly", "hammercurl"),
                "lowerbhome" to listOf("quickwarmup", "weightedcrunch"),
                "uppera" to listOf("quickwarmup", "pullup"),
            ),
        )
        val up = normalizeProgram(old)
        assertEquals(PROGRAM_VERSION, up.version)
        assertEquals(listOf("quickwarmup", "reardeltfly", "hammercurl", "dumbbellshrug"), up.exerciseOrder.getValue("upperc"))
        assertEquals(listOf("quickwarmup", "weightedcrunch", "dumbbellshrug"), up.exerciseOrder.getValue("lowerbhome"))
        // A day without shrugs is left alone, and a second pass adds nothing.
        assertEquals(listOf("quickwarmup", "pullup"), up.exerciseOrder.getValue("uppera"))
        assertEquals(up, normalizeProgram(up))
        // The plan order puts the shrugs last on Monday even with his saved order.
        val monday = orderedExercises(up, up.phases.getValue(PhaseKey.BUILD).days.getValue(DayKey.MONDAY)).map { it.name }
        assertEquals(shrug, monday.last())
    }

    @Test
    fun `jump rope allows music and says so`() {
        val rope = musicForActivity("rope", "Jump rope")
        assertTrue(rope.allowed)
        assertEquals("Music allowed", rope.headline)
        assertTrue(rope.why.contains("rope"))
        assertFalse(rope.why.contains('\u2014') || rope.why.contains('\u2013') || rope.why.contains(';'))
    }
}

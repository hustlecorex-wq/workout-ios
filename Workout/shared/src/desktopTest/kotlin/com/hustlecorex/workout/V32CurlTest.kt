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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v32 (2026-11-21), his ask: every lying leg curl became a standing single-leg
 * curl (Thursday Lower A and Saturday Lower B). Its history starts fresh: the
 * lying curl moved both legs, this one moves one.
 */
class V32CurlTest {

    private val all get() = BUILD_DAYS.values.flatMap { it.exercises }.map { it.name }

    @Test
    fun `thursday and saturday have the standing single-leg curl and no lying curl is left`() {
        for (day in listOf(DayKey.THURSDAY, DayKey.SATURDAY)) {
            val curl = BUILD_DAYS.getValue(day).exercises.single { it.name == "Standing Single-Leg Curl" }
            assertEquals("A", curl.ssGroup)
            assertEquals("8-12", curl.reps)
        }
        assertTrue("Lying Leg Curl" !in all)
        assertEquals(Implement.MACHINE, implementOf("Standing Single-Leg Curl"))
        assertEquals(musclesOf("Lying Leg Curl"), musclesOf("Standing Single-Leg Curl"))
    }

    @Test
    fun `the lying curl history is not read as the standing curl`() {
        assertEquals("Lying Leg Curl", aliasExerciseName("Lying Leg Curl"))
    }

    @Test
    fun `a stored v31 program moves his order and notes to the new curl`() {
        val old = buildDefaultProgram(0L).copy(
            version = 31,
            exerciseOrder = mapOf("lowera" to listOf("hacksquat", "lyinglegcurl", "legextension")),
            exerciseNotes = mapOf("lyinglegcurl" to "pad on notch 4"),
        )
        val up = normalizeProgram(old)
        assertEquals(PROGRAM_VERSION, up.version)
        assertEquals(listOf("hacksquat", "standingsinglelegcurl", "legextension"), up.exerciseOrder.getValue("lowera"))
        assertEquals("pad on notch 4", up.exerciseNotes["standingsinglelegcurl"])
        assertNull(up.exerciseNotes["lyinglegcurl"])
    }
}

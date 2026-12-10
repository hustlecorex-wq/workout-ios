package com.hustlecorex.workout

import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.HOME_DAYS
import com.hustlecorex.workout.domain.Muscle
import com.hustlecorex.workout.domain.REVERSE_CURL
import com.hustlecorex.workout.domain.DB_REVERSE_CURL
import com.hustlecorex.workout.domain.REVERSE_WRIST_CURL
import com.hustlecorex.workout.domain.WRIST_CURL
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.plannedMuscleSets
import org.junit.Assert.assertEquals
import org.junit.Test

/** v39 (2026-12-10), his ask: direct forearm work, last on Monday and Wednesday. */
class V39Test {

    @Test
    fun `Monday and Wednesday end with the forearm lifts at the gym and at home`() {
        listOf(BUILD_DAYS to REVERSE_CURL, HOME_DAYS to DB_REVERSE_CURL).forEach { (days, curl) ->
            val lifts = listOf(WRIST_CURL, curl, REVERSE_WRIST_CURL)
            val wed = days.getValue(DayKey.WEDNESDAY).exercises.map { it.name }
            assertEquals(lifts, wed.takeLast(3))
            // Monday: only the shrugs come after.
            val mon = days.getValue(DayKey.MONDAY).exercises.map { it.name }
            assertEquals(lifts + "Dumbbell Shrug", mon.takeLast(4))
        }
    }

    @Test
    fun `ten sets a week while ramping in`() {
        assertEquals(10.0, plannedMuscleSets(buildDefaultProgram(0L))[Muscle.FOREARMS]!!, 0.01)
    }
}

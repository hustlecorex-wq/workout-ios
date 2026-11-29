package com.hustlecorex.workout

import com.hustlecorex.workout.data.isOneKmFast
import com.hustlecorex.workout.data.weekSeedRows
import com.hustlecorex.workout.ui.home.TimerPlan
import com.hustlecorex.workout.ui.home.timerPlanFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeedsTest {

    @Test
    fun `the 1 km fast sits on Friday after the lifting and runs as one effort`() {
        val fast = weekSeedRows().single { it.title.contains("1 km") }
        // Sunday is 0, so Friday is 5. v21 moved it off Thursday, the new leg day,
        // and v22 put it after the session.
        assertEquals(5, fast.weekday)
        assertTrue(isOneKmFast(fast))
        assertTrue(fast.note.startsWith("After the lifting"))
        assertEquals(TimerPlan(300, 0, 1, "Fast 1 km", ""), timerPlanFor(fast))
    }

    @Test
    fun `hill sprints are gone from the week`() {
        assertFalse(weekSeedRows().any { it.title.contains("hill", ignoreCase = true) })
    }
}

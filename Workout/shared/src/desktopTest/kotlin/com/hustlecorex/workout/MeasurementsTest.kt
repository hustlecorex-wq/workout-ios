package com.hustlecorex.workout

import com.hustlecorex.workout.domain.Site
import com.hustlecorex.workout.domain.daysBetweenIso
import com.hustlecorex.workout.domain.dueThisMonth
import com.hustlecorex.workout.domain.shoulderWaistRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeasurementsTest {

    @Test
    fun `every site has a where, a how, an avoid and a sane range`() {
        Site.entries.forEach { s ->
            assertTrue("${s.label} where", s.where.length > 20)
            assertTrue("${s.label} how", s.how.length > 20)
            assertTrue("${s.label} avoid", s.avoid.length > 20)
            assertTrue("${s.label} range", s.min > 0 && s.min < s.max)
        }
        // His own numbers sit inside the ranges, so the form never rejects a real value.
        assertTrue(33.0 in Site.ARM_RIGHT.min..Site.ARM_RIGHT.max)
        assertTrue(78.0 in Site.WAIST.min..Site.WAIST.max)
    }

    @Test
    fun `the shoulder to waist ratio needs both and rounds to two places`() {
        assertEquals(1.5, shoulderWaistRatio(mapOf(Site.SHOULDERS to 120.0, Site.WAIST to 80.0))!!, 0.0)
        assertNull(shoulderWaistRatio(mapOf(Site.SHOULDERS to 120.0)))
        assertNull(shoulderWaistRatio(mapOf(Site.WAIST to 80.0)))
    }

    @Test
    fun `a set is due once a month, with the photos`() {
        assertEquals(10, daysBetweenIso("2026-10-27", "2026-11-06"))
        assertTrue(dueThisMonth(null, "2026-11-06"))
        assertTrue(dueThisMonth("2026-10-27", "2026-11-01"))
        assertTrue(!dueThisMonth("2026-11-01", "2026-11-30"))
    }
}

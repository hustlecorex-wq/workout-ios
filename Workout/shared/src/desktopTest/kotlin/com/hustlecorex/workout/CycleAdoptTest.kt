package com.hustlecorex.workout

import com.hustlecorex.workout.domain.PhaseKey
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.calOfIso
import com.hustlecorex.workout.domain.cycleStartFor
import com.hustlecorex.workout.domain.getActivePhase
import com.hustlecorex.workout.domain.weekStart
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A fresh install takes its cycle position from the newest synced session
 * (WorkoutRepository.adoptCyclePositionOnce). The real case: the Android phone logged
 * Saturday 14 Nov 2026 as build week 4 of cycle 2, and the new iPhone read week 1 of cycle 1.
 */
class CycleAdoptTest {
    private fun ms(iso: String) = calOfIso(iso)!!.timeInMillis

    @Test
    fun `the start date reproduces the logged position in that week`() {
        val start = cycleStartFor(ms("2026-11-14"), weekInCycle = 4, cycleNumber = 2)
        val info = getActivePhase(buildDefaultProgram(start), ms("2026-11-14"))
        assertEquals(PhaseKey.BUILD, info.phase)
        assertEquals(4, info.weekInCycle)
        assertEquals(4, info.weekInPhase)
        assertEquals(2, info.cycleNumber)
    }

    @Test
    fun `the clock runs on from there - the next Monday is week 5`() {
        val start = cycleStartFor(ms("2026-11-14"), weekInCycle = 4, cycleNumber = 2)
        val info = getActivePhase(buildDefaultProgram(start), ms("2026-11-16"))
        assertEquals(5, info.weekInCycle)
        assertEquals(2, info.cycleNumber)
        val deload = getActivePhase(buildDefaultProgram(start), ms("2026-11-23"))
        assertEquals(PhaseKey.DELOAD, deload.phase)
        val third = getActivePhase(buildDefaultProgram(start), ms("2026-11-30"))
        assertEquals(1, third.weekInCycle)
        assertEquals(3, third.cycleNumber)
    }

    @Test
    fun `the start is a Monday, whatever weekday the session was`() {
        val start = cycleStartFor(ms("2026-11-14"), weekInCycle = 4, cycleNumber = 2)
        assertEquals(weekStart(start), start)
        // 9 whole weeks before the Monday of 9 Nov: Monday 7 Sep 2026.
        assertEquals(ms("2026-09-07").let { weekStart(it) }, start)
    }

    @Test
    fun `nonsense positions clamp instead of wrapping`() {
        val start = cycleStartFor(ms("2026-11-14"), weekInCycle = 0, cycleNumber = 0)
        assertEquals(weekStart(ms("2026-11-14")), start)
    }
}

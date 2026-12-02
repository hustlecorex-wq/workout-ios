package com.hustlecorex.workout

import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.BodyMass
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.Equipment
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.LoadMode
import com.hustlecorex.workout.domain.ModeRef
import com.hustlecorex.workout.domain.PrevSet
import com.hustlecorex.workout.domain.SessionExercise
import com.hustlecorex.workout.domain.SetEntry
import com.hustlecorex.workout.domain.Venue
import com.hustlecorex.workout.domain.WEIGHTED_PULL_UP
import com.hustlecorex.workout.domain.adjustAfterSet
import com.hustlecorex.workout.domain.deloadDays
import com.hustlecorex.workout.domain.suggestExercise
import com.hustlecorex.workout.domain.workingSets
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * v35 (2026-12-02), his ask: on Wednesday the 4th set of the weighted pull-ups
 * and the weighted dips is belt off, bodyweight, max reps. Dips went from 3
 * sets to 4 for it.
 */
class V35FinisherTest {

    private val gym = Equipment().at(Venue.GYM)

    @Before fun body() { BodyMass.kg = 73.0 }
    @After fun reset() { BodyMass.kg = 80.0 }

    private fun wed(name: String) = BUILD_DAYS.getValue(DayKey.WEDNESDAY).exercises.single { it.name == name }

    @Test
    fun `wednesday has 4 sets of each with the bodyweight finisher`() {
        for (name in listOf(WEIGHTED_PULL_UP, "Weighted Dip")) {
            val ex = wed(name)
            assertEquals(4, ex.sets)
            assertTrue(ex.bwFinisher)
        }
    }

    @Test
    fun `the deload has no finisher`() {
        val d = deloadDays(BUILD_DAYS).getValue(DayKey.WEDNESDAY).exercises
        assertTrue(d.none { it.bwFinisher })
    }

    @Test
    fun `three loaded sets then a bodyweight max set`() {
        val history = listOf(listOf(PrevSet(6, 15.0), PrevSet(6, 15.0), PrevSet(6, 15.0, out = true), PrevSet(9, 0.0, out = true)))
        val s = suggestExercise(WEIGHTED_PULL_UP, "5-8", 4, weighted = true, history = history, kind = ExerciseKind.MAIN, equipment = gym, rir = "1-2", bwFinisher = true)
        assertEquals(4, s.size)
        s.take(3).forEach { assertEquals(15.0, it.weight, 0.0); assertFalse(it.finisher) }
        assertTrue(s[2].repOut)
        assertEquals(0.0, s[3].weight, 0.0)
        assertTrue(s[3].finisher && s[3].repOut)
        assertEquals(10, s[3].reps)
    }

    @Test
    fun `old three-set dip history still reads, the first finisher asks for the top of the range`() {
        val history = listOf(listOf(PrevSet(8, 20.0), PrevSet(8, 20.0), PrevSet(8, 20.0, out = true)))
        val s = suggestExercise("Weighted Dip", "6-10", 4, weighted = true, history = history, kind = ExerciseKind.MAIN, equipment = gym, rir = "1-2", bwFinisher = true)
        assertEquals(4, s.size)
        s.take(3).forEach { assertEquals(20.0, it.weight, 0.0) }
        assertEquals(0.0, s[3].weight, 0.0)
        assertEquals(10, s[3].reps)
    }

    @Test
    fun `a bodyweight set after loaded ones is never the working load`() {
        val w = workingSets(listOf(PrevSet(6, 15.0), PrevSet(6, 12.5), PrevSet(6, 12.5), PrevSet(10, 0.0), PrevSet(8, 0.0)))
        assertEquals(listOf(12.5, 12.5), w.map { it.weight })
    }

    @Test
    fun `the live adjust leaves the finisher alone`() {
        val history = listOf(listOf(PrevSet(6, 15.0), PrevSet(6, 15.0), PrevSet(6, 15.0, out = true), PrevSet(9, 0.0, out = true)))
        val sugs = suggestExercise(WEIGHTED_PULL_UP, "5-8", 4, weighted = true, history = history, kind = ExerciseKind.MAIN, equipment = gym, rir = "1-2", bwFinisher = true)
        val ex = SessionExercise(
            planId = "p", name = WEIGHTED_PULL_UP, reps = "5-8", kind = ExerciseKind.MAIN, weighted = true, rir = "1-2",
            byMode = mapOf(LoadMode.WEIGHTED to ModeRef(suggestions = sugs, loadStep = 1.25)),
            sets = sugs.map { SetEntry(reps = it.reps, weight = it.weight, out = it.repOut) },
        )
        // Set 1 way short: the loaded sets come down, the finisher stays bodyweight.
        val logged = ex.copy(sets = ex.sets.mapIndexed { i, s -> if (i == 0) s.copy(reps = 3, done = true) else s })
        val after = adjustAfterSet(logged, 0)
        assertTrue(after.sets[1].weight < 15.0)
        assertEquals(0.0, after.sets[3].weight, 0.0)
        assertEquals(10, after.sets[3].reps)
    }
}

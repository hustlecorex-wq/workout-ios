package com.hustlecorex.workout

import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.DayPlan
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.HOME_DAYS
import com.hustlecorex.workout.domain.holdLadderFor
import com.hustlecorex.workout.domain.ladderFor
import com.hustlecorex.workout.domain.maxTestDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v38 (2026-12-03), his ask: a skill block opens every workout, the handstand
 * every lifting day until mastered, the front lever 2-3x a week 48-72 h apart,
 * the muscle-up twice a week 72 h apart.
 */
class V38Test {

    private val week = listOf(
        DayKey.MONDAY, DayKey.TUESDAY, DayKey.WEDNESDAY, DayKey.THURSDAY, DayKey.FRIDAY, DayKey.SATURDAY, DayKey.SUNDAY,
    )
    private val liftDays = week.filter { !BUILD_DAYS.getValue(it).isRest }

    private fun skillId(name: String, timed: Boolean) =
        if (timed) holdLadderFor(name)?.id else ladderFor(name)?.id?.takeIf { it in setOf("muscleup", "hspu") }

    private fun daysWith(id: String) = liftDays.filter { d ->
        BUILD_DAYS.getValue(d).exercises.any { skillId(it.name, it.timed) == id }
    }

    /** Hours between consecutive sessions of a skill, wrapping into next week. */
    private fun gaps(days: List<DayKey>): List<Int> {
        val idx = days.map { week.indexOf(it) }
        return idx.indices.map { i -> ((idx[(i + 1) % idx.size] - idx[i] + 7) % 7).let { if (it == 0) 7 else it } * 24 }
    }

    @Test
    fun `every lifting day opens with its skill block, the handstand first`() {
        for (plan in listOf(BUILD_DAYS, HOME_DAYS)) {
            liftDays.forEach { d ->
                val ex = plan.getValue(d).exercises.filter { it.kind != ExerciseKind.WARMUP }
                assertEquals("$d handstand first", "handstand", holdLadderFor(ex.first().name)?.id)
            }
        }
    }

    @Test
    fun `the muscle-up is twice a week, 72 h apart`() {
        val mu = daysWith("muscleup")
        assertEquals(listOf(DayKey.WEDNESDAY, DayKey.SATURDAY), mu)
        assertTrue(gaps(mu).all { it >= 72 })
        assertEquals(72, gaps(mu).first())
        // Both days run one ladder at one target, so they share one history.
        val targets = mu.map { d -> BUILD_DAYS.getValue(d).exercises.single { ladderFor(it.name)?.id == "muscleup" }.reps }
        assertEquals(1, targets.distinct().size)
    }

    @Test
    fun `the front lever is twice a week, 72 h apart, never with the back lever`() {
        val fl = daysWith("frontlever")
        assertTrue(fl.size in 2..3)
        assertEquals(72, gaps(fl).first())
        assertTrue(fl.none { d -> BUILD_DAYS.getValue(d).exercises.any { holdLadderFor(it.name)?.id == "backlever" } })
    }

    @Test
    fun `Thursday keeps the elbows light, the wall handstand is its only skill`() {
        val ids = BUILD_DAYS.getValue(DayKey.THURSDAY).exercises.mapNotNull { skillId(it.name, it.timed) }
        assertEquals(listOf("handstand"), ids)
    }

    @Test
    fun `the max test day drops Wednesday's muscle-up so the pull-up test runs fresh`() {
        val test: DayPlan = maxTestDay(BUILD_DAYS.getValue(DayKey.WEDNESDAY))
        assertTrue(test.exercises.none { ladderFor(it.name)?.id == "muscleup" })
        assertTrue(test.exercises.any { it.name == "Max Pull-Up Test" })
    }
}

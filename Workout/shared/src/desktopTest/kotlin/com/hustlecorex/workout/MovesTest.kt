package com.hustlecorex.workout

import com.hustlecorex.workout.domain.GameInput
import com.hustlecorex.workout.domain.GameItem
import com.hustlecorex.workout.domain.GameTick
import com.hustlecorex.workout.domain.computeGame
import com.hustlecorex.workout.domain.extrasOn
import com.hustlecorex.workout.domain.moveKey
import com.hustlecorex.workout.domain.moveTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v33: an extra (neck, sauna, rope...) moved to another day for one week.
 * 2026-10-05 is a Monday, so Thursday is the 8th and Saturday the 10th.
 */
class MovesTest {

    private val thu = "2026-10-08"
    private val fri = "2026-10-09"
    private val sat = "2026-10-10"
    private val nextThu = "2026-10-15"

    private val neckThu = GameItem("act-4-neck", 4, "neck", "Neck Session")
    private val neckSat = GameItem("act-6-neck", 6, "neck", "Neck Session")
    private val boxSat = GameItem("act-6-boxing", 6, "boxing", "Bag and Shadow Boxing")
    private val items = listOf(neckThu, neckSat, boxSat)

    private fun on(date: String, moves: Map<String, String>) =
        extrasOn(date, items, moves, { it.refId }, { it.weekday })

    @Test
    fun `no moves means the weekday's own list`() {
        assertEquals(listOf("act-4-neck"), on(thu, emptyMap()).map { it.item.refId })
        assertEquals(listOf("act-6-neck", "act-6-boxing"), on(sat, emptyMap()).map { it.item.refId })
        assertTrue(on(fri, emptyMap()).isEmpty())
    }

    @Test
    fun `a moved extra leaves its day and lands on the new one, this week only`() {
        val moves = mapOf(moveKey("act-4-neck", thu) to fri)
        assertTrue(on(thu, moves).isEmpty())
        val friday = on(fri, moves).single()
        assertEquals("act-4-neck", friday.item.refId)
        assertEquals(thu, friday.plannedOn)
        assertTrue(friday.moved)
        // Next Thursday it is back where the plan has it.
        val back = on(nextThu, moves).single()
        assertFalse(back.moved)
    }

    @Test
    fun `targets skip its own weekday and the day it sits on, and offer the way back first`() {
        val fresh = moveTargets(4, thu, thu, today = thu)
        assertEquals(listOf(fri, sat, "2026-10-11", "2026-10-12", "2026-10-13", "2026-10-14"), fresh)
        val moved = moveTargets(4, thu, fri, today = thu)
        assertEquals(thu, moved.first())
        assertFalse(fri in moved)
        assertFalse(nextThu in moved)
    }

    @Test
    fun `the game counts a moved extra on its new day, not as missed on the old one`() {
        val moves = mapOf(moveKey("act-4-neck", thu) to fri)
        fun game(ticks: List<GameTick>) = computeGame(
            GameInput(
                logs = emptyList(), ticks = ticks, weights = emptyMap(), photoMonths = emptySet(),
                items = items, liftDays = emptyMap(), prs = emptyList(), ropeSkillsMastered = 0,
                epoch = "2026-10-05", today = "2026-10-11", moves = moves,
            ),
        )
        val skipped = game(emptyList())
        assertFalse("Neck Session" in skipped.days.getValue(thu).missed)
        assertTrue("Neck Session" in skipped.days.getValue(fri).missed)

        val done = game(listOf(GameTick(fri, "act-4-neck", "neck", "Neck Session")))
        assertFalse("Neck Session" in done.days.getValue(fri).missed)
        assertFalse("Neck Session" in done.days.getValue(thu).missed)
    }
}

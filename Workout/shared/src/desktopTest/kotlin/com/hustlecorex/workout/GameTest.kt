package com.hustlecorex.workout

import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.GameInput
import com.hustlecorex.workout.domain.GameItem
import com.hustlecorex.workout.domain.GameTick
import com.hustlecorex.workout.domain.LoggedExercise
import com.hustlecorex.workout.domain.LoggedSet
import com.hustlecorex.workout.domain.Rank
import com.hustlecorex.workout.domain.XpKind
import com.hustlecorex.workout.domain.addDaysIso
import com.hustlecorex.workout.domain.computeGame
import com.hustlecorex.workout.domain.dayKeyOfIso
import com.hustlecorex.workout.domain.levelForXp
import com.hustlecorex.workout.domain.xpForLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The game is derived from the history, so every rule here is a pure
 * function of logs, ticks and weights. These pin the rules he was told.
 */
class GameTest {

    // 2026-10-05 is a Monday.
    private val monday = "2026-10-05"

    private fun workout(date: String, title: String, sets: Int = 9) = ActivityLog(
        id = "w$date$title", date = date, createdAt = date.replace("-", "").toLong(), workoutName = title,
        dayKey = dayKeyOfIso(date).wire, duration = 60,
        exercises = listOf(LoggedExercise("Lateral Raise", sets = List(sets) { LoggedSet(12, 6.0) })),
    )

    private fun input(
        logs: List<ActivityLog> = emptyList(),
        ticks: List<GameTick> = emptyList(),
        weights: Map<String, Double> = emptyMap(),
        items: List<GameItem> = emptyList(),
        lift: Map<DayKey, String> = emptyMap(),
        epoch: String = monday,
        today: String,
    ) = GameInput(logs, ticks, weights, emptySet(), items, lift, emptyList(), 0, epoch, today)

    @Test
    fun `the level curve starts at zero and climbs`() {
        assertEquals(0, xpForLevel(1))
        assertEquals(1, levelForXp(0))
        assertEquals(2, levelForXp(xpForLevel(2)))
        assertEquals(Rank.ROOKIE, Rank.forLevel(4))
        assertEquals(Rank.IRON, Rank.forLevel(5))
        assertEquals(Rank.LEGEND, Rank.forLevel(41))
        assertTrue(xpForLevel(40) in 90_000..130_000)
    }

    @Test
    fun `a workout earns base plus sets`() {
        val g = computeGame(input(logs = listOf(workout(monday, "Upper")), today = monday))
        // 100 + 3 x 9 sets, no streak yet so no boost.
        assertTrue(g.events.any { it.label == "Upper" && it.amount == 127 })
    }

    @Test
    fun `a missed day costs XP once it is over, and today does not yet`() {
        val tuesday = addDaysIso(monday, 1)
        val items = listOf(GameItem("sauna", DayKey.MONDAY.sundayFirstIndex, "sauna", "Sauna"))
        val today = computeGame(input(items = items, today = monday))
        assertTrue(today.events.none { it.kind == XpKind.LOSS })
        assertTrue(today.todayAtStake > 0)

        val next = computeGame(input(items = items, today = tuesday))
        val losses = next.events.filter { it.kind == XpKind.LOSS && it.amount < 0 }
        assertTrue(losses.any { it.label == "Missed: Sauna" })
        assertTrue(losses.any { it.label == "Missed: Weigh in" })
    }

    @Test
    fun `catching a day up takes the penalty back`() {
        val tuesday = addDaysIso(monday, 1)
        val lift = mapOf(DayKey.MONDAY to "Upper")
        val missed = computeGame(input(lift = lift, today = tuesday))
        assertTrue(missed.events.any { it.label == "Missed: Upper" })
        val caught = computeGame(input(lift = lift, logs = listOf(workout(monday, "Upper")), today = tuesday))
        assertFalse(caught.events.any { it.label == "Missed: Upper" })
    }

    @Test
    fun `a complete day grows the streak and a freeze saves one miss`() {
        val days = (0..3).map { addDaysIso(monday, it) }
        val weights = mapOf(days[0] to 80.0, days[2] to 80.0, days[3] to 80.0)
        // Day 1 complete, day 2 missed (a freeze covers it), day 3 complete.
        val g = computeGame(input(weights = weights, today = days[3]))
        assertEquals(0, g.freezes)
        assertEquals(3, g.streak)
        assertTrue(g.days.getValue(days[1]).frozen)

        // A second miss with no freeze left breaks it.
        val w2 = mapOf(days[0] to 80.0, days[3] to 80.0)
        val g2 = computeGame(input(weights = w2, today = days[3]))
        assertEquals(1, g2.streak)
        assertTrue(g2.events.any { it.label.startsWith("Streak of") })
    }

    @Test
    fun `nothing before the epoch can cost XP`() {
        val today = addDaysIso(monday, 3)
        val g = computeGame(input(epoch = today, logs = listOf(workout(monday, "Upper")), today = today))
        assertTrue(g.events.none { it.kind == XpKind.LOSS })
        assertTrue(g.xp > 0)
    }

    @Test
    fun `XP falling below a level shows a demotion`() {
        val start = "2026-09-01"
        val logs = (0 until 14).map { workout(addDaysIso(start, it), "Day$it", sets = 40) }
        val lift = DayKey.ORDER.associateWith { "Plan ${it.short}" }
        // Two weeks of logged sessions, then a fortnight of nothing at all.
        val g = computeGame(input(logs = logs, lift = lift, epoch = start, today = addDaysIso(start, 30)))
        assertTrue(g.peakLevel > g.level)
        assertTrue(g.demoted)
    }

    @Test
    fun `a hand tick on a lifting day pays once even with a log`() {
        val lift = mapOf(DayKey.MONDAY to "Upper")
        val ticks = listOf(GameTick(monday, "lift:monday", "lift", "Upper"))
        val g = computeGame(input(lift = lift, ticks = ticks, logs = listOf(workout(monday, "Upper")), today = monday))
        assertEquals(1, g.events.count { it.label == "Upper" })
    }
}

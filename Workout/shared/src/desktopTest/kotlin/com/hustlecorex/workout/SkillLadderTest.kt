package com.hustlecorex.workout

import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.HOLD_LADDERS
import com.hustlecorex.workout.domain.LADDERS
import com.hustlecorex.workout.domain.LoggedExercise
import com.hustlecorex.workout.domain.LoggedSet
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.deloadDays
import com.hustlecorex.workout.domain.guideFor
import com.hustlecorex.workout.domain.holdLadderFor
import com.hustlecorex.workout.domain.holdPassText
import com.hustlecorex.workout.domain.introFor
import com.hustlecorex.workout.domain.norm
import com.hustlecorex.workout.domain.prescribe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v17: the handstand ladder, the "k of n attempts" pass rule, mastery dropping
 * to one set, and a guide for every level of every skill ladder.
 */
class SkillLadderTest {

    private val program = buildDefaultProgram(0L)
    private var clock = 5_000L

    private fun log(date: String, vararg ex: LoggedExercise, phase: String = "build") = ActivityLog(
        id = "s$date${clock}",
        date = date,
        createdAt = clock++,
        workoutName = "Lower",
        phase = phase,
        dayKey = "friday",
        duration = 60,
        exercises = ex.toList(),
    )

    private fun ex(name: String, vararg secs: Int, rpe: Int? = null) =
        LoggedExercise(name = name, sets = secs.map { LoggedSet(reps = it, weight = 0.0, rpe = rpe) })

    private fun planned(day: DayKey, name: String) =
        BUILD_DAYS.getValue(day).exercises.first { norm(it.name) == norm(name) }

    private val friday = "Chest-to-Wall Handstand"

    // ─── The guides ───────────────────────────────────────────────────────

    @Test
    fun `every level of every skill ladder has a guide with steps, checks and a gate`() {
        val levels = HOLD_LADDERS.flatMap { l -> l.levels.map { it.name } } +
            listOf("hspu", "muscleup").flatMap { id -> LADDERS.first { it.id == id }.levels.map { it.name } }
        levels.forEach { name ->
            val g = guideFor(name)
            assertNotNull("no guide for $name", g)
            assertTrue("$name has no steps", g!!.how.isNotEmpty())
            assertTrue("$name has no checks", g.faults.isNotEmpty())
            assertTrue("$name has no gate", g.ready.isNotBlank())
        }
    }

    @Test
    fun `every skill ladder has an intro`() {
        (HOLD_LADDERS.map { it.id } + listOf("hspu", "muscleup")).forEach { id ->
            assertNotNull("no intro for $id", introFor(id))
        }
    }

    @Test
    fun `a gate that names the previous level quotes that level's real pass mark`() {
        HOLD_LADDERS.forEach { l ->
            l.levels.forEachIndexed { i, lv ->
                if (i == 0) return@forEachIndexed
                val prev = l.levels[i - 1]
                val ready = guideFor(lv.name)!!.ready
                val quoted = Regex("(\\d+) s " + Regex.escape(prev.name)).find(ready)?.groupValues?.get(1)?.toInt()
                if (quoted != null) assertEquals("${lv.name} quotes the wrong pass mark for ${prev.name}", prev.capSecs, quoted)
            }
        }
    }

    @Test
    fun `the pass text says whether every set or a count of attempts must hold`() {
        val wall = HOLD_LADDERS.first { it.id == "handstand" }.levels
        assertEquals("Every set holds 30 s", holdPassText(wall[0]))
        assertEquals("3 of your attempts hold 10 s", holdPassText(wall[2]))
    }

    // ─── The handstand ladder ─────────────────────────────────────────────

    @Test
    fun `the handstand ladder ends at a minute and starts at the wall`() {
        val l = HOLD_LADDERS.first { it.id == "handstand" }
        assertEquals("Chest-to-Wall Handstand", l.levels.first().name)
        assertEquals("One-Minute Handstand", l.levels.last().name)
        assertEquals(60, l.levels.last().capSecs)
        assertEquals(30, l.levels.first().capSecs)
        l.levels.forEach { assertTrue(it.name, it.startSecs < it.capSecs) }
    }

    @Test
    fun `a new handstand starts at the wall for 15 s`() {
        val rx = prescribe(program, planned(DayKey.FRIDAY, friday), emptyList(), "2026-10-23", false)!!
        assertEquals("Chest-to-Wall Handstand", rx.name)
        assertTrue(rx.reps.all { it == 15 })
    }

    @Test
    fun `the wall hold needs every set at 30 s, then the heel pulls open at 5 s`() {
        val short = listOf(log("2026-10-16", ex(friday, 30, 30, 26)))
        val a = prescribe(program, planned(DayKey.FRIDAY, friday), short, "2026-10-23", false)!!
        assertEquals("Chest-to-Wall Handstand", a.name)
        assertTrue(a.reps.all { it == 28 })

        val owned = listOf(log("2026-10-16", ex(friday, 30, 31, 30)))
        val b = prescribe(program, planned(DayKey.FRIDAY, friday), owned, "2026-10-23", false)!!
        assertEquals("Heel-Pull Handstand", b.name)
        assertTrue(b.reps.all { it == 5 })
    }

    @Test
    fun `a balance level passes on 3 attempts of the pass mark, not on its worst attempt`() {
        // Kick-Up Balance passes at 10 s on 3 attempts. Two falls early do not block it.
        val passed = listOf(log("2026-10-16", ex("Kick-Up Balance", 11, 10, 10, 4, 2)))
        val a = prescribe(program, planned(DayKey.FRIDAY, friday), passed, "2026-10-23", false)!!
        assertEquals("Freestanding Handstand", a.name)
        assertTrue(a.reps.all { it == 10 })

        // Only 2 of 5 reached it: the level stays and the target is the third best + 2.
        val not = listOf(log("2026-10-16", ex("Kick-Up Balance", 10, 10, 6, 3, 2)))
        val b = prescribe(program, planned(DayKey.FRIDAY, friday), not, "2026-10-23", false)!!
        assertEquals("Kick-Up Balance", b.name)
        assertTrue(b.reps.all { it == 8 })
    }

    @Test
    fun `fewer attempts than the count needed cannot pass the level`() {
        val two = listOf(log("2026-10-16", ex("Kick-Up Balance", 12, 12)))
        val rx = prescribe(program, planned(DayKey.FRIDAY, friday), two, "2026-10-23", false)!!
        assertEquals("Kick-Up Balance", rx.name)
    }

    @Test
    fun `falling out of an attempt is not read as a failure set that blocks the climb`() {
        val logs = listOf(log("2026-10-16", ex("Freestanding Handstand", 12, 11, 10, 3, 2, rpe = 10)))
        val rx = prescribe(program, planned(DayKey.FRIDAY, friday), logs, "2026-10-23", false)!!
        // Third best is 10, so the next target climbs to 12. A lever set at RPE 10 would have repeated.
        assertEquals("Freestanding Handstand", rx.name)
        assertTrue(rx.reps.all { it == 12 })
    }

    // ─── Mastery drops the work to one set ────────────────────────────────

    @Test
    fun `a mastered all-sets hold keeps itself alive with one set`() {
        val last = HOLD_LADDERS.first { it.id == "frontlever" }.levels.last()
        val logs = listOf(log("2026-10-16", ex(last.name, last.capSecs, last.capSecs + 1, last.capSecs)))
        val lever = BUILD_DAYS.getValue(DayKey.WEDNESDAY).exercises
            .first { it.timed && holdLadderFor(it.name)?.id == "frontlever" }
        val rx = prescribe(program, lever, logs, "2026-10-23", false)!!
        assertEquals(last.name, rx.name)
        assertTrue(rx.reason.startsWith("Mastered"))
        assertEquals(listOf(last.capSecs), rx.reps)
    }

    @Test
    fun `a mastered minute handstand needs 2 holds and then asks for one`() {
        val logs = listOf(log("2026-10-16", ex("One-Minute Handstand", 62, 60, 20)))
        val rx = prescribe(program, planned(DayKey.FRIDAY, friday), logs, "2026-10-23", false)!!
        assertEquals("One-Minute Handstand", rx.name)
        assertTrue(rx.reason.startsWith("Mastered"))
        assertEquals(listOf(60), rx.reps)
    }

    // ─── Where the handstand sits in the week ─────────────────────────────

    @Test
    fun `the handstand is the first block after the warm-up on every lifting day`() {
        // v38, his ask: every lifting day until mastered, leg days included.
        listOf(DayKey.MONDAY, DayKey.WEDNESDAY, DayKey.THURSDAY, DayKey.FRIDAY, DayKey.SATURDAY).forEach { d ->
            val names = BUILD_DAYS.getValue(d).exercises.map { it.name }
            assertEquals("$d warm-up first", "Quick Warm Up", names[0])
            // v33: the primer sits between the warm-up and the handstand.
            assertTrue("$d primer second", names[1].endsWith("Primer"))
            assertEquals("$d handstand third", friday, names[2])
            assertEquals("$d handstand ladder", "handstand", holdLadderFor(names[2])?.id)
        }
    }

    @Test
    fun `the handstand sits on no rest day`() {
        listOf(DayKey.SUNDAY, DayKey.TUESDAY).forEach { d ->
            val ids = BUILD_DAYS.getValue(d).exercises.mapNotNull { if (it.timed) holdLadderFor(it.name)?.id else null }
            assertTrue("$d has the handstand", "handstand" !in ids)
        }
    }

    @Test
    fun `a deload week keeps the handstand block at full sets`() {
        val deload = deloadDays(BUILD_DAYS)
        listOf(DayKey.MONDAY, DayKey.WEDNESDAY, DayKey.FRIDAY).forEach { d ->
            val build = BUILD_DAYS.getValue(d).exercises.first { norm(it.name) == norm(friday) }
            val cut = deload.getValue(d).exercises.first { norm(it.name) == norm(friday) }
            assertEquals("$d keeps its handstand sets", build.sets, cut.sets)
        }
    }
}

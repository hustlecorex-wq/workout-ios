package com.hustlecorex.workout

import com.hustlecorex.workout.data.db.Converters
import com.hustlecorex.workout.domain.ActiveSession
import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.LoadMode
import com.hustlecorex.workout.domain.LoggedExercise
import com.hustlecorex.workout.domain.LoggedSet
import com.hustlecorex.workout.domain.ModeRef
import com.hustlecorex.workout.domain.PRKind
import com.hustlecorex.workout.domain.PhaseKey
import com.hustlecorex.workout.domain.PrevSet
import com.hustlecorex.workout.domain.SessionExercise
import com.hustlecorex.workout.domain.SetEntry
import com.hustlecorex.workout.domain.Suggestion
import com.hustlecorex.workout.domain.Tone
import com.hustlecorex.workout.domain.applyMode
import com.hustlecorex.workout.domain.buildLastUsedMap
import com.hustlecorex.workout.domain.currentBests
import com.hustlecorex.workout.domain.detectPRs
import com.hustlecorex.workout.domain.finishSession
import com.hustlecorex.workout.domain.fmtPRValue
import com.hustlecorex.workout.domain.loggedMode
import com.hustlecorex.workout.domain.suggestExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Machine mode: the weight is the number on the stack, one number is a big
 * jump, and none of it may ever read as kilos.
 */
class MachineModeTest {

    private fun sets(n: Double, vararg reps: Int, rpe: Int? = null) = reps.map { PrevSet(it, n, rpe = rpe) }

    private fun machine(target: String, vararg history: List<PrevSet>, kind: ExerciseKind = ExerciseKind.ACCESSORY) =
        suggestExercise("Lat Pulldown", target, 3, history = history.toList(), kind = kind, machine = true)

    // ─── The rule ─────────────────────────────────────────────────────────

    // v32: machines run through the rep-out engine (RepOut.kt). One number is a
    // big jump at a low number, so the reps go past the top until the next
    // number fits the range, and the jump is always exactly one number.

    @Test
    fun `at the top the next number waits until it fits the range`() {
        // #7 to #8 is +14%: 12 reps to failure there would leave about 8.
        val s = machine("8-12", sets(7.0, 12, 12, 12))
        s.forEach { assertEquals(7.0, it.weight, 0.0) }
        assertTrue(s[0].reason, s[0].reason.startsWith("#8 after"))
        // Far enough past the top: up exactly one number.
        val up = machine("8-12", sets(7.0, 14, 14) + PrevSet(16, 7.0, out = true))
        up.forEach { assertEquals(8.0, it.weight, 0.0) }
        assertTrue(up[0].reps >= 8)
        assertEquals(Tone.UP, up[0].tone)
    }

    @Test
    fun `the last set is a rep-out on a machine too`() {
        val s = machine("8-12", sets(7.0, 10, 10, 10))
        assertEquals(listOf(11, 11, 11), s.map { it.reps })
        assertTrue(s.last().repOut)
    }

    @Test
    fun `easy sets at the top still move one number, never two`() {
        val s = machine("8-12", sets(7.0, 14, 14, 14, rpe = 6))
        s.forEach { assertEquals(8.0, it.weight, 0.0) }
    }

    @Test
    fun `easy sets inside the range build reps on the same number`() {
        val s = machine("8-12", sets(7.0, 9, 9, 9, rpe = 7))
        s.forEach { assertEquals(7.0, it.weight, 0.0) }
        assertTrue(s[0].reps > 9)
    }

    @Test
    fun `a jump that lands well under the range goes back one number`() {
        val s = machine("8-12", sets(8.0, 6, 5, 5), sets(7.0, 12, 12, 12))
        s.forEach {
            assertEquals(7.0, it.weight, 0.0)
            assertEquals(Tone.DOWN, it.tone)
        }
        assertTrue(s[0].reason, s[0].reason.startsWith("#8 was too big a jump"))
        assertTrue(s[0].reps >= 9)
    }

    @Test
    fun `one miss repeats the number, two in a row come off one`() {
        val once = machine("8-12", sets(8.0, 7, 7, 7), sets(7.0, 12, 12, 12))
        once.forEach {
            assertEquals(8.0, it.weight, 0.0)
            assertEquals(8, it.reps)
            assertEquals(Tone.HOLD, it.tone)
        }
        val twice = machine("8-12", sets(8.0, 7, 7, 7), sets(8.0, 7, 7, 7), sets(7.0, 12, 12, 12))
        twice.forEach {
            assertEquals(7.0, it.weight, 0.0)
            assertEquals(Tone.DOWN, it.tone)
        }
    }

    @Test
    fun `number 1 never goes lower`() {
        val s = machine("8-12", sets(1.0, 5, 5, 5), sets(1.0, 5, 5, 5))
        s.forEach { assertEquals(1.0, it.weight, 0.0) }
    }

    @Test
    fun `the first machine session asks for a number`() {
        val s = machine("8-12")
        s.forEach {
            assertEquals(0.0, it.weight, 0.0)
            assertEquals(8, it.reps)
            assertTrue(it.reason, it.reason.contains("number"))
        }
    }

    @Test
    fun `a deload keeps the number`() {
        val s = suggestExercise("Lat Pulldown", "8-12", 3, history = listOf(sets(9.0, 10, 10, 9)), machine = true, deload = true)
        s.forEach { assertEquals(9.0, it.weight, 0.0) }
    }

    // ─── Logging and reading back ─────────────────────────────────────────

    private fun session(vararg sets: SetEntry) = ActiveSession(
        phase = PhaseKey.BUILD,
        dayKey = DayKey.WEDNESDAY,
        title = "Upper A",
        startedAt = 0L,
        date = "2026-10-29",
        exercises = listOf(
            SessionExercise(planId = "p1", name = "Lat Pulldown", reps = "8-12", kind = ExerciseKind.ACCESSORY, machine = true, sets = sets.toList()),
        ),
    )

    @Test
    fun `machine sets are logged as their own entry and read back as machine`() {
        val log = finishSession(
            session(
                SetEntry(reps = 10, weight = 40.0, done = true),
                SetEntry(reps = 12, weight = 7.0, done = true, machine = true),
                SetEntry(reps = 11, weight = 7.0, done = true, machine = true),
            ),
            60_000L,
        ) { "id1" }
        assertNotNull(log)
        val exs = log!!.exercises
        assertEquals(2, exs.size)
        val m = exs.first { it.machine == true }
        assertEquals(listOf(12, 11), m.sets.map { it.reps })
        assertEquals(LoadMode.MACHINE, loggedMode(m))
        assertEquals(LoadMode.WEIGHTED, loggedMode(exs.first { it.machine != true }))
    }

    @Test
    fun `machine history never mixes with the kilo history`() {
        val logs = listOf(
            ActivityLog(
                id = "a", date = "2026-10-22", createdAt = 1L, workoutName = "Upper A", dayKey = "wednesday", duration = 60,
                exercises = listOf(
                    LoggedExercise("Lat Pulldown", sets = listOf(LoggedSet(12, 7.0), LoggedSet(12, 7.0)), machine = true),
                ),
            ),
            ActivityLog(
                id = "b", date = "2026-10-15", createdAt = 0L, workoutName = "Upper A", dayKey = "wednesday", duration = 60,
                exercises = listOf(LoggedExercise("Lat Pulldown", weighted = true, sets = listOf(LoggedSet(10, 45.0)))),
            ),
        )
        val map = buildLastUsedMap(logs, DayKey.WEDNESDAY, wantedTitle = "Upper A")
        assertEquals(7.0, map["latpulldown|machine"]!!.sets.first().weight, 0.0)
        assertEquals(45.0, map["latpulldown|weighted"]!!.sets.first().weight, 0.0)
    }

    @Test
    fun `a machine record is a number, with no 1RM`() {
        val logs = listOf(
            ActivityLog(
                id = "a", date = "2026-10-22", createdAt = 1L, workoutName = "Upper A", duration = 60,
                exercises = listOf(LoggedExercise("Lat Pulldown", sets = listOf(LoggedSet(10, 9.0)), machine = true)),
            ),
        )
        val bests = currentBests(detectPRs(logs)).filter { it.mode == LoadMode.MACHINE }
        val top = bests.first { it.kind == PRKind.MAX_WEIGHT }
        assertEquals("#9", fmtPRValue(top))
        assertTrue(bests.none { it.kind == PRKind.EST_1RM })
    }

    @Test
    fun `rows that are not machine keep their stored shape`() {
        val plain = Converters.encodeExercises(listOf(LoggedExercise("Dip", sets = listOf(LoggedSet(10, 0.0)))))
        assertFalse(plain, plain.contains("machine"))
        val back = Converters.decodeExercises(Converters.encodeExercises(listOf(LoggedExercise("Lat Pulldown", machine = true))))
        assertEquals(true, back.first().machine)
    }

    @Test
    fun `switching from kilos to the machine never keeps a kilo number`() {
        val ex = SessionExercise(
            planId = "p1", name = "Lat Pulldown", reps = "8-12", kind = ExerciseKind.ACCESSORY, weighted = true,
            sets = listOf(SetEntry(reps = 10, weight = 45.0), SetEntry(reps = 10, weight = 45.0)),
            byMode = mapOf(LoadMode.MACHINE to ModeRef(suggestions = listOf(Suggestion(10, 7.0, "x", Tone.HOLD)))),
        )
        val on = applyMode(ex, LoadMode.MACHINE)
        assertEquals(LoadMode.MACHINE, on.mode)
        assertEquals(7.0, on.sets[0].weight, 0.0)
        // No suggestion for the second set: the 45 kg is cleared, not read as number 45.
        assertEquals(0.0, on.sets[1].weight, 0.0)
        assertFalse(on.weighted)
    }
}

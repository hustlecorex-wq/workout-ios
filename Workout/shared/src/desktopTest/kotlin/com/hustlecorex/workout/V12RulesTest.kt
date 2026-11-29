package com.hustlecorex.workout

import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.Equipment
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.LoadMode
import com.hustlecorex.workout.domain.LoggedExercise
import com.hustlecorex.workout.domain.LoggedSet
import com.hustlecorex.workout.domain.PrevSet
import com.hustlecorex.workout.domain.Tone
import com.hustlecorex.workout.domain.fatiguedLogIds
import com.hustlecorex.workout.domain.suggestExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The v12 rules that did not exist before: the 16 kg ceiling, the vest
 * switch, the rep-range re-base, holds in small steps, bad-day detection.
 */
class V12RulesTest {

    private fun three(reps: Int, kg: Double, tempo: String? = null) =
        listOf(PrevSet(reps, kg, tempo = tempo), PrevSet(reps, kg, tempo = tempo), PrevSet(reps, kg, tempo = tempo))

    // ─── The dumbbell ceiling ─────────────────────────────────────────────

    @Test
    fun `at 16 kg the reps keep climbing past the range`() {
        val s = suggestExercise("One-Arm Dumbbell Row", "10-20", 3, weighted = true, history = listOf(three(12, 16.0)))
        s.forEach {
            assertEquals(16.0, it.weight, 0.0)
            assertEquals(13, it.reps)
            assertNull(it.technique)
        }
        // An isolation move at the top of its written range does not stop at 15.
        val ext = suggestExercise("Incline Dumbbell Curl", "10-15", 3, weighted = true, history = listOf(three(15, 16.0)))
        assertEquals(16, ext[0].reps)
    }

    @Test
    fun `a jump that would pass 16 kg lands on 16`() {
        val s = suggestExercise("Overhead Press", "8-15", 3, weighted = true, history = listOf(three(15, 15.0)))
        s.forEach { assertEquals(16.0, it.weight, 0.0) }
        assertEquals(Tone.UP, s[0].tone)
    }

    @Test
    fun `reps owned at the ceiling move on to slow reps, then partials, then myo-reps`() {
        // A compound dumbbell move extends to 20, then slows down.
        val slow = suggestExercise("One-Arm Dumbbell Row", "10-20", 3, weighted = true, history = listOf(three(20, 16.0)))
        assertEquals("slow", slow[0].technique)
        assertEquals(13, slow[0].reps) // 65% of 20, never under the range
        assertEquals(16.0, slow[0].weight, 0.0)

        val climbing = suggestExercise("One-Arm Dumbbell Row", "10-20", 3, weighted = true, history = listOf(three(14, 16.0, "slow")))
        assertEquals("slow", climbing[0].technique)
        assertEquals(15, climbing[0].reps)

        val partials = suggestExercise("One-Arm Dumbbell Row", "10-20", 3, weighted = true, history = listOf(three(20, 16.0, "slow")))
        assertEquals("partials", partials[0].technique)

        val myo = suggestExercise("One-Arm Dumbbell Row", "10-20", 3, weighted = true, history = listOf(three(20, 16.0, "partials")))
        assertEquals("myo", myo[0].technique)

        val done = suggestExercise("One-Arm Dumbbell Row", "10-20", 3, weighted = true, history = listOf(three(20, 16.0, "myo")))
        assertEquals("myo", done[0].technique)
        assertTrue(done[0].reason, done[0].reason.contains("harder"))
    }

    @Test
    fun `isolation work extends to 30 before it slows down`() {
        val s = suggestExercise("Lateral Raise", "12-20", 5, weighted = true, history = listOf(three(25, 16.0)))
        assertEquals(26, s[0].reps)
        assertNull(s[0].technique)
    }

    @Test
    fun `heavier dumbbells in settings lift the ceiling`() {
        val s = suggestExercise(
            "Lateral Raise", "12-20", 3, weighted = true,
            history = listOf(three(20, 16.0)),
            equipment = Equipment(dumbbellMaxKg = 24.0),
        )
        assertEquals(17.0, s[0].weight, 0.0)
    }

    // ─── Bodyweight to load ───────────────────────────────────────────────

    @Test
    fun `a dip at the top of its range at bodyweight puts the vest on`() {
        val s = suggestExercise("Ring Dip", "8-12", 3, weighted = false, history = listOf(three(12, 0.0)), kind = ExerciseKind.MAIN)
        s.forEach {
            assertEquals(LoadMode.WEIGHTED, it.mode)
            assertEquals(6.0, it.weight, 0.0)
            assertEquals(9, it.reps)
        }
    }

    @Test
    fun `the first vest load never passes the vest`() {
        val s = suggestExercise(
            "Ring Dip", "8-12", 3, history = listOf(three(12, 0.0)), kind = ExerciseKind.MAIN,
            equipment = Equipment(vestMaxKg = 4.0),
        )
        assertEquals(4.0, s[0].weight, 0.0)
    }

    // ─── Rep range re-base ────────────────────────────────────────────────

    @Test
    fun `a lift moved onto a lighter rep range is re-based from its 1RM`() {
        // Saturday's 28 kg x 3 read on Wednesday's 6-10 day.
        val s = suggestExercise("Weighted Pull-Up", "6-10", 3, weighted = true, history = listOf(three(3, 28.0)), kind = ExerciseKind.MAIN)
        // v32: the heaviest belt load that leaves the early sets a rep above the bottom.
        s.forEach { assertEquals(18.0, it.weight, 0.0) }
        assertEquals(7, s[0].reps)
    }

    @Test
    fun `the phone case - 28 kg x 4 from the old heavy day fits Wednesday's 6-10`() {
        val s = suggestExercise("Weighted Pull-Up", "6-10", 3, weighted = true, history = listOf(three(4, 28.0), three(3, 30.0)), kind = ExerciseKind.MAIN)
        assertTrue(s[0].weight in 17.0..21.0)
        assertEquals(7, s[0].reps)
    }

    @Test
    fun `two misses at a load that once reached the range come off a step`() {
        val s = suggestExercise(
            "Back Squat", "8-12", 3, weighted = true,
            history = listOf(three(7, 40.0), three(7, 40.0), three(9, 40.0)),
        )
        assertEquals(38.0, s[0].weight, 0.0)
        assertEquals(Tone.DOWN, s[0].tone)
    }

    // ─── Deload ───────────────────────────────────────────────────────────

    @Test
    fun `a deload week repeats the load and the reps`() {
        val dip = suggestExercise("Weighted Dip", "6-10", 2, weighted = true, history = listOf(listOf(PrevSet(9, 30.0), PrevSet(8, 30.0))), kind = ExerciseKind.MAIN, deload = true)
        assertEquals(30.0, dip[0].weight, 0.0)
        assertEquals(9, dip[0].reps)
        assertEquals(8, dip[1].reps)
        assertEquals(Tone.HOLD, dip[0].tone)
        // Even a bodyweight move at the top does not put the vest on in a deload.
        val ring = suggestExercise("Ring Dip", "8-12", 2, history = listOf(three(12, 0.0)), kind = ExerciseKind.MAIN, deload = true)
        assertNull(ring[0].mode)
        assertEquals(12, ring[0].reps)
        // Holds do not grow.
        val hang = suggestExercise("Dead Hang", "60", 2, timed = true, history = listOf(listOf(PrevSet(45, 0.0))), deload = true)
        assertEquals(45, hang[0].reps)
    }

    // ─── Kind-aware top of range ──────────────────────────────────────────

    @Test
    fun `early sets at the top take one plate, and only one without reps to spare`() {
        // v32: the rep-out set (9) may fall short of the top; the jump happens
        // when it keeps every set in the range, one plate only.
        val hist = listOf(listOf(PrevSet(10, 30.0), PrevSet(10, 30.0), PrevSet(9, 30.0)))
        val main = suggestExercise("Weighted Dip", "6-10", 3, weighted = true, history = hist, kind = ExerciseKind.MAIN)
        assertEquals(31.0, main[0].weight, 0.0)
        assertTrue(main[2].reps >= 6)
        val acc = suggestExercise("Weighted Dip", "6-10", 3, weighted = true, history = hist, kind = ExerciseKind.ACCESSORY)
        assertEquals(31.0, acc[0].weight, 0.0)
    }

    @Test
    fun `reps left in the tank jump as far as the range allows`() {
        // 12 at RPE 7 on 10 kg is 15 to failure. 12 kg would leave 8, under the
        // range, so the jump is 11 kg, where the sets land in 10-12.
        val easy = listOf(listOf(PrevSet(12, 10.0, rpe = 7), PrevSet(12, 10.0, rpe = 7), PrevSet(12, 10.0, rpe = 7)))
        val s = suggestExercise("Hammer Curl", "10-12", 3, weighted = true, history = easy)
        assertEquals(11.0, s[0].weight, 0.0)
        assertTrue(s.all { it.reps >= 10 })
    }

    // ─── Bad days ─────────────────────────────────────────────────────────

    @Test
    fun `the session after a bad day repeats it`() {
        val s = suggestExercise(
            "Back Squat", "3-6", 3, weighted = true,
            history = listOf(three(3, 80.0), three(5, 80.0)),
            kind = ExerciseKind.MAIN,
            fatigued = listOf(true, false),
        )
        s.forEach {
            assertEquals(80.0, it.weight, 0.0)
            assertEquals(3, it.reps)
            assertEquals(Tone.HOLD, it.tone)
        }
    }

    @Test
    fun `three lifts down together in one session is a bad day`() {
        fun ex(name: String, reps: Int, kg: Double) = LoggedExercise(name, sets = List(3) { LoggedSet(reps, kg) })
        val a = ActivityLog("a", "2026-09-01", 1, workoutName = "Lower", duration = 60,
            exercises = listOf(ex("Back Squat", 6, 80.0), ex("Romanian Deadlift", 10, 60.0), ex("Leg Extension", 14, 40.0)))
        val b = ActivityLog("b", "2026-09-08", 2, workoutName = "Lower", duration = 60,
            exercises = listOf(ex("Back Squat", 3, 80.0), ex("Romanian Deadlift", 7, 60.0), ex("Leg Extension", 11, 40.0)))
        val c = ActivityLog("c", "2026-09-15", 3, workoutName = "Lower", duration = 60,
            exercises = listOf(ex("Back Squat", 2, 80.0), ex("Romanian Deadlift", 7, 60.0), ex("Leg Extension", 12, 40.0)))
        val bad = fatiguedLogIds(listOf(a, b, c))
        assertEquals(setOf("b"), bad)
    }

    // ─── Holds ────────────────────────────────────────────────────────────

    @Test
    fun `holds grow 2 s under 30 s and 3 s past it`() {
        assertEquals(22, suggestExercise("Plank", "30", 1, timed = true, history = listOf(listOf(PrevSet(20, 0.0))))[0].reps)
        assertEquals(36, suggestExercise("Dead Hang", "60", 1, timed = true, history = listOf(listOf(PrevSet(33, 0.0))))[0].reps)
    }

    @Test
    fun `a dead hang owned at 60 s takes a kilo and drops back to 30`() {
        val s = suggestExercise("Dead Hang", "60", 2, timed = true, history = listOf(listOf(PrevSet(60, 0.0), PrevSet(61, 0.0))))
        assertEquals(LoadMode.WEIGHTED, s[0].mode)
        assertEquals(1.0, s[0].weight, 0.0)
        assertEquals(30, s[0].reps)
    }

    @Test
    fun `a plain hold grows to one and a half times its time and stays, a stretch keeps its time`() {
        val s = suggestExercise("L-Sit Hold", "45", 2, timed = true, history = listOf(listOf(PrevSet(67, 0.0), PrevSet(68, 0.0))))
        assertEquals(67, s[0].reps)
        assertEquals(Tone.HOLD, s[0].tone)
        // v33: stretches hold a fixed time (Mobility.kt), past the dose more time buys nothing.
        val c = suggestExercise("Couch Stretch", "60", 2, timed = true, history = listOf(listOf(PrevSet(60, 0.0), PrevSet(60, 0.0))))
        assertEquals(60, c[0].reps)
    }
}

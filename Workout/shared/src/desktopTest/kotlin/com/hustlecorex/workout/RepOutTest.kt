package com.hustlecorex.workout

import com.hustlecorex.workout.domain.BodyMass
import com.hustlecorex.workout.domain.Effort
import com.hustlecorex.workout.domain.Equipment
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.LoadLadder
import com.hustlecorex.workout.domain.LoadMode
import com.hustlecorex.workout.domain.ModeRef
import com.hustlecorex.workout.domain.PrevSet
import com.hustlecorex.workout.domain.SessionExercise
import com.hustlecorex.workout.domain.SetEntry
import com.hustlecorex.workout.domain.Suggestion
import com.hustlecorex.workout.domain.Tone
import com.hustlecorex.workout.domain.Venue
import com.hustlecorex.workout.domain.adjustAfterSet
import com.hustlecorex.workout.domain.effortFor
import com.hustlecorex.workout.domain.learnedStep
import com.hustlecorex.workout.domain.loadLadderFor
import com.hustlecorex.workout.domain.readSession
import com.hustlecorex.workout.domain.repCurveFor
import com.hustlecorex.workout.domain.repsAt
import com.hustlecorex.workout.domain.suggestExercise
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * v32: the rep-out engine (RepOut.kt). Fixtures are his real gym log from
 * 2026-10-28 to 2026-11-12 where it matters.
 */
class RepOutTest {

    private val gym = Equipment().at(Venue.GYM)

    @Before fun body() { BodyMass.kg = 73.0 }
    @After fun reset() { BodyMass.kg = 80.0 }

    private fun sets(kg: Double, vararg reps: Int) = reps.map { PrevSet(it, kg) }
    private fun printAll(label: String, s: List<Suggestion>) =
        println("$label -> " + s.joinToString(" | ") { "${it.weight}x${it.reps}${if (it.repOut) "+" else ""} (${it.reason})" })

    // ─── Effort and reading ───────────────────────────────────────────────

    @Test
    fun `the plan's reps in reserve set the effort of the early sets and the rep-out`() {
        assertEquals(Effort(1, 0), effortFor(ExerciseKind.ACCESSORY, "0-1"))
        assertEquals(Effort(2, 1), effortFor(ExerciseKind.MAIN, "1-2"))
        assertEquals(Effort(1, 1), effortFor(ExerciseKind.ACCESSORY, "1"))
        assertEquals(Effort(2, 1), effortFor(ExerciseKind.MAIN, null))
    }

    @Test
    fun `a collapsed last set says the early sets were near the limit`() {
        val r = readSession(sets(30.0, 6, 6, 3), Effort(2, 1))!!
        // Not 6 + 2 in reserve: the 3 says the 6s were close to failure.
        assertEquals(6, r.tEarly)
        assertEquals(4, r.kLast)
        val even = readSession(sets(9.0, 19, 19, 19, 19), Effort(1, 0))!!
        assertEquals(20, even.tEarly)
        assertEquals(19, even.kLast)
        assertFalse(even.measured)
    }

    @Test
    fun `a rep-out set that beat the early sets is a measurement`() {
        val s = sets(9.0, 19, 19, 19) + PrevSet(24, 9.0, out = true)
        val r = readSession(s, Effort(1, 0))!!
        assertTrue(r.measured)
        assertEquals(24, r.kLast)
        assertEquals(25, r.tEarly)
    }

    // ─── The kit ──────────────────────────────────────────────────────────

    @Test
    fun `each lift moves on the loads its kit really has`() {
        // Dumbbells on the gym rack: 24 -> 26, never 25.
        assertEquals(26.0, loadLadderFor("Incline Dumbbell Press", false, gym, emptyList())!!.up(24.0)!!, 0.0)
        // A half-kilo dumbbell he really used steps from where it is.
        assertEquals(24.5, loadLadderFor("Incline Dumbbell Press", false, gym, emptyList())!!.up(22.5)!!, 0.0)
        // One plate on the belt, a plate a side on the sled.
        assertEquals(21.25, loadLadderFor("Weighted Pull-Up", false, gym, emptyList())!!.up(20.0)!!, 0.0)
        assertEquals(82.5, loadLadderFor("Hack Squat", false, gym, emptyList())!!.up(80.0)!!, 0.0)
        // A stack: one number at a time.
        assertEquals(10.0, loadLadderFor("Leg Extension", true, gym, emptyList())!!.up(9.0)!!, 0.0)
        // Home caps the dumbbell at 16.
        assertEquals(null, loadLadderFor("Hammer Curl", false, Equipment(), emptyList())!!.up(16.0))
    }

    @Test
    fun `a cable's jump is read off his own log`() {
        // 7 then 9 on the cable raise: the stack moves 2 at a time.
        assertEquals(2.0, learnedStep(listOf(sets(9.0, 19), sets(7.0, 14)), 2.5), 0.0)
        // 23, 27, 32 on the pushdown: 4.
        assertEquals(4.0, learnedStep(listOf(sets(32.0, 10), sets(27.0, 10), sets(23.0, 10)), 2.5), 0.0)
        // 45 to 54 is two plates skipped, not the stack: the default stays.
        assertEquals(2.5, learnedStep(listOf(sets(54.0, 11), sets(45.0, 10)), 2.5), 0.0)
        // Nothing logged: the default.
        assertEquals(2.5, learnedStep(emptyList(), 2.5), 0.0)
    }

    @Test
    fun `his own rep curve comes from two rep-outs at two loads`() {
        // 20 kg: 11 to failure. 30 kg: 4 to failure. Reps fall far faster than Epley says.
        val hist = listOf(
            listOf(PrevSet(6, 30.0), PrevSet(4, 30.0, rpe = 10)),
            listOf(PrevSet(10, 20.0), PrevSet(11, 20.0, rpe = 10)),
        )
        val c = repCurveFor("Weighted Dip", hist, emptyList(), Effort(2, 1), false)
        assertTrue("curve $c", c > 40.0)
        // Nothing measured: Epley.
        assertEquals(30.0, repCurveFor("Weighted Dip", listOf(sets(20.0, 10, 10)), emptyList(), Effort(2, 1), false), 0.0)
        // The curve changes what a jump costs.
        assertTrue(repsAt(11, 20.0, 25.0, 73.0, c) < repsAt(11, 20.0, 25.0, 73.0, 30.0))
    }

    // ─── The rule on his real log ─────────────────────────────────────────

    @Test
    fun `the last set is a rep-out and has to beat last time`() {
        // Cable lateral raise, 9 kg x 19 on all four sets (2026-11-11).
        val s = suggestExercise(
            "Cable Lateral Raise", "12-20", 4, weighted = true, kind = ExerciseKind.ACCESSORY,
            history = listOf(sets(9.0, 19, 19, 19, 19), sets(9.0, 18, 18, 18, 18)),
            equipment = gym, rir = "0-1",
        )
        printAll("cable raise", s)
        s.forEach { assertEquals(9.0, it.weight, 0.0) }
        assertEquals(listOf(20, 20, 20, 20), s.map { it.reps })
        assertTrue(s.last().repOut)
        assertFalse(s.first().repOut)
        assertTrue(s.last().reason, s.last().reason.contains("to failure"))
    }

    @Test
    fun `a real rep-out moves the early sets with it, not one rep a week`() {
        val s = suggestExercise(
            "Cable Lateral Raise", "12-20", 4, weighted = true, kind = ExerciseKind.ACCESSORY,
            history = listOf(sets(9.0, 17, 17, 17) + PrevSet(21, 9.0, out = true)),
            equipment = gym, rir = "0-1",
        )
        printAll("rep-out 21", s)
        // Early sets 17 -> 20 (capped at +3), the rep-out to beat 21.
        assertEquals(20, s[0].reps)
        assertEquals(22, s[3].reps)
    }

    @Test
    fun `a jump too big for the range keeps the reps climbing first`() {
        // 9 kg on a stack that moves 2.5 (11.5 is +28%). Rep-out 22 to failure.
        val s = suggestExercise(
            "Cable Lateral Raise", "12-20", 4, weighted = true, kind = ExerciseKind.ACCESSORY,
            history = listOf(sets(9.0, 20, 20, 20) + PrevSet(22, 9.0, out = true)),
            equipment = gym, rir = "0-1",
        )
        printAll("big jump", s)
        s.forEach { assertEquals(9.0, it.weight, 0.0) }
        assertTrue(s[0].reason, s[0].reason.startsWith("11.5 kg after"))
        // Far enough past the top, the jump lands in the range.
        val later = suggestExercise(
            "Cable Lateral Raise", "12-20", 4, weighted = true, kind = ExerciseKind.ACCESSORY,
            history = listOf(sets(9.0, 25, 25, 25) + PrevSet(27, 9.0, out = true)),
            equipment = gym, rir = "0-1",
        )
        printAll("jump lands", later)
        assertEquals(11.5, later[0].weight, 0.0)
        assertTrue(later[0].reps >= 12)
    }

    @Test
    fun `the weighted dip that jumped 20 to 30 kg comes back to a load that fits`() {
        // 2026-11-11: 30 x 4, 30 x 4 (then 20 x 4). A week before: 20 x 10 at RPE 9.
        val s = suggestExercise(
            "Weighted Dip", "6-10", 3, weighted = true, kind = ExerciseKind.MAIN,
            history = listOf(
                listOf(PrevSet(4, 30.0), PrevSet(4, 30.0), PrevSet(4, 20.0)),
                listOf(PrevSet(10, 20.0), PrevSet(10, 20.0, rpe = 9), PrevSet(10, 20.0, rpe = 9)),
            ),
            equipment = gym, rir = "1-2",
        )
        printAll("dip", s)
        assertTrue("dip ${s[0].weight}", s[0].weight in 20.0..27.5)
        assertEquals(Tone.DOWN, s[0].tone)
        assertTrue(s[0].reps >= 6)
    }

    @Test
    fun `a jump is never more than one step without reps past the top`() {
        // Weighted pull-up 5-8 at 20 kg, 8 on every set, unrated.
        val s = suggestExercise(
            "Weighted Pull-Up", "5-8", 4, weighted = true, kind = ExerciseKind.MAIN,
            history = listOf(sets(20.0, 8, 8, 8, 8)),
            equipment = gym, rir = "1-2",
        )
        printAll("pull-up top", s)
        assertEquals(21.25, s[0].weight, 0.0)
        // Rated well past the top: more than one plate, inside 10% of what moves.
        val easy = suggestExercise(
            "Weighted Pull-Up", "5-8", 4, weighted = true, kind = ExerciseKind.MAIN,
            history = listOf(listOf(PrevSet(10, 20.0, rpe = 7), PrevSet(10, 20.0, rpe = 7), PrevSet(10, 20.0, rpe = 8), PrevSet(10, 20.0, rpe = 8))),
            equipment = gym, rir = "1-2",
        )
        printAll("pull-up easy", easy)
        assertTrue(easy[0].weight > 21.25)
        assertTrue(easy[0].weight <= 20.0 + 0.10 * 93.0 + 1e-6)
        assertTrue(easy.all { it.reps in 5..10 })
    }

    @Test
    fun `hack squat with an RPE 7 first set builds reps at the same load`() {
        // 2026-11-12: 80 x 6 at RPE 7, then 6, 6, 6. Range 6-10.
        val s = suggestExercise(
            "Hack Squat", "6-10", 4, weighted = true, kind = ExerciseKind.MAIN,
            history = listOf(listOf(PrevSet(6, 80.0, rpe = 7), PrevSet(6, 80.0), PrevSet(6, 80.0), PrevSet(6, 80.0)), sets(80.0, 5, 5, 5, 5)),
            equipment = gym, rir = "1-2",
        )
        printAll("hack squat", s)
        s.forEach { assertEquals(80.0, it.weight, 0.0) }
        assertEquals(7, s[0].reps)
        assertTrue(s.last().reason, s.last().reason.contains("stop 1 short"))
    }

    @Test
    fun `machine numbers jump one at a time once the next number fits`() {
        // Leg extension in machine mode, #9 x 13, range 10-15.
        val mid = suggestExercise(
            "Leg Extension", "10-15", 3, weighted = false, kind = ExerciseKind.ACCESSORY,
            history = listOf(sets(9.0, 13, 13, 13)), machine = true, equipment = gym, rir = "0-1",
        )
        printAll("leg ext mid", mid)
        mid.forEach { assertEquals(9.0, it.weight, 0.0) }
        val top = suggestExercise(
            "Leg Extension", "10-15", 3, weighted = false, kind = ExerciseKind.ACCESSORY,
            history = listOf(sets(9.0, 16, 16) + PrevSet(18, 9.0, out = true)), machine = true, equipment = gym, rir = "0-1",
        )
        printAll("leg ext top", top)
        assertEquals(10.0, top[0].weight, 0.0)
        assertTrue(top[0].reason.contains("#10"))
    }

    @Test
    fun `two misses in a row come down to a load picked for the reps`() {
        val s = suggestExercise(
            "Incline Dumbbell Press", "8-12", 3, weighted = true, kind = ExerciseKind.ACCESSORY,
            history = listOf(sets(26.0, 7, 7, 6), sets(26.0, 7, 7, 7), sets(24.0, 12, 12, 12)),
            equipment = gym, rir = "1",
        )
        printAll("misses", s)
        assertEquals(24.0, s[0].weight, 0.0)
        assertEquals(Tone.DOWN, s[0].tone)
        // Not the range bottom: what 24 kg really leaves at the planned effort.
        assertTrue(s[0].reps >= 9)
    }

    @Test
    fun `a deload repeats the load and the reps with no rep-out`() {
        val s = suggestExercise(
            "Hammer Curl", "10-15", 4, weighted = true, kind = ExerciseKind.ACCESSORY,
            history = listOf(sets(18.0, 11, 11, 11, 11)), equipment = gym, rir = "0-1", deload = true,
        )
        s.forEach {
            assertEquals(18.0, it.weight, 0.0)
            assertEquals(11, it.reps)
            assertFalse(it.repOut)
        }
    }

    @Test
    fun `the neck is never a rep-out`() {
        val s = suggestExercise(
            "Lying Neck Flexion", "15-25", 2, weighted = true, kind = ExerciseKind.ACCESSORY,
            history = listOf(sets(5.0, 21, 21)), equipment = gym,
        )
        assertTrue(s.none { it.repOut })
    }

    // ─── Live: the sets left follow the set just logged ───────────────────

    private fun live(planned: List<Suggestion>, done: SetEntry, mode: LoadMode = LoadMode.WEIGHTED, step: Double = 2.0): SessionExercise {
        val ref = ModeRef(suggestions = planned, loadStep = step, loadGrid = true, loadMax = 50.0)
        val sets = planned.mapIndexed { i, s -> if (i == 0) done.copy(done = true) else SetEntry(s.reps, s.weight, out = s.repOut) }
        return SessionExercise(
            planId = "p", name = "Incline Dumbbell Press", reps = "8-12", kind = ExerciseKind.ACCESSORY,
            weighted = mode == LoadMode.WEIGHTED, machine = mode == LoadMode.MACHINE,
            byMode = mapOf(mode to ref), sets = sets, rir = "1",
        )
    }

    private val plan24 = listOf(
        Suggestion(10, 24.0, "x", Tone.UP), Suggestion(10, 24.0, "x", Tone.UP),
        Suggestion(10, 24.0, "x", Tone.UP), Suggestion(11, 24.0, "Last set", Tone.UP, repOut = true),
    )

    @Test
    fun `a short first set takes the rest of the sets down a dumbbell`() {
        val out = adjustAfterSet(live(plan24, SetEntry(6, 24.0)), 0)
        assertEquals(22.0, out.sets[1].weight, 0.0)
        assertEquals(22.0, out.sets[3].weight, 0.0)
        assertTrue(out.sets[1].reps >= 8)
        assertTrue(out.byMode.getValue(LoadMode.WEIGHTED).suggestions[1].reason.startsWith("Set 1 was short"))
    }

    @Test
    fun `a light first set past the top moves the rest up a dumbbell`() {
        val out = adjustAfterSet(live(plan24, SetEntry(13, 24.0)), 0)
        assertEquals(26.0, out.sets[1].weight, 0.0)
        assertTrue(out.sets[1].reps >= 9)
    }

    @Test
    fun `an ordinary first set only moves the reps, and a typed cell is never touched`() {
        val ex = live(plan24, SetEntry(11, 24.0))
        val typed = ex.copy(sets = ex.sets.mapIndexed { i, s -> if (i == 2) s.copy(reps = 9) else s })
        val out = adjustAfterSet(typed, 0)
        assertEquals(24.0, out.sets[1].weight, 0.0)
        assertEquals(11, out.sets[1].reps)
        // He typed 9 on set 3 himself: it stays.
        assertEquals(9, out.sets[2].reps)
        // The rep-out moves with set 1: 11 at 1 in reserve, stop 1 short, beat it by one.
        assertEquals(11, out.sets[3].reps)
        assertEquals(24.0, out.sets[3].weight, 0.0)
        // Done sets are never touched.
        assertEquals(11, out.sets[0].reps)
    }

    @Test
    fun `nothing live without a load ladder`() {
        val ex = live(plan24, SetEntry(6, 24.0)).let { e -> e.copy(byMode = mapOf(LoadMode.WEIGHTED to e.byMode.getValue(LoadMode.WEIGHTED).copy(loadStep = null))) }
        assertEquals(ex, adjustAfterSet(ex, 0))
    }

    @Test
    fun `a ladder never offers a load the kit does not have`() {
        val l = LoadLadder(2.0, grid = true, max = 30.0)
        assertEquals(listOf(26.0, 28.0, 30.0), l.upsTo(24.0, 31.0))
        assertEquals(listOf(22.0, 20.0), l.downsTo(24.0, 19.0))
        assertEquals(null, l.up(30.0))
    }
}

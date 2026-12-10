package com.hustlecorex.workout

import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.LoadMode
import com.hustlecorex.workout.domain.LoggedExercise
import com.hustlecorex.workout.domain.LoggedSet
import com.hustlecorex.workout.domain.PRKind
import com.hustlecorex.workout.domain.PhaseKey
import com.hustlecorex.workout.domain.PrevSet
import com.hustlecorex.workout.domain.Tone
import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.HOME_DAYS
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.deloadDays
import com.hustlecorex.workout.domain.detectPRs
import com.hustlecorex.workout.domain.epley
import com.hustlecorex.workout.domain.getActivePhase
import com.hustlecorex.workout.domain.guard
import com.hustlecorex.workout.domain.increment
import com.hustlecorex.workout.domain.jsRound
import com.hustlecorex.workout.domain.logExercises
import com.hustlecorex.workout.domain.loggedMode
import com.hustlecorex.workout.domain.norm
import com.hustlecorex.workout.domain.parseRepTarget
import com.hustlecorex.workout.domain.predictReps
import com.hustlecorex.workout.domain.buildLastUsedMap
import com.hustlecorex.workout.domain.suggestExercise
import com.hustlecorex.workout.domain.suggestSet
import com.hustlecorex.workout.domain.weekStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * These cover the branches where a WRONG ANSWER LOOKS LIKE A RIGHT ONE.
 *
 * A crash gets noticed. A suggestion of 12 reps at 42.5kg when the rule says
 * 12 at 40 does not - it is a plausible number, it renders in the same place
 * in the same colour, and the only way to catch it is to state the expected
 * value somewhere a machine can check. That is the whole reason this file
 * exists, and why it tests arithmetic rather than plumbing.
 */
class ProgressionTest {

    // ─── Rounding ─────────────────────────────────────────────────────────

    @Test
    fun `jsRound is floor of x plus a half, not half-away-from-zero`() {
        // The deload multiplier depends on this exactly: 3 * 0.55 = 1.65 and
        // 4 * 0.55 = 2.2 both have to land on 2.
        assertEquals(2L, jsRound(1.65))
        assertEquals(2L, jsRound(2.2))
        assertEquals(3L, jsRound(2.5))
        // Banker's rounding would give 2 here. JS gives 3, and so must this.
        assertEquals(4L, jsRound(3.5))
    }

    @Test
    fun `epley returns zero for bodyweight so it can never mint a 1RM`() {
        assertEquals(0.0, epley(0.0, 10), 0.0001)
        assertEquals(0.0, epley(-5.0, 10), 0.0001)
        // 40 * (1 + 8/30) = 50.666..., rounded to one decimal
        assertEquals(50.7, epley(40.0, 8), 0.0001)
    }

    @Test
    fun `norm strips everything that is not alphanumeric`() {
        assertEquals("weightedpullup", norm("Weighted Pull-Up"))
        assertEquals("ringsevo", norm("Rings EVO"))
        assertEquals("", norm(null))
    }

    // ─── Increment table ──────────────────────────────────────────────────

    @Test
    fun `increment matches whole normalised names, never substrings, in whole kilos`() {
        assertEquals(5.0, increment("Back Squat"), 0.0001)
        // The trap: a substring matcher would see "squat" inside
        // "bulgariansplitsquat" and hand a dumbbell lift a 5 kg jump.
        assertEquals(1.0, increment("Bulgarian Split Squat"), 0.0001)
        // v12: the belt and the dumbbells move the smallest real step, 1 kg.
        assertEquals(1.0, increment("Weighted Dip"), 0.0001)
        assertEquals(1.0, increment("Weighted Pull-Up"), 0.0001)
        assertEquals(1.0, increment("Lateral Raise"), 0.0001)
        assertEquals(2.0, increment("Leg Extension"), 0.0001)
        // Unknown lift: the smallest plate.
        assertEquals(1.0, increment("Zercher Carry"), 0.0001)
        // Nothing in the table is a fraction of a kilo. 2.5 and 1.25 were the
        // old rule's steps and they cannot be loaded with 1 kg plates.
        listOf("Back Squat", "Muscle-Up", "Overhead Press", "Ring Curl").forEach {
            assertEquals(it, 0.0, increment(it) % 1.0, 0.0001)
        }
    }

    // ─── parseRepTarget ───────────────────────────────────────────────────

    @Test
    fun `parseRepTarget tests duration before failure`() {
        // "10-15 min" contains digits AND the word min. If the max/failure
        // test ran first this would still be fine, but a target like
        // "max 5 min" would parse as an open range and start progressing a
        // warm-up. Order is the guarantee.
        assertNull(parseRepTarget("10-15 min"))
        assertNull(parseRepTarget("5 min"))
        assertNull(parseRepTarget("Full routine"))
        assertNull(parseRepTarget(""))
        assertNull(parseRepTarget(null))
    }

    @Test
    fun `parseRepTarget opens the range for Max and Failure`() {
        val max = parseRepTarget("Max")
        assertNotNull(max)
        assertTrue(max!!.open)
        assertEquals(1, max.min)
        assertTrue(max.max.isInfinite())

        assertTrue(parseRepTarget("Failure")!!.open)
    }

    @Test
    fun `parseRepTarget reads a plain range`() {
        val r = parseRepTarget("8-12")!!
        assertEquals(8, r.min)
        assertEquals(12.0, r.max, 0.0001)
        assertTrue(!r.open)

        // A single number is a range of itself, which is what a timed hold
        // target like "30" or "45" relies on.
        val single = parseRepTarget("30")!!
        assertEquals(30, single.min)
        assertEquals(30.0, single.max, 0.0001)
    }

    // ─── guard ────────────────────────────────────────────────────────────

    @Test
    fun `guard caps the weight jump but never the rep jump`() {
        val prev = PrevSet(reps = 22, weight = 40.0)
        // A model or a fat finger asking for 80kg off a 40kg base.
        val huge = com.hustlecorex.workout.domain.Suggestion(
            reps = 12, weight = 80.0, reason = "x", tone = Tone.UP,
        )
        val g = guard("Back Squat", prev, huge)
        // cap = max(2 * 5, 40 * 0.10) = 10. So 40 + 10.
        assertEquals(50.0, g.weight, 0.0001)
        // The rep drop from 22 to 12 is a legitimate double-progression reset
        // and must survive untouched. Capping it was a real bug.
        assertEquals(12, g.reps)
    }

    @Test
    fun `guard uses the percentage cap once the bar is heavy enough`() {
        val prev = PrevSet(reps = 5, weight = 100.0)
        val s = com.hustlecorex.workout.domain.Suggestion(
            reps = 5, weight = 200.0, reason = "x", tone = Tone.UP,
        )
        // cap = max(10, 10) = 10 once 10% of the base matches two increments.
        assertEquals(110.0, guard("Back Squat", prev, s).weight, 0.0001)
    }

    @Test
    fun `guard lands every load on the quarter kilo`() {
        val prev = PrevSet(reps = 8, weight = 40.0)
        val s = com.hustlecorex.workout.domain.Suggestion(
            reps = 8, weight = 42.5, reason = "x", tone = Tone.UP,
        )
        // v25: a 2.5 kg plate is a real load, so 42.5 stays 42.5 (it used to round to 43).
        assertEquals(42.5, guard("Weighted Dip", prev, s).weight, 0.0001)
        // Anything between plates snaps half up to the nearest quarter.
        assertEquals(42.5, guard("Weighted Dip", prev, s.copy(weight = 42.6)).weight, 0.0001)
        assertEquals(43.0, guard("Weighted Dip", prev, s.copy(weight = 42.9)).weight, 0.0001)
    }

    // ─── suggestSet, branch by branch ─────────────────────────────────────

    @Test
    fun `first ever set sets a baseline and never a load`() {
        val s = suggestSet("Back Squat", "3-6", weighted = true, prev = null)
        assertEquals(0.0, s.weight, 0.0001)
        assertEquals(3, s.reps)
        assertEquals(Tone.HOLD, s.tone)
    }

    @Test
    fun `timed short-circuits before the target is ever parsed`() {
        // Target "30" would parse as a rep range. A timed hold must take the
        // seconds path regardless, or a dead hang starts getting rep advice.
        // v12: holds grow 3 s a session past 30 s, never 5.
        val s = suggestSet("Dead Hang", "30", timed = true, prev = PrevSet(45, 0.0))
        assertEquals(48, s.reps)
        assertEquals(Tone.UP, s.tone)

        // RPE 9 still had one left, so the hold still grows. Only 10 repeats.
        val nine = suggestSet("Dead Hang", "30", timed = true, prev = PrevSet(45, 0.0, rpe = 9))
        assertEquals(48, nine.reps)
        val allOut = suggestSet("Dead Hang", "30", timed = true, prev = PrevSet(45, 0.0, rpe = 10))
        assertEquals(45, allOut.reps)
        assertEquals(Tone.HOLD, allOut.tone)
    }

    @Test
    fun `RPE is read as reps in reserve, and no RPE is read at the plan's effort`() {
        // v32: three sets, the last a rep-out. RPE says how far from failure a set stopped.
        fun ringRow(vararg rpe: Int?) = suggestExercise(
            "Ring Row", "8-12", 3,
            history = listOf(rpe.map { PrevSet(10, 0.0, rpe = it) }),
        )
        // Unrated: read as stopped at the plan's effort. Every set one rep more than last time.
        assertEquals(listOf(11, 11, 11), ringRow(null, null, null).map { it.reps })
        // 1 in reserve everywhere: the early sets move up to 11, the rep-out goes for 12.
        assertEquals(listOf(11, 11, 12), ringRow(9, 9, 9).map { it.reps })
        // 2 in reserve everywhere at 10 of 8-12: 12 at the plan's effort is the top. The vest goes on.
        assertEquals(LoadMode.WEIGHTED, ringRow(8, 8, 8)[0].mode)
        // Failure on every set: still one rep more next time, the rep-out has to beat it.
        val allOut = ringRow(10, 10, 10)
        assertEquals(11, allOut[0].reps)
        assertTrue(allOut.last().repOut)
        assertEquals(11, allOut.last().reps)
    }

    @Test
    fun `top of the range adds the lift's own jump and predicts the reps at the new load`() {
        // 12 of 12 at 40 kg. Back Squat moves 5 kg at a time.
        val s = suggestSet(
            "Back Squat", "8-12", weighted = true,
            prev = PrevSet(reps = 12, weight = 40.0),
        )
        // v32: one plate pair (2 x 1 kg at home), the reps from the curve: 10 at 42.
        assertEquals(42.0, s.weight, 0.0001)
        assertEquals(10, s.reps)
        assertEquals(Tone.UP, s.tone)
    }

    @Test
    fun `a load jump on loaded calisthenics counts the body under it`() {
        // 6 of 6 at +30 kg. A 2 kg jump on 110 kg moving is under 2%, worth
        // half a rep. Ignoring the body would predict losing two.
        val s = suggestExercise(
            "Weighted Pull-Up", "5-6", sets = 3, weighted = true,
            history = listOf(listOf(PrevSet(6, 30.0), PrevSet(6, 30.0), PrevSet(6, 30.0))),
        )
        // The belt moves one plate (1 kg at home). 1 kg on 110 kg moving costs
        // under a third of a rep, so the reps hold at 6.
        s.forEach {
            assertEquals(31.0, it.weight, 0.0001)
            assertEquals(6, it.reps)
        }
        assertEquals(5, predictReps("Weighted Pull-Up", 6, 30.0, 32.0))
        assertEquals(3, predictReps("Back Squat", 6, 80.0, 85.0))
    }

    @Test
    fun `every suggested load is on the quarter kilo grid`() {
        val cases = listOf(
            Triple("Lateral Raise", "12-20", listOf(PrevSet(20, 6.0))),
            Triple("Bicep Curl", "8-12", listOf(PrevSet(12, 17.5))),
            Triple("Romanian Deadlift", "8-12", listOf(PrevSet(6, 67.0))),
            Triple("Weighted Dip", "5-6", listOf(PrevSet(6, 31.0))),
        )
        cases.forEach { (name, target, sets) ->
            suggestExercise(name, target, 3, weighted = true, history = listOf(sets, sets)).forEach {
                assertEquals("$name ${it.weight}", 0.0, (it.weight * 4) % 1.0, 0.0001)
            }
        }
    }

    @Test
    fun `later sets a rep under the top still earn the load, further under does not`() {
        val earned = suggestExercise(
            "Weighted Dip", "5-6", 3, weighted = true,
            history = listOf(listOf(PrevSet(6, 30.0), PrevSet(6, 30.0), PrevSet(5, 30.0))),
        )
        assertEquals(31.0, earned[0].weight, 0.0001)

        val notYet = suggestExercise(
            "Weighted Dip", "5-6", 3, weighted = true,
            history = listOf(listOf(PrevSet(6, 30.0), PrevSet(6, 30.0), PrevSet(3, 30.0))),
        )
        notYet.forEach { assertEquals(30.0, it.weight, 0.0001) }
        // The early sets hold what he did, the rep-out has to beat the 3.
        assertEquals(6, notYet[0].reps)
        assertEquals(4, notYet[2].reps)
        assertTrue(notYet[2].repOut)
    }

    @Test
    fun `every set shares one working load even when last time mixed loads`() {
        val s = suggestExercise(
            "Romanian Deadlift", "8-12", 3, weighted = true,
            history = listOf(listOf(PrevSet(12, 40.0), PrevSet(9, 40.0), PrevSet(8, 35.0))),
            kind = ExerciseKind.MAIN,
        )
        // 12 then 9 at 40 is still climbing: the early sets keep the 12, the rep-out beats the 9.
        s.forEach { assertEquals(40.0, it.weight, 0.0001) }
        assertEquals(12, s[0].reps)
        assertEquals(12, s[1].reps)
        assertEquals(10, s[2].reps)
    }

    @Test
    fun `three sessions at one load with no rep gain is a stall and comes off a step`() {
        val s = suggestExercise(
            "Romanian Deadlift", "8-12", 3, weighted = true,
            history = listOf(
                listOf(PrevSet(8, 40.0), PrevSet(8, 40.0)),
                listOf(PrevSet(9, 40.0), PrevSet(9, 40.0)),
                listOf(PrevSet(8, 40.0), PrevSet(8, 40.0)),
            ),
        )
        // v32: one plate pair down (2 kg at home), with the reps 38 kg really leaves.
        s.forEach {
            assertEquals(38.0, it.weight, 0.0001)
            assertTrue(it.reps >= 9)
            assertEquals(Tone.DOWN, it.tone)
        }
    }

    @Test
    fun `a first set already at the top is never called a stall`() {
        val same = listOf(PrevSet(6, 30.0), PrevSet(6, 30.0), PrevSet(3, 30.0))
        val s = suggestExercise(
            "Weighted Dip", "3-6", 3, weighted = true,
            history = listOf(same, same, same),
            kind = ExerciseKind.MAIN,
        )
        s.forEach { assertEquals(30.0, it.weight, 0.0001) }
    }

    @Test
    fun `an easy session at a light load earns the jump before the top`() {
        val s = suggestExercise(
            "Back Squat", "3-6", 3, weighted = true,
            history = listOf(listOf(PrevSet(4, 80.0, rpe = 7), PrevSet(4, 80.0, rpe = 7), PrevSet(4, 80.0, rpe = 6))),
        )
        // RPE 6-7 is 3-4 in reserve: three plate pairs, inside 10%.
        assertEquals(86.0, s[0].weight, 0.0001)
        assertTrue(s[0].reps in 3..6)
        assertEquals(Tone.UP, s[0].tone)
    }

    @Test
    fun `one short session holds the load`() {
        val s = suggestExercise(
            "Back Squat", "3-6", 3, weighted = true,
            history = listOf(listOf(PrevSet(2, 90.0), PrevSet(2, 90.0))),
        )
        s.forEach {
            assertEquals(90.0, it.weight, 0.0001)
            assertEquals(3, it.reps)
            assertEquals(Tone.HOLD, it.tone)
        }
    }

    @Test
    fun `a light load still comes off a whole kilo when 10 percent rounds back`() {
        // 5 kg x 0.9 = 4.5, which rounds half up straight back to 5.
        val s = suggestExercise(
            "Lateral Raise", "12-20", 3, weighted = true,
            history = listOf(listOf(PrevSet(10, 5.0)), listOf(PrevSet(11, 5.0))),
        )
        assertEquals(4.0, s[0].weight, 0.0001)
        // v32: not the range bottom: what 4 kg really leaves, so the sets stay hard.
        assertEquals(20, s[0].reps)
    }

    @Test
    fun `kilos typed into the reps box never drive a suggestion`() {
        // Real log: "Squat 80 reps at 0 kg", which was 80 kg on the bar.
        val s = suggestExercise("Squat", "8-15", 3, weighted = false, history = listOf(listOf(PrevSet(80, 0.0))))
        s.forEach {
            assertEquals(8, it.reps)
            assertTrue(it.reason, it.reason.startsWith("Last log looked off"))
        }
        // A real high-rep dip against an old 8-12 target is not a typo.
        val dip = suggestExercise("Ring Dip", "8-12", 3, history = listOf(listOf(PrevSet(36, 0.0))))
        assertEquals(12, dip[0].reps)
        // And the guard never touches a hold, which legitimately stores 115 seconds.
        // A plank past its 60 s ceiling holds there: longer adds little.
        val hold = suggestExercise("Plank", "60", 1, timed = true, history = listOf(listOf(PrevSet(115, 0.0))))
        assertEquals(60, hold[0].reps)
    }

    @Test
    fun `a plan-weighted lift with no load last time falls through to bodyweight`() {
        // This is the branch that gets written as `if (weighted)` by mistake.
        // A dip programmed as weighted but done bodyweight must get rep advice,
        // not a suggestion to add 1.25kg to nothing.
        val s = suggestSet(
            "Ring Dip", "8-12", weighted = true,
            prev = PrevSet(reps = 9, weight = 0.0),
        )
        assertEquals(0.0, s.weight, 0.0001)
        assertEquals(10, s.reps)
    }

    @Test
    fun `a load that never reached the range is fit to it from the 1RM`() {
        val s = suggestSet(
            "Back Squat", "8-12", weighted = true,
            prev = PrevSet(reps = 6, weight = 40.0),
            prev2 = PrevSet(reps = 5, weight = 40.0),
        )
        // 6 reps at 40 never reached 8-12: the heaviest plate pair that leaves 9 is 36.
        assertEquals(36.0, s.weight, 0.0001)
        assertTrue(s.reps >= 9)
        assertEquals(Tone.DOWN, s.tone)
    }

    @Test
    fun `an open target beats last week rather than chasing a range`() {
        val s = suggestSet("Hanging Leg Raise", "Max", prev = PrevSet(14, 0.0))
        assertEquals(15, s.reps)
        val easy = suggestSet("Hanging Leg Raise", "Max", prev = PrevSet(14, 0.0, rpe = 7))
        assertEquals(16, easy.reps)
    }

    @Test
    fun `an unparseable target just repeats what was done`() {
        val s = suggestSet("Rings EVO", "Full routine", prev = PrevSet(1, 0.0))
        assertEquals(1, s.reps)
        assertEquals(Tone.HOLD, s.tone)
    }

    // ─── The program ──────────────────────────────────────────────────────

    @Test
    fun `the build week has the days and the shape it is supposed to`() {
        assertEquals(7, BUILD_DAYS.size)
        assertTrue(BUILD_DAYS[DayKey.TUESDAY]!!.isRest)
        assertTrue(BUILD_DAYS[DayKey.SUNDAY]!!.isRest)
        // v21: the gym week, upper and lower in turn.
        assertEquals("Upper A", BUILD_DAYS[DayKey.WEDNESDAY]!!.title)
        assertEquals("Lower A", BUILD_DAYS[DayKey.THURSDAY]!!.title)
        assertEquals("Upper B", BUILD_DAYS[DayKey.FRIDAY]!!.title)
        assertEquals("Lower B", BUILD_DAYS[DayKey.SATURDAY]!!.title)
        assertEquals("Upper C", BUILD_DAYS[DayKey.MONDAY]!!.title)
        assertEquals(15, BUILD_DAYS[DayKey.WEDNESDAY]!!.exercises.size) // v39: + three forearm lifts
        // v22: Thursday lost its two skills, Sunday its HSPU.
        // v31: the three neck days (Mon, Thu, Sat) end with the dumbbell shrug.
        // v33: every lifting day has one more row, the mobility primer after the warm-up.
        assertEquals(10, BUILD_DAYS[DayKey.THURSDAY]!!.exercises.size) // v38: + handstand
        assertEquals(11, BUILD_DAYS[DayKey.FRIDAY]!!.exercises.size) // v37: + cable rear delt fly
        assertEquals(14, BUILD_DAYS[DayKey.SATURDAY]!!.exercises.size) // v36: + Bayesian curl, v38: + handstand
        assertEquals(15, BUILD_DAYS[DayKey.MONDAY]!!.exercises.size) // v39: + three forearm lifts
        // v26: supersets at the gym, his call. The home twins stay straight sets.
        assertTrue(BUILD_DAYS.values.any { d -> d.exercises.any { it.ssGroup != null } })
        assertTrue(HOME_DAYS.values.all { d -> d.exercises.all { it.ssGroup == null } })
    }

    @Test
    fun `deload cuts sets to 55 percent and leaves the protected lifts alone`() {
        val d = deloadDays(BUILD_DAYS)
        val thursday = d[DayKey.THURSDAY]!!
        val squat = thursday.exercises.first { it.name == "Hack Squat" }
        assertEquals(2, squat.sets)   // 4 -> 2
        assertEquals("3+", squat.rir)
        val calf = thursday.exercises.first { it.name == "Standing Calf Raise" }
        assertEquals(2, calf.sets)    // 4 -> 2
        // The handstand block and the warm up run in full. The levers are cut like any other load.
        assertEquals(3, d[DayKey.MONDAY]!!.exercises.first { it.name == "Chest-to-Wall Handstand" }.sets)
        assertEquals(5, d[DayKey.FRIDAY]!!.exercises.first { it.name == "Chest-to-Wall Handstand" }.sets)
        assertEquals(3, d[DayKey.WEDNESDAY]!!.exercises.first { it.name == "Chest-to-Wall Handstand" }.sets)
        assertEquals(2, d[DayKey.MONDAY]!!.exercises.first { it.name == "German Hang" }.sets)
        assertEquals(2, d[DayKey.WEDNESDAY]!!.exercises.first { it.name == "Tuck Front Lever" }.sets)
        // The home twins deload the same way.
        val home = deloadDays(HOME_DAYS)
        assertEquals(5, home[DayKey.FRIDAY]!!.exercises.first { it.name == "Chest-to-Wall Handstand" }.sets)
        assertEquals(2, home[DayKey.THURSDAY]!!.exercises.first { it.name == "Cyclist Squat" }.sets)
        // A rest day keeps its focus verbatim.
        assertEquals(
            BUILD_DAYS[DayKey.TUESDAY]!!.focus,
            d[DayKey.TUESDAY]!!.focus,
        )
    }

    @Test
    fun `weekStart snaps back to Monday midnight local`() {
        val cal = Calendar.getInstance()
        // A Thursday at 15:42.
        cal.set(2026, Calendar.SEPTEMBER, 10, 15, 42, 30)
        val snapped = Calendar.getInstance().apply { timeInMillis = weekStart(cal.timeInMillis) }
        assertEquals(Calendar.MONDAY, snapped.get(Calendar.DAY_OF_WEEK))
        assertEquals(0, snapped.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, snapped.get(Calendar.MINUTE))
        assertEquals(7, snapped.get(Calendar.DAY_OF_MONTH))

        // A Sunday must go BACK six days, not forward one. This is the
        // off-by-one that a naive getDay() - 1 gets wrong every week.
        cal.set(2026, Calendar.SEPTEMBER, 13, 9, 0, 0)
        val fromSunday = Calendar.getInstance().apply { timeInMillis = weekStart(cal.timeInMillis) }
        assertEquals(Calendar.MONDAY, fromSunday.get(Calendar.DAY_OF_WEEK))
        assertEquals(7, fromSunday.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun `the phase clock runs build for five weeks then one deload`() {
        val start = weekStart(System.currentTimeMillis())
        val program = buildDefaultProgram(start)
        val week = 604_800_000L

        for (w in 0..4) {
            val info = getActivePhase(program, start + week * w + 1000)
            assertEquals("week ${w + 1}", PhaseKey.BUILD, info.phase)
            assertEquals(w + 1, info.weekInPhase)
            assertEquals(5, info.totalInPhase)
            assertEquals(1, info.cycleNumber)
        }
        val deload = getActivePhase(program, start + week * 5 + 1000)
        assertEquals(PhaseKey.DELOAD, deload.phase)
        assertEquals(1, deload.weekInPhase)
        assertEquals(6, deload.weekInCycle)

        // Week seven starts cycle two back on build.
        val next = getActivePhase(program, start + week * 6 + 1000)
        assertEquals(PhaseKey.BUILD, next.phase)
        assertEquals(2, next.cycleNumber)
        assertEquals(1, next.weekInPhase)
    }

    @Test
    fun `a date before the cycle start clamps to week one instead of going negative`() {
        val start = weekStart(System.currentTimeMillis())
        val program = buildDefaultProgram(start)
        val info = getActivePhase(program, start - 604_800_000L * 3)
        assertEquals(PhaseKey.BUILD, info.phase)
        assertEquals(1, info.weekInPhase)
        assertEquals(1, info.cycleNumber)
    }

    @Test
    fun `pinning a phase does not restart the cycle clock`() {
        val start = weekStart(System.currentTimeMillis())
        val program = buildDefaultProgram(start).copy(phaseOverride = PhaseKey.DELOAD)
        val info = getActivePhase(program, start + 604_800_000L * 3 + 1000)
        assertEquals(PhaseKey.DELOAD, info.phase)
        assertTrue(info.isOverride)
        // Four real weeks have elapsed and that stays true regardless of the pin.
        assertEquals(4, info.weekInCycle)
    }

    // ─── History classification ───────────────────────────────────────────

    @Test
    fun `load mode is read off the weight and never off the flag`() {
        // The flag says weighted. Nothing was actually loaded. This row must
        // file as bodyweight, or "last time" quotes a load never lifted.
        val lying = LoggedExercise(
            name = "Ring Dip", weighted = true,
            sets = listOf(LoggedSet(reps = 8, weight = 0.0)),
        )
        assertEquals(LoadMode.BODYWEIGHT, loggedMode(lying))

        val loaded = LoggedExercise(
            name = "Ring Dip", weighted = false,
            sets = listOf(LoggedSet(reps = 8, weight = 10.0)),
        )
        assertEquals(LoadMode.WEIGHTED, loggedMode(loaded))

        assertEquals(LoadMode.BODYWEIGHT, loggedMode(LoggedExercise(name = "Dip")))
    }

    @Test
    fun `a mixed pull-up row splits into weighted and bodyweight on read`() {
        val log = ActivityLog(
            id = "s1", date = "2026-09-01", createdAt = 1L, workoutName = "Full Body",
            duration = 40,
            exercises = listOf(
                LoggedExercise(
                    name = "Pull-Up",
                    sets = listOf(
                        LoggedSet(reps = 5, weight = 10.0),
                        LoggedSet(reps = 12, weight = 0.0),
                    ),
                ),
            ),
        )
        val out = logExercises(log)
        assertEquals(2, out.size)
        assertEquals("Weighted Pull-Up", out[0].name)
        assertEquals(1, out[0].sets.size)
        assertEquals("Pull-Up", out[1].name)
        assertEquals(12, out[1].sets[0].reps)
    }

    @Test
    fun `a session saved three times on one date is one session in the history`() {
        // The finish race wrote Sep 12 three times. Read as three sessions it
        // would look like two weeks with no progress and trigger a stall.
        fun sat(id: String, date: String, created: Long, reps: Int) = ActivityLog(
            id = id, date = date, createdAt = created, workoutName = "Full Body",
            dayKey = "saturday", duration = 40,
            exercises = listOf(LoggedExercise("Pull-Up", sets = listOf(LoggedSet(reps = reps, weight = 0.0)))),
        )
        val logs = listOf(
            sat("a", "2026-08-29", 100L, 14),
            sat("b", "2026-09-05", 200L, 15),
            sat("c1", "2026-09-12", 300L, 12),
            sat("c2", "2026-09-12", 301L, 12),
            sat("c3", "2026-09-12", 900L, 12),
        )
        val rec = buildLastUsedMap(logs, DayKey.SATURDAY)["pullup|bodyweight"]!!
        assertEquals(3, rec.sessions.size)
        assertEquals(listOf(12, 15, 14), rec.sessions.map { it.first().reps })
    }

    // ─── Personal records ─────────────────────────────────────────────────

    private fun log(id: String, date: String, ex: List<LoggedExercise>) =
        ActivityLog(
            id = id, date = date, createdAt = date.replace("-", "").toLong(),
            workoutName = "Session", duration = 45, exercises = ex,
        )

    @Test
    fun `several sets breaking the same record in one session produce one entry`() {
        val logs = listOf(
            log("a", "2026-09-01", listOf(
                LoggedExercise("Back Squat", sets = listOf(
                    LoggedSet(reps = 5, weight = 100.0),
                    LoggedSet(reps = 5, weight = 105.0),
                    LoggedSet(reps = 5, weight = 110.0),
                )),
            )),
        )
        val prs = detectPRs(logs)
        val weights = prs.filter { it.kind == PRKind.MAX_WEIGHT }
        assertEquals(1, weights.size)
        assertEquals(110.0, weights[0].value, 0.0001)
        // Nothing preceded it, so it reads as a debut rather than a beat.
        assertNull(weights[0].previousValue)
    }

    @Test
    fun `records come back newest first`() {
        val logs = listOf(
            log("a", "2026-09-01", listOf(
                LoggedExercise("Back Squat", sets = listOf(LoggedSet(reps = 5, weight = 100.0))),
            )),
            log("b", "2026-09-08", listOf(
                LoggedExercise("Back Squat", sets = listOf(LoggedSet(reps = 5, weight = 110.0))),
            )),
        )
        val prs = detectPRs(logs)
        assertTrue(prs.isNotEmpty())
        assertEquals("2026-09-08", prs.first().date)
        val heaviest = prs.first { it.kind == PRKind.MAX_WEIGHT }
        assertEquals(110.0, heaviest.value, 0.0001)
        assertEquals(100.0, heaviest.previousValue!!, 0.0001)
    }

    @Test
    fun `bodyweight work never mints a one rep max`() {
        val logs = listOf(
            log("a", "2026-09-01", listOf(
                LoggedExercise("Pull-Up", sets = listOf(LoggedSet(reps = 15, weight = 0.0))),
            )),
        )
        val prs = detectPRs(logs)
        assertTrue(prs.none { it.kind == PRKind.EST_1RM })
        assertTrue(prs.any { it.kind == PRKind.MAX_REPS })
    }

    @Test
    fun `warm ups and the ring routine are never records`() {
        val logs = listOf(
            log("a", "2026-09-01", listOf(
                LoggedExercise("Quick Warm Up", sets = listOf(LoggedSet(reps = 300, weight = 0.0))),
                LoggedExercise("Rings EVO", sets = listOf(LoggedSet(reps = 1, weight = 0.0))),
            )),
        )
        assertTrue(detectPRs(logs).isEmpty())
    }
}

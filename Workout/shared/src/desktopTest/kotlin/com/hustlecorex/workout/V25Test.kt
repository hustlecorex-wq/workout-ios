package com.hustlecorex.workout

import com.hustlecorex.workout.data.db.Converters
import com.hustlecorex.workout.domain.ActiveSession
import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.Cue
import com.hustlecorex.workout.domain.Equipment
import com.hustlecorex.workout.domain.Venue
import com.hustlecorex.workout.domain.CueSynth
import com.hustlecorex.workout.domain.CueTracker
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.HOME_DAYS
import com.hustlecorex.workout.domain.LoadMode
import com.hustlecorex.workout.domain.LoggedExercise
import com.hustlecorex.workout.domain.LoggedSet
import com.hustlecorex.workout.domain.PROGRAM_VERSION
import com.hustlecorex.workout.domain.PhaseKey
import com.hustlecorex.workout.domain.PrevSet
import com.hustlecorex.workout.domain.RepRange
import com.hustlecorex.workout.domain.SessionExercise
import com.hustlecorex.workout.domain.SetEntry
import com.hustlecorex.workout.domain.Suggestion
import com.hustlecorex.workout.domain.Tone
import com.hustlecorex.workout.domain.adjustForBand
import com.hustlecorex.workout.domain.aliasExerciseName
import com.hustlecorex.workout.domain.bandAdvice
import com.hustlecorex.workout.domain.bandLabel
import com.hustlecorex.workout.domain.bandWire
import com.hustlecorex.workout.domain.blockCue
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.canUseBand
import com.hustlecorex.workout.domain.holdReachedTarget
import com.hustlecorex.workout.domain.holdTargetAfter
import com.hustlecorex.workout.domain.commonBand
import com.hustlecorex.workout.domain.finishSession
import com.hustlecorex.workout.domain.implementOf
import com.hustlecorex.workout.domain.Implement
import com.hustlecorex.workout.domain.ladderFor
import com.hustlecorex.workout.domain.logExercises
import com.hustlecorex.workout.domain.norm
import com.hustlecorex.workout.domain.normalizeProgram
import com.hustlecorex.workout.domain.parseBand
import com.hustlecorex.workout.domain.prepareCue
import com.hustlecorex.workout.domain.prescribeLadder
import com.hustlecorex.workout.domain.roundToPlate
import com.hustlecorex.workout.domain.roundWhole
import com.hustlecorex.workout.domain.secondsLeft
import com.hustlecorex.workout.domain.suggestExercise
import com.hustlecorex.workout.domain.swapOf
import com.hustlecorex.workout.domain.swapTarget
import com.hustlecorex.workout.domain.SUGGESTION_RULE_VERSION
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v25 (2026-10-31): the muscle-up on the bar, a dumbbell Romanian deadlift, a
 * lying leg curl, decimal kilos, assistance bands and the timer cues.
 */
class V25Test {

    private val allPlanned get() = (BUILD_DAYS.values + HOME_DAYS.values).flatMap { it.exercises }.map { it.name }

    // ─── The plan ─────────────────────────────────────────────────────────

    @Test
    fun `the plan has the normal muscle-up, the dumbbell RDL and the lying leg curl`() {
        val sat = BUILD_DAYS.getValue(DayKey.SATURDAY).exercises.map { it.name }
        val thu = BUILD_DAYS.getValue(DayKey.THURSDAY).exercises.map { it.name }
        assertTrue("Muscle-Up" in sat)
        assertTrue("Dumbbell Romanian Deadlift" in sat)
        // v32 swapped the lying curl for the standing single-leg curl.
        assertTrue("Standing Single-Leg Curl" in sat)
        assertTrue("Standing Single-Leg Curl" in thu)
        assertFalse("Ring Muscle-Up" in allPlanned)
        assertFalse("Seated Leg Curl" in allPlanned)
        assertFalse("Romanian Deadlift" in allPlanned)
        assertTrue(PROGRAM_VERSION >= 25)
        assertTrue(SUGGESTION_RULE_VERSION >= 20)
    }

    @Test
    fun `the dumbbell RDL is a dumbbell lift and the muscle-up ladder has no ring in it`() {
        assertEquals(Implement.DUMBBELL, implementOf("Dumbbell Romanian Deadlift"))
        val ladder = ladderFor("Muscle-Up")!!
        assertEquals(listOf("Muscle-Up Negative", "Jumping Muscle-Up", "Muscle-Up", "Strict Muscle-Up"), ladder.levels.map { it.name })
        ladder.levels.forEach { assertFalse(it.cue, it.cue.contains("ring", ignoreCase = true)) }
    }

    @Test
    fun `the seated curl is the stand-in for the standing one, and back`() {
        assertEquals("Seated Leg Curl", swapOf("Standing Single-Leg Curl")!!.name)
        assertEquals("Seated Leg Curl", swapTarget("Standing Single-Leg Curl", null))
        assertEquals("Standing Single-Leg Curl", swapTarget("Seated Leg Curl", "Standing Single-Leg Curl"))
    }

    @Test
    fun `old ring muscle-up history reads as the muscle-up`() {
        assertEquals("Muscle-Up", aliasExerciseName("Ring Muscle-Up"))
        assertEquals("Muscle-Up Negative", aliasExerciseName("Ring Muscle-Up Negative"))
        assertEquals("Jumping Muscle-Up", aliasExerciseName("Jumping Ring Muscle-Up"))
        assertEquals("Strict Muscle-Up", aliasExerciseName("Strict Ring Muscle-Up"))
        // The 16 plain "Muscle-Up" sessions already used the right name.
        assertEquals("Muscle-Up", aliasExerciseName("Muscle-Up"))
        // The barbell RDL is a different lift: not folded into the dumbbell one.
        assertEquals("Romanian Deadlift", aliasExerciseName("Romanian Deadlift"))
        val log = ActivityLog(
            id = "a", date = "2026-10-01", createdAt = 1, workoutName = "x", duration = 30,
            exercises = listOf(LoggedExercise(name = "Ring Muscle-Up", sets = listOf(LoggedSet(3, 0.0)))),
        )
        assertEquals("Muscle-Up", logExercises(log).single().name)
    }

    @Test
    fun `a stored program from v24 keeps his dragged order and notes under the new names`() {
        val old = buildDefaultProgram(0L).copy(
            version = 24,
            exerciseOrder = mapOf("lowerb" to listOf("ringmuscleup", "romaniandeadlift", "seatedlegcurl", "standingcalfraise")),
            exerciseNotes = mapOf("ringmuscleup" to "grip wide", "backsquat" to "belt"),
        )
        val up = normalizeProgram(old)
        assertEquals(PROGRAM_VERSION, up.version)
        // v31 appends the shrugs to a saved Lower B order.
        assertEquals(listOf("muscleup", "dumbbellromaniandeadlift", "standingsinglelegcurl", "standingcalfraise", "dumbbellshrug"), up.exerciseOrder.getValue("lowerb"))
        assertEquals("grip wide", up.exerciseNotes["muscleup"])
        assertEquals("belt", up.exerciseNotes["backsquat"])
        assertNull(up.exerciseNotes["ringmuscleup"])
    }

    // ─── Decimal kilos ────────────────────────────────────────────────────

    @Test
    fun `a load keeps its quarter kilo`() {
        assertEquals(22.5, roundToPlate(22.5), 0.0)
        assertEquals(2.5, roundToPlate(2.5), 0.0)
        assertEquals(1.25, roundToPlate(1.25), 0.0)
        assertEquals(0.5, roundToPlate(0.5), 0.0)
        assertEquals(22.5, roundToPlate(22.6), 0.0)
        assertEquals(23.0, roundToPlate(22.9), 0.0)
        assertEquals(0.0, roundToPlate(-3.0), 0.0)
        assertEquals(0.0, roundToPlate(Double.NaN), 0.0)
        // A machine's stack number is still a whole number.
        assertEquals(8.0, roundWhole(7.6), 0.0)
    }

    @Test
    fun `a deload repeats a 22 and a half kilo load as 22 and a half`() {
        val s = suggestExercise(
            name = "Incline Dumbbell Press", target = "8-12", sets = 3, weighted = true,
            history = listOf(listOf(PrevSet(10, 22.5), PrevSet(10, 22.5), PrevSet(9, 22.5))),
            deload = true,
        )
        s.forEach { assertEquals(22.5, it.weight, 0.0) }
    }

    @Test
    fun `a jump from a half kilo load lands on the half kilo`() {
        // Top of the range on 22.5: the next load is 22.5 plus the step, not a rounded whole.
        // At the gym the rack steps 2 kg: 22.5 + 2 = 24.5, not a rounded 25.
        val s = suggestExercise(
            name = "Incline Dumbbell Press", target = "8-12", sets = 3, weighted = true,
            history = listOf(listOf(PrevSet(12, 22.5), PrevSet(12, 22.5), PrevSet(12, 22.5))),
            equipment = Equipment().at(Venue.GYM),
        )
        assertEquals(24.5, s.first().weight, 0.0)
    }

    // ─── Bands ────────────────────────────────────────────────────────────

    @Test
    fun `a band is thin or thick and a colour, and reads back the same`() {
        assertEquals("thick:red", bandWire(true, "red"))
        assertEquals("thin:black", bandWire(false, "black"))
        val b = parseBand("thick:red")!!
        assertTrue(b.thick)
        assertEquals("red", b.color)
        assertEquals("Thick red band", bandLabel("thick:red"))
        assertEquals("Thin purple band", bandLabel("thin:purple"))
        assertNull(parseBand(null))
        assertNull(parseBand(""))
        assertNull(parseBand("medium:red"))
        assertNull(parseBand("thick:"))
    }

    @Test
    fun `bands go under the assisted lifts, not under a squat or a weighted lift`() {
        listOf("Muscle-Up Negative", "Muscle-Up", "Jumping Muscle-Up", "Strict Muscle-Up", "Pull-Up", "Chin-Up", "Dip", "Ring Dip").forEach {
            assertTrue(it, canUseBand(it))
        }
        listOf("Back Squat", "Weighted Pull-Up", "Lat Pulldown", "Tuck Front Lever").forEach {
            assertFalse(it, canUseBand(it))
        }
    }

    @Test
    fun `the band he used most is the one that counts`() {
        val sets = listOf(PrevSet(3, 0.0, band = "thick:red"), PrevSet(3, 0.0, band = "thick:red"), PrevSet(2, 0.0, band = "thin:black"))
        assertEquals("thick:red", commonBand(sets))
        assertNull(commonBand(listOf(PrevSet(3, 0.0), PrevSet(3, 0.0), PrevSet(2, 0.0, band = "thin:black"))))
        assertNull(commonBand(emptyList()))
    }

    private val range = RepRange(2, 4.0, false)
    private val topOnRed = List(3) { PrevSet(4, 0.0, band = "thick:red") }

    @Test
    fun `the line under the band row says what last time's band means`() {
        assertNull(bandAdvice(null, listOf(PrevSet(3, 0.0)), range))
        assertTrue(bandAdvice(null, topOnRed, range)!!.contains("thick red band"))
        assertTrue(bandAdvice("thick:red", listOf(PrevSet(3, 0.0)), range)!!.startsWith("First time on a band"))
        assertTrue(bandAdvice("thick:red", topOnRed, range)!!.contains("lighter"))
        assertTrue(bandAdvice("thick:red", List(3) { PrevSet(3, 0.0, band = "thick:red") }, range)!!.contains("More reps"))
        assertTrue(bandAdvice("thin:red", topOnRed, range)!!.contains("New band"))
    }

    @Test
    fun `at the top of the range on a band the next step is a lighter band, never a vest`() {
        val vest = listOf(Suggestion(2, 5.0, "Top of range. +1 kg", Tone.UP, mode = LoadMode.WEIGHTED))
        val out = adjustForBand("2-4", listOf(topOnRed), vest).single()
        assertEquals(2, out.reps)
        assertEquals(0.0, out.weight, 0.0)
        assertNull(out.mode)
        assertTrue(out.reason.contains("lighter"))
        // Not at the top, or no band: untouched.
        val keep = listOf(Suggestion(4, 0.0, "x", Tone.HOLD))
        assertEquals(keep, adjustForBand("2-4", listOf(List(3) { PrevSet(3, 0.0, band = "thick:red") }), keep))
        assertEquals(keep, adjustForBand("2-4", listOf(List(3) { PrevSet(4, 0.0) }), keep))
    }

    private fun logOf(date: String, name: String, band: String?, vararg reps: Int) = ActivityLog(
        id = "l$date", date = date, createdAt = date.hashCode().toLong(), workoutName = "Lower B", phase = "build",
        dayKey = "saturday", duration = 60,
        exercises = listOf(LoggedExercise(name = name, sets = reps.map { LoggedSet(reps = it, weight = 0.0, band = band) })),
    )

    @Test
    fun `the muscle-up ladder stays on its level and asks for a lighter band instead of the next level`() {
        val ladder = ladderFor("Muscle-Up")!!
        val bare = prescribeLadder(ladder, "Muscle-Up", "2-4", 4, listOf(logOf("2026-10-20", "Muscle-Up", null, 4, 4, 4, 4)), "2026-10-31", false)
        assertEquals("Strict Muscle-Up", bare.name) // bodyweight at the top: next level
        val banded = prescribeLadder(ladder, "Muscle-Up", "2-4", 4, listOf(logOf("2026-10-20", "Muscle-Up", "thick:red", 4, 4, 4, 4)), "2026-10-31", false)
        assertEquals("Muscle-Up", banded.name)
        assertEquals(listOf(2, 2, 2, 2), banded.reps)
        assertTrue(banded.reason, banded.reason.contains("lighter"))
        assertEquals(Tone.UP, banded.tone)
    }

    @Test
    fun `a band is logged on the bodyweight sets only and survives the round trip`() {
        val session = ActiveSession(
            phase = PhaseKey.BUILD, dayKey = DayKey.SATURDAY, title = "Lower B", startedAt = 0L, date = "2026-10-31",
            exercises = listOf(
                SessionExercise(
                    planId = "p", name = "Muscle-Up", reps = "2-4", kind = ExerciseKind.MAIN, band = "thick:red", canUseBand = true,
                    sets = listOf(
                        SetEntry(reps = 3, done = true, band = "thick:red"),
                        SetEntry(reps = 2, weight = 5.0, done = true, band = "thick:red"),
                    ),
                ),
            ),
        )
        val log = finishSession(session, 60_000L) { "id" }!!
        val all = log.exercises.flatMap { it.sets }
        assertEquals("thick:red", all.first { it.weight == 0.0 }.band)
        assertNull(all.first { it.weight > 0.0 }.band)
        // The stored JSON keeps the band, and a row without one keeps its old shape.
        val back = Converters.let { c -> c.decodeExercises(c.encodeExercises(log.exercises)) }
        assertEquals("thick:red", back.flatMap { it.sets }.first { it.weight == 0.0 }.band)
        val plain = LoggedSet(5, 0.0)
        assertFalse(Converters.encodeExercises(listOf(LoggedExercise("Pull-Up", sets = listOf(plain)))).contains("band"))
    }

    // ─── Timer cues ───────────────────────────────────────────────────────

    @Test
    fun `get ready ticks 3, 2, 1 and goes at zero`() {
        assertEquals(10, com.hustlecorex.workout.domain.PREPARE_SECS)
        val cues = (10 downTo 0).map { prepareCue(it) }
        assertEquals(listOf(Cue.NONE, Cue.NONE, Cue.NONE, Cue.NONE, Cue.NONE, Cue.NONE, Cue.NONE, Cue.TICK, Cue.TICK, Cue.TICK, Cue.GO), cues)
    }

    @Test
    fun `the last three seconds tick, the next block goes, the end rings the bell`() {
        assertEquals(Cue.NONE, blockCue(4, false))
        assertEquals(listOf(Cue.TICK, Cue.TICK, Cue.TICK), listOf(3, 2, 1).map { blockCue(it, false) })
        assertEquals(Cue.GO, blockCue(0, false))
        assertEquals(Cue.BELL, blockCue(0, true))
        assertEquals(Cue.TICK, blockCue(1, true))
    }

    @Test
    fun `a clock polled ten times a second sounds each second once`() {
        val tracker = CueTracker()
        val sounded = ArrayList<Cue>()
        // 4.0 s down to 0.0 s in 100 ms polls.
        for (ms in 4000 downTo 0 step 100) {
            val c = tracker.update(secondsLeft(ms.toLong())) { blockCue(it, true) }
            if (c != Cue.NONE) sounded.add(c)
        }
        assertEquals(listOf(Cue.TICK, Cue.TICK, Cue.TICK, Cue.BELL), sounded)
    }

    @Test
    fun `a hold stops on its target and never runs on by itself`() {
        // Target 10: not at 9, stopped at 10, and still "reached" if the clock was late.
        assertFalse(holdReachedTarget(9, 10))
        assertTrue(holdReachedTarget(10, 10))
        assertTrue(holdReachedTarget(11, 10))
        // No target (0) means a plain stopwatch: it never stops itself.
        assertFalse(holdReachedTarget(600, 0))
        // More time only by changing the number: + adds a second, - never drops under what is already held.
        assertEquals(11, holdTargetAfter(10, 4, 1))
        assertEquals(9, holdTargetAfter(10, 4, -1))
        assertEquals(9, holdTargetAfter(10, 7, -1))
        assertEquals(8, holdTargetAfter(8, 7, -1))
    }

    @Test
    fun `seconds left rounds up so the clock and the sound agree`() {
        assertEquals(3, secondsLeft(2100))
        assertEquals(3, secondsLeft(3000))
        assertEquals(1, secondsLeft(1))
        assertEquals(0, secondsLeft(0))
        assertEquals(0, secondsLeft(-50))
    }

    // ─── The sounds themselves ────────────────────────────────────────────

    private fun peak(a: ShortArray, from: Int = 0, to: Int = a.size) = (from until to).maxOf { kotlin.math.abs(a[it].toInt()) }

    private fun hzOf(a: ShortArray): Double {
        var crossings = 0
        for (i in 1 until a.size) if ((a[i - 1] < 0) != (a[i] < 0)) crossings++
        return crossings / 2.0 / (a.size.toDouble() / CueSynth.RATE)
    }

    @Test
    fun `the tick, the go tone and the bell are three different audible sounds`() {
        val tick = CueSynth.tick
        val go = CueSynth.go
        val bell = CueSynth.bell
        // Audible: a clear peak, never clipped.
        listOf(tick, go, bell).forEach {
            assertTrue("peak ${peak(it)}", peak(it) in 20000..32767)
        }
        // Lengths: a blip, a tone, a ring.
        assertEquals(0.09, tick.size.toDouble() / CueSynth.RATE, 0.005)
        assertEquals(0.38, go.size.toDouble() / CueSynth.RATE, 0.005)
        assertEquals(2.2, bell.size.toDouble() / CueSynth.RATE, 0.005)
        // Pitch: go is higher than the tick.
        assertEquals(1000.0, hzOf(tick), 60.0)
        assertEquals(1500.0, hzOf(go), 40.0)
        // No click: both ends of a tone are silent.
        assertTrue(kotlin.math.abs(tick.first().toInt()) < 400 && kotlin.math.abs(tick.last().toInt()) < 1500)
        assertTrue(kotlin.math.abs(go.first().toInt()) < 400 && kotlin.math.abs(go.last().toInt()) < 1500)
    }

    @Test
    fun `the bell rings out instead of stopping`() {
        val bell = CueSynth.bell
        val attack = peak(bell, 0, CueSynth.RATE / 4)
        val tail = peak(bell, bell.size - CueSynth.RATE / 4, bell.size)
        // Struck loud, almost gone two seconds later, not cut off.
        assertTrue("tail $tail vs attack $attack", tail * 8 < attack)
        assertTrue(tail > 0)
    }

    @Test
    fun `every cue has a sound except none`() {
        assertNull(CueSynth.pcmFor(Cue.NONE))
        listOf(Cue.TICK, Cue.GO, Cue.BELL, Cue.WARN).forEach { assertNotNull(CueSynth.pcmFor(it)) }
    }
}

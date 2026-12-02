package com.hustlecorex.workout

import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.Equipment
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.HOME_DAYS
import com.hustlecorex.workout.domain.Venue
import com.hustlecorex.workout.domain.LoadMode
import com.hustlecorex.workout.domain.LoggedExercise
import com.hustlecorex.workout.domain.LoggedSet
import com.hustlecorex.workout.domain.Suggestion
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.buildLastUsedMap
import com.hustlecorex.workout.domain.fatiguedLogIds
import com.hustlecorex.workout.domain.kg
import com.hustlecorex.workout.domain.norm
import com.hustlecorex.workout.domain.prescribe
import com.hustlecorex.workout.domain.sharedAcrossDays
import com.hustlecorex.workout.domain.suggestExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * His real last sessions (from healthactivity, 2026-09-24 to 2026-10-11) run
 * through the engine the way the session builder runs them, on the v21 gym
 * week and on its home twins. Prints every prescription so the whole week can
 * be read at once, and pins the numbers that matter most.
 */
class RealHistorySimTest {

    private fun s(vararg reps: Int, kg: Double = 0.0) = reps.map { LoggedSet(it, kg) }
    private fun e(name: String, sets: List<LoggedSet>, timed: Boolean = false) =
        LoggedExercise(name, timed = timed, weighted = sets.any { it.weight > 0 }, sets = sets)

    private fun log(id: String, date: String, title: String, day: String, vararg ex: LoggedExercise) =
        ActivityLog(id, date, date.replace("-", "").toLong(), workoutName = title, phase = "build", dayKey = day, duration = 60, exercises = ex.toList())

    private val logs = listOf(
        log("a", "2026-09-24", "Lower", "monday",
            e("Back Squat", s(4, 4, 4, kg = 80.0)), e("Romanian Deadlift", s(10, 10, 10, kg = 30.0)),
            e("Leg Extension", s(10, 10, 10, kg = 46.0)), e("Bulgarian Split Squat", s(9, 9, kg = 12.0)),
            e("Lying Leg Curl", s(8, 8, 8)), e("Standing Calf Raise", s(13, 13)),
            e("Dead Hang", s(44, 53, 51), timed = true)),
        log("b", "2026-09-26", "Upper - Vertical", "saturday",
            e("Ring Muscle-Up Negative", s(3, 3, 3)), e("Weighted Pull-Up", s(3, 3, 3, kg = 28.0)),
            e("Overhead Press", s(12, 12, 12, kg = 15.0)), e("Weighted Dip", s(7, 6, 6, kg = 30.0)),
            e("One-Arm Dumbbell Row", s(10, 10, 10, kg = 15.0)), e("Feet-Elevated Ring Row", s(8, 8, 8)),
            e("Rear Delt Raise", s(12, 12, 12, kg = 6.0)), e("Straight-Arm Pullover", s(12, 12, 12, kg = 6.0)),
            e("Ring Curl", s(9, 9, 9)), e("Dead Hang", s(45, 45, 45), timed = true)),
        log("c", "2026-09-30", "Upper - Horizontal", "wednesday",
            e("Weighted Dip", s(8, 7, 7, kg = 30.0)), e("Ring Push-Up", s(11, 11, 11)),
            e("Lateral Raise", s(14, 14, 14, 14, kg = 6.0)), e("Rear Delt Raise", s(14, 14, 14, kg = 6.0)),
            e("Feet-Elevated Ring Row", s(9, 9, 9)), e("Handstand Push-Up", s(4, 4, 4)),
            e("One-Arm Dumbbell Row", s(11, 11, 11, kg = 16.0)), e("Overhead Triceps Extension", s(12, 12, 12, kg = 16.0)),
            e("Incline Dumbbell Curl", s(12, 12, 12, kg = 12.0)), e("Ab Wheel Rollout", s(12, 12, 12))),
        log("d", "2026-10-07", "Upper - Horizontal", "wednesday",
            e("Weighted Dip", s(9, 8, 8, kg = 30.0)), e("Ring Push-Up", s(15, 15, 15)),
            e("Lateral Raise", s(15, 15, 15, 15, kg = 6.0)), e("Rear Delt Raise", s(15, 15, 15, kg = 6.0)),
            e("Feet-Elevated Ring Row", s(12, 12, 12)), e("Handstand Push-Up", s(4, 4, 4)),
            e("One-Arm Dumbbell Row", s(12, 12, 12, kg = 16.0)), e("Overhead Triceps Extension", s(13, 13, 13, kg = 16.0)),
            e("Incline Dumbbell Curl", s(12, 12, 12, kg = 12.0)), e("Ab Wheel Rollout to Wall", s(5, 5, 5))),
        log("e", "2026-10-11", "Full Body", "sunday",
            e("Pull-Up", s(15, 15, 15)), e("Squat", s(15, 15, 15, kg = 30.0)), e("Ring Dip", s(12, 12, 12)),
            e("Ring Support Hold", s(38, 38, 39), timed = true), e("Single-Leg Romanian Deadlift", s(14, 14, 14, kg = 16.0)),
            e("Single-Leg Calf Raise", s(14, 14, 13, kg = 16.0)), e("Lateral Raise", s(16, 16, 16, kg = 6.0)),
            e("Hammer Curl", s(10, 10, 10, kg = 6.0)), e("Hanging Leg Raise", s(12, 12, 12))),
    )

    private val program = buildDefaultProgram(0L)
    private val today = "2026-10-12"

    /** What the session builder decides for one planned exercise: name, mode, and the per-set suggestions. */
    private fun build(day: DayKey, venue: Venue = Venue.GYM): List<Triple<String, LoadMode, List<Suggestion>>> {
        val plan = if (venue == Venue.HOME) HOME_DAYS.getValue(day) else BUILD_DAYS.getValue(day)
        val eq = Equipment().at(venue)
        val last = buildLastUsedMap(logs, day, wantedTitle = plan.title, sharedNames = sharedAcrossDays(program, venue), fatiguedIds = fatiguedLogIds(logs))
        return plan.exercises.map { p ->
            val rx = prescribe(program, p, logs, today, false, null, eq)
            if (rx != null) {
                Triple(rx.name, if (rx.loadKg > 0) LoadMode.WEIGHTED else LoadMode.BODYWEIGHT,
                    rx.reps.map { Suggestion(it, rx.loadKg, rx.reason, rx.tone, technique = rx.technique) })
            } else {
                val w = last[norm(p.name) + "|weighted"]
                val b = last[norm(p.name) + "|bodyweight"]
                var mode = when {
                    p.kind == ExerciseKind.WARMUP -> LoadMode.BODYWEIGHT
                    w?.date != null && b?.date != null -> if (w.date!! >= b.date!!) LoadMode.WEIGHTED else LoadMode.BODYWEIGHT
                    w != null -> LoadMode.WEIGHTED
                    b != null -> LoadMode.BODYWEIGHT
                    else -> if (p.weighted && !p.timed) LoadMode.WEIGHTED else LoadMode.BODYWEIGHT
                }
                val rec = if (mode == LoadMode.WEIGHTED) w else b
                val sug = suggestExercise(p.name, p.reps, p.sets, mode == LoadMode.WEIGHTED, p.timed,
                    rec?.sessions.orEmpty(), p.kind, eq, rec?.fatigued.orEmpty(), bwFinisher = p.bwFinisher)
                sug.firstOrNull()?.mode?.let { mode = it }
                Triple(p.name, mode, sug)
            }
        }
    }

    private fun fmt(t: Triple<String, LoadMode, List<Suggestion>>): String {
        val (name, mode, sug) = t
        val first = sug.first()
        val sets = sug.joinToString(" ") { if (mode == LoadMode.WEIGHTED && it.weight > 0) kg(it.weight) + "x" + it.reps else it.reps.toString() }
        return "%-36s %-28s %s%s".format(name, sets, first.reason, first.technique?.let { " [$it]" } ?: "")
    }

    @Test
    fun `print the whole v21 week off the real history, gym and home`() {
        listOf(Venue.GYM, Venue.HOME).forEach { v ->
            listOf(DayKey.MONDAY, DayKey.WEDNESDAY, DayKey.THURSDAY, DayKey.FRIDAY, DayKey.SATURDAY).forEach { d ->
                val title = (if (v == Venue.HOME) HOME_DAYS else BUILD_DAYS).getValue(d).title
                println("\n=== ${d.long}: $title")
                build(d, v).forEach { println(fmt(it)) }
            }
        }
    }

    @Test
    fun `the key numbers come out as the rules say`() {
        val wed = build(DayKey.WEDNESDAY).associateBy { it.first }
        // Weighted dip 9,8,8 at 30 on 6-10 (compound): the early sets one past the best (10), the rep-out beats the 8.
        assertEquals(30.0, wed.getValue("Weighted Dip").third[0].weight, 0.0)
        // v35: then the belt comes off for a bodyweight max set (no finisher logged yet: the top of the range).
        assertEquals(listOf(10, 10, 9, 10), wed.getValue("Weighted Dip").third.map { it.reps })
        assertEquals(0.0, wed.getValue("Weighted Dip").third[3].weight, 0.0)
        assertEquals(0.0, wed.getValue("Weighted Pull-Up").third[3].weight, 0.0)
        // The heavy 28 kg x 3 re-based onto 5-8 from its estimated max.
        val wpu = wed.getValue("Weighted Pull-Up").third[0]
        assertTrue("pull-up ${wpu.weight}", wpu.weight in 16.0..22.0)
        assertEquals(4, wed.getValue("Weighted Pull-Up").third.size)
        // A machine he has never used starts by asking for a load.
        assertTrue(wed.getValue("Machine Chest-Supported Row").third[0].reason.startsWith("First time"))

        val sun = build(DayKey.MONDAY).associateBy { it.first }
        // Monday's raise is the cable since v27: the dumbbell raise's 6 kg is another load, so it starts fresh.
        assertTrue(sun.getValue("Cable Lateral Raise").third[0].reason.startsWith("First time"))
        // Sunday's 16s at 6 kg are the latest dumbbell laterals: one more rep, at home and as the Replace stand-in.
        val monHome = build(DayKey.MONDAY, Venue.HOME).associateBy { it.first }
        assertEquals(6.0, monHome.getValue("Lateral Raise").third[0].weight, 0.0)
        // No more "same reps": the early sets go to 17, the rep-out too.
        assertEquals(17, monHome.getValue("Lateral Raise").third[0].reps)
        assertEquals(17, monHome.getValue("Lateral Raise").third.last().reps)

        val sat = build(DayKey.SATURDAY).associateBy { it.first }
        // The barbell RDL's 10,10,10 at 30 is not the dumbbell lift's history: it starts fresh.
        assertTrue(sat.getValue("Dumbbell Romanian Deadlift").third[0].reason.startsWith("First time"))
        // The split squat at 12 kg on a gym rack moves in 2 kg steps when it moves.
        assertEquals(12.0, sat.getValue("Bulgarian Split Squat").third[0].weight, 0.0)

        // The muscle-up reads his negatives: 3 a set climbs to 4 inside 2-4.
        assertEquals(listOf(4, 4, 4, 4), sat.getValue("Muscle-Up Negative").third.map { it.reps })
        // A new back lever starts at the German hang's own start.
        assertEquals(listOf(10, 10, 10), sun.getValue("German Hang").third.map { it.reps })

        // At home the row is pinned at 16 kg: reps keep climbing past 12.
        val home = build(DayKey.WEDNESDAY, Venue.HOME).associateBy { it.first }
        assertEquals(16.0, home.getValue("One-Arm Dumbbell Row").third[0].weight, 0.0)
        assertEquals(13, home.getValue("One-Arm Dumbbell Row").third[0].reps)
        assertEquals(17, home.getValue("Lateral Raise").third.last().reps)
    }
}

package com.hustlecorex.workout

import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.BodyMass
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.Equipment
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.Implement
import com.hustlecorex.workout.domain.LoadMode
import com.hustlecorex.workout.domain.LoggedExercise
import com.hustlecorex.workout.domain.LoggedSet
import com.hustlecorex.workout.domain.Suggestion
import com.hustlecorex.workout.domain.Venue
import com.hustlecorex.workout.domain.buildDefaultProgram
import com.hustlecorex.workout.domain.buildLastUsedMap
import com.hustlecorex.workout.domain.fatiguedLogIds
import com.hustlecorex.workout.domain.implementOf
import com.hustlecorex.workout.domain.kg
import com.hustlecorex.workout.domain.norm
import com.hustlecorex.workout.domain.prescribe
import com.hustlecorex.workout.domain.sharedAcrossDays
import com.hustlecorex.workout.domain.suggestExercise
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * v32: his real gym weeks, 2026-10-28 to 2026-11-12 (from healthactivity),
 * through the session builder's path on the v31 plan. Prints next week's
 * every prescription and pins what must never happen.
 */
class NovemberSimTest {

    @Before fun body() { BodyMass.kg = 73.0 }
    @After fun reset() { BodyMass.kg = 80.0 }

    private fun s(kg: Double, vararg reps: Int) = reps.map { LoggedSet(it, kg) }
    private fun r(kg: Double, vararg repsRpe: Pair<Int, Int?>) = repsRpe.map { LoggedSet(it.first, kg, rpe = it.second) }
    private fun e(name: String, sets: List<LoggedSet>) = LoggedExercise(name, weighted = sets.any { it.weight > 0 }, sets = sets)
    private fun log(id: String, date: String, title: String, day: String, vararg ex: LoggedExercise) =
        ActivityLog(id, date, date.replace("-", "").toLong(), workoutName = title, phase = "build", dayKey = day, duration = 60, exercises = ex.toList())

    private val logs = listOf(
        log("w1", "2026-10-28", "Upper A", "wednesday",
            e("Weighted Pull-Up", r(20.0, 6 to 10, 6 to 10, 6 to 10, 5 to 10)),
            e("Weighted Dip", r(20.0, 10 to 8, 9 to 8, 9 to 8)),
            e("Chest-Supported Row", r(30.0, 8 to 9, 8 to 9, 8 to null)),
            e("Cable Lateral Raise", r(7.0, 12 to 7, 12 to 7, 12 to null, 12 to null)),
            e("One-Arm Overhead Triceps Extension", r(6.0, 12 to 6, 14 to 6, 14 to 6))),
        log("t1", "2026-10-29", "Lower A", "thursday",
            e("Hack Squat", r(60.0, 6 to 7) + r(70.0, 6 to 9, 6 to 9, 6 to null)),
            e("Leg Extension", r(7.0, 13 to null, 13 to 7, 13 to 7)),
            e("Lying Leg Curl", r(6.0, 10 to 7) + r(7.0, 10 to 8, 10 to 8)),
            e("Standing Calf Raise", s(20.0, 12, 12, 12, 12)),
            e("Machine Lateral Raise", r(3.0, 12 to 6) + r(4.0, 12 to 7, 12 to null))),
        log("f1", "2026-10-30", "Upper B", "friday",
            e("Incline Dumbbell Fly", r(10.0, 10 to null, 10 to 7, 10 to 7)),
            e("Lat Pulldown", s(59.0, 9, 10, 9)),
            e("Cable Lateral Raise", s(7.0, 14)),
            e("Triceps Pushdown", r(27.0, 10 to 10) + s(23.0, 10, 10)),
            e("Incline Dumbbell Curl", r(12.0, 13 to 9, 11 to null, 11 to null, 11 to null))),
        log("s1", "2026-10-31", "Lower B", "saturday",
            e("Bulgarian Split Squat", r(14.0, 10 to 8, 10 to 8, 10 to 8)),
            e("Lying Leg Curl", r(8.0, 9 to 9, 9 to 9, 9 to 9)),
            e("Leg Extension", r(8.0, 12 to 10, 12 to null)),
            e("Standing Calf Raise", r(40.0, 22 to 8, 22 to null, 22 to null, 22 to null)),
            e("Cable Crunch", s(45.0, 10) + s(54.0, 10, 10)),
            e("Cable Lateral Raise", s(9.0, 12, 14, 14))),
        log("m1", "2026-11-02", "Upper C", "monday",
            e("Incline Dumbbell Press", r(22.0, 9 to 9, 9 to 9, 9 to null)),
            e("Straight-Arm Cable Pulldown", r(36.0, 10 to 7, 12 to 9, 10 to 10)),
            e("Lateral Raise", r(9.0, 15 to null, 15 to null, 15 to null, 15 to 9)),
            e("Hammer Curl", r(14.0, 12 to 7) + r(16.0, 12 to 9) + r(18.0, 10 to 8, 10 to 9)),
            e("One-Arm Overhead Triceps Extension", r(8.0, 16 to 9, 16 to 9, 13 to 9)),
            e("Rear Delt Fly", s(8.0, 18, 18, 18, 18))),
        log("w2", "2026-11-04", "Upper A", "wednesday",
            e("Weighted Pull-Up", r(20.0, 6 to 10, 6 to 9, 6 to 10, 6 to 10)),
            e("Weighted Dip", r(20.0, 10 to null, 10 to 9, 10 to 9)),
            e("Chest-Supported Row", r(30.0, 9 to 9, 9 to 9, 9 to 9)),
            e("Cable Lateral Raise", r(9.0, 14 to null, 15 to null, 15 to 8, 15 to null)),
            e("Bayesian Cable Curl", r(18.0, 13 to null, 13 to 9, 13 to 9)),
            e("Overhead Cable Triceps Extension", s(12.0, 8, 8, 8)),
            e("Rear Delt Fly", s(12.0, 12, 12, 12))),
        log("t2", "2026-11-05", "Lower A", "thursday",
            e("Hack Squat", s(80.0, 5, 5, 5, 5)),
            e("Leg Extension", s(8.0, 14, 14, 14)),
            e("Lying Leg Curl", s(8.0, 10, 10, 10)),
            e("Standing Calf Raise", s(53.0, 9, 9, 9, 9)),
            e("Hanging Leg Raise", s(0.0, 14, 14, 14)),
            e("Machine Lateral Raise", s(4.0, 14, 14, 14))),
        log("f2", "2026-11-06", "Upper B", "friday",
            e("Incline Dumbbell Press", s(24.0, 10, 10, 10, 10)),
            e("Lat Pulldown", r(59.0, 10 to 8, 11 to 9, 9 to 10)),
            e("Incline Dumbbell Fly", s(12.0, 11, 11, 11)),
            e("Incline Dumbbell Curl", s(12.0, 14, 12, 12, 12)),
            e("Cable Lateral Raise", s(9.0, 16, 16, 16, 16)),
            e("Triceps Pushdown", s(32.0, 10, 10, 10))),
        log("s2", "2026-11-07", "Lower B", "saturday",
            e("Dumbbell Romanian Deadlift", s(32.0, 10, 10, 10)),
            e("Bulgarian Split Squat", s(14.0, 11, 11, 11)),
            e("Lying Leg Curl", s(9.0, 10, 10, 10)),
            e("Leg Extension", s(9.0, 12, 12)),
            e("Standing Calf Raise", s(80.0, 15, 20, 15, 15)),
            e("Cable Crunch", s(54.0, 11, 11, 11)),
            e("Cable Lateral Raise", s(9.0, 17, 17, 17))),
        log("m2", "2026-11-09", "Upper C", "monday",
            e("Incline Dumbbell Press", s(24.0, 11, 11, 11)),
            e("Straight-Arm Cable Pulldown", s(32.0, 13, 15, 13)),
            e("Cable Lateral Raise", s(9.0, 18, 18, 18, 18)),
            e("Hammer Curl", s(18.0, 11, 11, 11, 11)),
            e("One-Arm Overhead Triceps Extension", s(10.0, 10, 10, 10, 10)),
            e("Rear Delt Fly", s(12.0, 13, 13, 13, 13))),
        log("w3", "2026-11-11", "Upper A", "wednesday",
            e("Weighted Pull-Up", s(20.0, 7, 6, 6, 6)),
            e("Weighted Dip", s(30.0, 4, 4) + s(20.0, 4)),
            e("Machine Chest-Supported Row", s(30.0, 10, 10, 10)),
            e("Cable Lateral Raise", s(9.0, 19, 19, 19, 19)),
            e("Bayesian Cable Curl", s(18.0, 14, 14, 14)),
            e("Dumbbell Overhead Triceps Extension", s(10.0, 14, 14, 14)),
            e("Rear Delt Fly", s(12.0, 14, 14, 14))),
        log("t3", "2026-11-12", "Lower A", "thursday",
            e("Hack Squat", r(80.0, 6 to 7) + s(80.0, 6, 6, 6)),
            e("Leg Extension", s(9.0, 13, 13, 13)),
            e("Lying Leg Curl", s(9.0, 11, 11, 11)),
            e("Standing Calf Raise", s(103.0, 9, 9, 9, 9)),
            e("Hanging Leg Raise", s(0.0, 15, 15, 15)),
            e("Machine Lateral Raise", s(4.0, 15, 15, 15)),
            e("Dumbbell Shrug", s(24.0, 11, 11))),
    )

    private val program = buildDefaultProgram(0L)
    private val gym = Equipment().at(Venue.GYM)

    private fun build(day: DayKey): List<Triple<String, LoadMode, List<Suggestion>>> {
        val plan = BUILD_DAYS.getValue(day)
        val last = buildLastUsedMap(logs, day, wantedTitle = plan.title, sharedNames = sharedAcrossDays(program, Venue.GYM), fatiguedIds = fatiguedLogIds(logs))
        return plan.exercises.mapNotNull { p ->
            if (p.kind == ExerciseKind.WARMUP || p.timed) return@mapNotNull null
            if (prescribe(program, p, logs, "2026-11-14", false, null, gym) != null) return@mapNotNull null
            val rec = last[norm(p.name) + "|weighted"] ?: last[norm(p.name) + "|bodyweight"]
            val weighted = rec?.sets?.any { it.weight > 0 } ?: p.weighted
            val sug = suggestExercise(p.name, p.reps, p.sets, weighted, p.timed, rec?.sessions.orEmpty(), p.kind, gym, rec?.fatigued.orEmpty(), rir = p.rir)
            Triple(p.name, if (weighted) LoadMode.WEIGHTED else LoadMode.BODYWEIGHT, sug)
        }
    }

    @Test
    fun `print next week off his real log, and nothing impossible in it`() {
        listOf(DayKey.MONDAY, DayKey.WEDNESDAY, DayKey.THURSDAY, DayKey.FRIDAY, DayKey.SATURDAY).forEach { d ->
            println("\n=== ${d.long}: ${BUILD_DAYS.getValue(d).title}")
            build(d).forEach { (name, mode, sug) ->
                val sets = sug.joinToString(" ") { (if (mode == LoadMode.WEIGHTED && it.weight > 0) kg(it.weight) + "x" else "") + it.reps + (if (it.repOut) "+" else "") }
                println("%-36s %-34s %s".format(name, sets, sug.first().reason))
                // One load per lift, and gym dumbbells are on the 2 kg rack.
                assertEquals(1, sug.map { it.weight }.distinct().size)
                if (implementOf(name) == Implement.DUMBBELL && sug[0].weight > 0) {
                    assertEquals("$name ${sug[0].weight}", 0.0, sug[0].weight % 2.0, 1e-9)
                }
                // A lift with a closed range ends on a rep-out (not the neck, not the first time).
                if (!sug[0].reason.startsWith("First time")) {
                    assertTrue("$name ends on a rep-out", sug.last().repOut)
                }
            }
        }
    }
}

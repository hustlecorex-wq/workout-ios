package com.hustlecorex.workout

import com.hustlecorex.workout.data.weekSeedRows
import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.HOME_DAYS
import com.hustlecorex.workout.domain.LOWER_PRIMER
import com.hustlecorex.workout.domain.MOBILITY_ROUTINE
import com.hustlecorex.workout.domain.MOVE_NAMES
import com.hustlecorex.workout.domain.ROUTINES
import com.hustlecorex.workout.domain.ROUTINE_TITLES
import com.hustlecorex.workout.domain.UPPER_PRIMER
import com.hustlecorex.workout.domain.holdSpec
import com.hustlecorex.workout.domain.moveEmbedHtml
import com.hustlecorex.workout.domain.moveGuideFor
import com.hustlecorex.workout.domain.norm
import com.hustlecorex.workout.domain.primerSteps
import com.hustlecorex.workout.domain.routineById
import com.hustlecorex.workout.domain.routineForActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URLClassLoader

/** The mobility plan, v34: one routine, at most 30 min a day, a video per move, gym-normal primers. */
class MobilityPlanTest {

    private val primerMoves: List<String> =
        (primerSteps(UPPER_PRIMER).orEmpty() + primerSteps(LOWER_PRIMER).orEmpty()).map { it.name }

    private val allMoves: List<String> = MOBILITY_ROUTINE.exercises.map { it.name } + primerMoves

    @Test
    fun `every move in the routine and the primers has a guide and a video that plays in the app`() {
        allMoves.forEach { name ->
            val g = moveGuideFor(name)
            assertNotNull("guide for $name", g)
            assertTrue("steps for $name", g!!.steps.size >= 3)
            assertTrue("mistakes for $name", g.mistakes.isNotEmpty())
            assertEquals("video id for $name", 11, g.videoId?.length)
            val html = moveEmbedHtml(g.videoId!!)
            assertNotNull("embed page for $name", html)
            assertTrue(html!!.contains("https://www.youtube.com/embed/${g.videoId}?"))
            assertTrue("$name plays inline", html.contains("playsinline=1"))
        }
        // And no guide without a place in the plan.
        MOVE_NAMES.forEach { assertTrue("$it is used somewhere", it in allMoves) }
    }

    /**
     * 2026-11-23: Mobility.kt's tables call norm() in Program.kt, and Program.kt's days call
     * primerNote() here. Loaded Mobility.kt first, the eager tables crashed the iPhone build.
     * A fresh class loader starts with neither file loaded, so this runs the bad order.
     */
    @Test
    fun `the mobility file can load before the plan`() {
        val urls = System.getProperty("java.class.path").split(File.pathSeparator)
            .filter { it.isNotBlank() }.map { File(it).toURI().toURL() }.toTypedArray()
        URLClassLoader(urls, null).use { cl ->
            val mobility = Class.forName("com.hustlecorex.workout.domain.MobilityKt", true, cl)
            assertNotNull(mobility.getMethod("moveGuideFor", String::class.java).invoke(null, "Couch Stretch"))
            val program = Class.forName("com.hustlecorex.workout.domain.ProgramKt", true, cl)
            val days = program.getMethod("getBUILD_DAYS").invoke(null) as Map<*, *>
            assertTrue(days.isNotEmpty())
        }
    }

    @Test
    fun `the embed page refuses anything that is not a YouTube id`() {
        assertNull(moveEmbedHtml("\"><script>"))
        assertNull(moveEmbedHtml("short"))
        assertNotNull(moveEmbedHtml("-YFWrYkJVBs"))
    }

    @Test
    fun `the copy follows his writing rules`() {
        val texts = allMoves.mapNotNull { moveGuideFor(it) }.flatMap { g ->
            g.steps + g.mistakes + listOfNotNull(g.feel, g.activeEnd, g.why)
        } + MOBILITY_ROUTINE.exercises.mapNotNull { it.note } +
            (primerSteps(UPPER_PRIMER).orEmpty() + primerSteps(LOWER_PRIMER).orEmpty()).map { it.dose }
        texts.forEach { t ->
            assertFalse("dash in: $t", t.contains('—') || t.contains('–'))
            assertFalse("semicolon in: $t", t.contains(';'))
        }
    }

    @Test
    fun `the primers keep only moves that look normal in a gym`() {
        val out = listOf("Cat-Cow", "Toe Sit", "Wrist Flexion Rocks", "Bench T-Spine Extension", "90/90 Switches", "Frog Stretch")
        out.forEach { assertFalse("$it is out of the primers", it in primerMoves) }
        primerMoves.forEach { name ->
            val steps = moveGuideFor(name)!!.steps.joinToString(" ").lowercase()
            assertFalse("$name is on all fours", steps.contains("hands and knees") || steps.contains("all fours"))
        }
    }

    @Test
    fun `stretches hold a fixed time and the chin tuck hold grows to 45 s`() {
        MOBILITY_ROUTINE.exercises.filter { it.timed && it.name != "Chin Tuck Hold" }.forEach { ex ->
            val spec = holdSpec(ex.name, ex.reps)
            assertEquals("${ex.name} never grows", spec.startSecs, spec.capSecs)
        }
        val tuck = holdSpec("Chin Tuck Hold", "20")
        assertEquals(20, tuck.startSecs)
        assertEquals(45, tuck.capSecs)
    }

    @Test
    fun `the routine fits 30 min a day with the primer and keeps most of the weekly dose`() {
        // Timed sets at their hold, reps at 4 s each, the chin tuck hold at its 45 s cap.
        val worst = MOBILITY_ROUTINE.exercises.sumOf { ex ->
            val work = when {
                ex.name == "Chin Tuck Hold" -> 45
                ex.timed -> ex.reps.toInt()
                else -> ex.reps.toInt() * 4
            }
            ex.sets * (work + (ex.rest ?: 0))
        }
        assertTrue("Mobility is at most 24 min, was ${worst / 60.0}", worst <= 24 * 60)
        weekSeedRows().filter { it.kind == "mobility" }.forEach { assertEquals(24, it.durationMin) }

        fun weeklySecs(name: String, sides: Int = 1): Int {
            val ex = MOBILITY_ROUTINE.exercises.single { it.name == name }
            return ex.sets * ex.reps.toInt() * 3 / sides
        }
        // 7.5 to 9 min a tight area a week, most of the 10 min where the gains top out.
        assertTrue(weeklySecs("Couch Stretch", sides = 2) >= 7 * 60)
        assertTrue(weeklySecs("Straddle Fold") >= 9 * 60)
        assertTrue(weeklySecs("Pike Fold") >= 7 * 60)
        assertTrue(weeklySecs("Bench Lat Stretch") + weeklySecs("Corner Pec Stretch") >= 9 * 60)
    }

    @Test
    fun `one routine on Mon, Fri and Sun keeps the old Mobility ids, no daily posture rows`() {
        val rows = weekSeedRows()
        assertTrue(rows.none { it.kind == "posture" })
        val mob = rows.filter { it.kind == "mobility" }
        assertEquals(setOf(0, 1, 5), mob.map { it.weekday }.toSet())
        mob.forEach {
            assertEquals("Mobility", it.title)
            assertEquals("act-${it.weekday}-mobility-mobility", it.id)
        }
        assertEquals(listOf("neck", "mobility"), ROUTINES.map { it.id })
        assertEquals(MOBILITY_ROUTINE, routineForActivity("mobility"))
        // A Neck & Posture session left open across the update becomes the merged routine.
        assertEquals(MOBILITY_ROUTINE, routineById("posture"))
        assertTrue(MOBILITY_ROUTINE.exercises.any { it.name == "Chin Tuck Hold" })
        // The old titles still count as routines, never as a lifting day.
        listOf("Mobility Routine", "Flexibility", "Neck & Posture", "Mobility").forEach {
            assertTrue("$it is a routine title", norm(it) in ROUTINE_TITLES)
        }
    }

    @Test
    fun `every lifting day opens with the warm-up then its primer, upper on the upper days`() {
        (BUILD_DAYS.values + HOME_DAYS.values).filter { !it.isRest }.forEach { day ->
            val names = day.exercises.map { it.name }
            val primer = names.getOrNull(1)
            assertTrue("${day.title} primer second, got $primer", primer == UPPER_PRIMER || primer == LOWER_PRIMER)
            // v38: the handstand runs on the leg days too; there the lower primer stays, the
            // warm-up's wrist prep and the first easy hold open the shoulders.
            assertEquals(day.title, if (day.title.startsWith("Upper")) UPPER_PRIMER else LOWER_PRIMER, primer)
        }
    }
}

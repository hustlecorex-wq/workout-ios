package com.hustlecorex.workout

import com.hustlecorex.workout.data.weekSeedRows
import com.hustlecorex.workout.domain.ActiveSession
import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.HOME_DAYS
import com.hustlecorex.workout.domain.MAX_TEST_DAY
import com.hustlecorex.workout.domain.MUSIC_DAYS
import com.hustlecorex.workout.domain.MusicHold
import com.hustlecorex.workout.domain.PhaseKey
import com.hustlecorex.workout.domain.Venue
import com.hustlecorex.workout.domain.activeHold
import com.hustlecorex.workout.domain.decodeHold
import com.hustlecorex.workout.domain.encodeHold
import com.hustlecorex.workout.domain.musicForActivity
import com.hustlecorex.workout.domain.musicForDay
import com.hustlecorex.workout.domain.musicForSession
import com.hustlecorex.workout.domain.renewHold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v28: one music rule per session, and the block that enforces the red ones. Lifting days green, the rest red. */
class MusicTest {

    private val liftDays = setOf(DayKey.MONDAY, DayKey.WEDNESDAY, DayKey.THURSDAY, DayKey.FRIDAY, DayKey.SATURDAY)

    @Test
    fun `every lifting day allows music, at the gym and at home`() {
        // His change on 2026-11-04: music on the gym days, silence for the rest.
        assertEquals(liftDays, MUSIC_DAYS)
        (BUILD_DAYS.values + HOME_DAYS.values).filter { it.exercises.isNotEmpty() && it.key in liftDays }.forEach { day ->
            assertTrue("${day.title} must allow music", musicForDay(day.key).allowed)
        }
        listOf(DayKey.TUESDAY, DayKey.SUNDAY).forEach { assertFalse("$it is no lifting day", musicForDay(it).allowed) }
    }

    @Test
    fun `the max test day allows music and asks for the same conditions every test`() {
        val call = musicForDay(MAX_TEST_DAY)
        assertTrue(call.allowed)
        assertTrue(call.why.contains("same way every time"))
    }

    @Test
    fun `friday says its 1 km stays silent, and the 1 km really is`() {
        assertTrue(musicForDay(DayKey.FRIDAY).why.contains("1 km"))
        assertFalse(musicForActivity("run", "1 km fast on the machine").allowed)
    }

    @Test
    fun `every activity in the week is silent except the jump rope, and has its own reason`() {
        val calls = weekSeedRows().associate { it.title to musicForActivity(it.kind, it.title) }
        assertEquals(
            setOf(
                "Jump rope", "Bag and Shadow Boxing", "Neck Session", "Sauna", "Mobility",
                "1 km fast on the machine", "Easy run", "Muay Thai Session",
            ),
            calls.keys,
        )
        // v31, his call: the rope allows music, everything else stays silent.
        assertTrue("Jump rope allows music", calls.getValue("Jump rope").allowed)
        assertTrue("Mobility allows music", calls.getValue("Mobility").allowed)
        calls.filterKeys { it != "Jump rope" && it != "Mobility" }.forEach { (title, call) -> assertFalse("$title must be silent", call.allowed) }
        // Muay Thai and the bag, the easy run and the 1 km each get their own reason.
        assertTrue(calls.getValue("Muay Thai Session").why != calls.getValue("Bag and Shadow Boxing").why)
        assertTrue(calls.getValue("Easy run").why != calls.getValue("1 km fast on the machine").why)
        assertTrue(calls.getValue("Easy run").why.contains("pace"))
        assertTrue(calls.getValue("Jump rope").why.contains("rope"))
        assertEquals("Music allowed", calls.getValue("Jump rope").headline)
        assertTrue(calls.getValue("Sauna").why.contains("earbuds"))
    }

    @Test
    fun `a session follows its day or its routine, and the home twin follows the gym day`() {
        fun session(day: DayKey, routine: String? = null, venue: Venue = Venue.GYM, title: String = "x") =
            ActiveSession(phase = PhaseKey.BUILD, dayKey = day, title = title, startedAt = 0L, routineId = routine, venue = venue)
        assertTrue(musicForSession(session(DayKey.THURSDAY)).allowed)
        assertTrue(musicForSession(session(DayKey.THURSDAY, venue = Venue.HOME, title = "Lower A · Home")).allowed)
        assertTrue(musicForSession(session(DayKey.WEDNESDAY, venue = Venue.HOME)).allowed)
        // A neck routine on Thursday is still silent. Mobility and the old Neck & Posture session are green (v35).
        assertFalse(musicForSession(session(DayKey.THURSDAY, routine = "neck", title = "Neck Session")).allowed)
        assertTrue(musicForSession(session(DayKey.THURSDAY, routine = "mobility", title = "Mobility")).allowed)
        assertTrue(musicForSession(session(DayKey.THURSDAY, routine = "posture", title = "Neck & Posture")).allowed)
    }

    @Test
    fun `the reasons follow his writing rules`() {
        val texts = DayKey.ORDER.map { musicForDay(it) } +
            weekSeedRows().map { musicForActivity(it.kind, it.title) }
        texts.flatMap { listOf(it.why, it.effect, it.headline) }.forEach { t ->
            assertFalse("dash in: $t", t.contains('—') || t.contains('–'))
            assertFalse("semicolon in: $t", t.contains(';'))
            assertTrue("empty reason", t.isNotBlank())
        }
    }

    @Test
    fun `the newest open hold names the block and an expired one is ignored`() {
        val a = MusicHold("session", "Upper A", until = 10_000, since = 1_000)
        val b = MusicHold("timer", "Sauna", until = 20_000, since = 5_000)
        assertEquals(b, activeHold(listOf(a, b), now = 6_000))
        assertEquals(b, activeHold(listOf(a, b), now = 15_000))
        assertNull(activeHold(listOf(a, b), now = 20_000))
        assertNull(activeHold(emptyList(), now = 0))
    }

    @Test
    fun `renewing a hold pushes its end out and keeps its start`() {
        val first = renewHold(null, "session", "Upper A", minutes = 120, now = 1_000)
        assertEquals(1_000 + 120 * 60_000L, first.until)
        val again = renewHold(first, "session", "Upper A", minutes = 120, now = 60_000)
        assertEquals(1_000, again.since)
        assertEquals(60_000 + 120 * 60_000L, again.until)
        // A new session under the same key starts fresh.
        assertEquals(70_000, renewHold(again, "session", "Lower B", minutes = 120, now = 70_000).since)
    }

    @Test
    fun `a hold survives being stored, label and all`() {
        val h = MusicHold("rope", "Jump rope | with a bar", until = 123, since = 45)
        assertEquals(h, decodeHold("rope", encodeHold(h)))
        assertNull(decodeHold("rope", "garbage"))
        assertNull(decodeHold("rope", null))
    }
}

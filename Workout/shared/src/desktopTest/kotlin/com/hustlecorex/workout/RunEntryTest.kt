package com.hustlecorex.workout

import com.hustlecorex.workout.domain.cleanKmText
import com.hustlecorex.workout.domain.cleanWholeText
import com.hustlecorex.workout.domain.parseKm
import com.hustlecorex.workout.domain.parseWhole
import com.hustlecorex.workout.domain.runDurationSec
import com.hustlecorex.workout.domain.runInputValid
import com.hustlecorex.workout.domain.wholeToText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunEntryTest {

    @Test
    fun `1 point 78 km types in as typed, comma or dot`() {
        assertEquals("1.78", cleanKmText("1.78"))
        assertEquals("1.78", cleanKmText("1,78"))
        assertEquals(1.78, parseKm("1,78"), 0.0)
        assertEquals(1.78, parseKm("1.78"), 0.0)
    }

    @Test
    fun `a third decimal, a second separator and letters are dropped on the way in`() {
        assertEquals("1.78", cleanKmText("1.789"))
        assertEquals("1.78", cleanKmText("1.7.8"))
        assertEquals("12.5", cleanKmText("12,5km"))
        assertEquals("500", cleanKmText("5000"))
    }

    @Test
    fun `a leading separator gets its zero and a blank is zero`() {
        assertEquals("0.5", cleanKmText(".5"))
        assertEquals(0.5, parseKm(",5"), 0.0)
        assertEquals(0.0, parseKm(""), 0.0)
        assertEquals(0.0, parseKm("."), 0.0)
        assertEquals(5.0, parseKm("5."), 0.0)
    }

    @Test
    fun `whole boxes keep digits only`() {
        assertEquals("42", cleanWholeText("4a2", 3))
        assertEquals("123", cleanWholeText("12345", 3))
        assertEquals(0, parseWhole(""))
        assertEquals("", wholeToText(0))
        assertEquals("7", wholeToText(7))
    }

    @Test
    fun `seconds past 59 are added, not clamped`() {
        assertEquals(7 * 60 + 42, runDurationSec(0, 7, 42))
        assertEquals(90, runDurationSec(0, 0, 90))
        assertEquals(3600 + 15 * 60, runDurationSec(1, 15, 0))
    }

    @Test
    fun `a run needs a distance and a time`() {
        assertTrue(runInputValid(1.78, 7 * 60 + 42))
        assertFalse(runInputValid(0.0, 600))
        assertFalse(runInputValid(1.0, 0))
        assertFalse(runInputValid(501.0, 600))
        assertTrue(runInputValid(0.01, 1))
    }
}

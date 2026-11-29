package com.hustlecorex.workout

import com.hustlecorex.workout.platform.Calendar
import com.hustlecorex.workout.platform.JsonPrefs
import com.hustlecorex.workout.platform.Math
import com.hustlecorex.workout.platform.ParsedUrl
import com.hustlecorex.workout.platform.format
import com.hustlecorex.workout.platform.uriEncode
import com.hustlecorex.workout.platform.wavOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

/**
 * THE COMMON STAND-INS FOR THE JDK, checked against the JDK itself.
 *
 * On the iPhone these replace java.util.Calendar, String.format, Math.round and
 * Uri.encode, which the Android code leaned on. A wrong answer here is a wrong
 * date key or a wrong kilo on the phone, so every case runs both sides on the JVM
 * and demands the same text.
 */
class PlatformShimsTest {

    @Test fun formatMatchesJavaForEveryPatternTheAppUses() {
        val doubles = listOf(
            0.0, 0.04, 0.05, 0.15, 0.25, 0.35, 0.45, 1.25, 2.5, 9.95, 9.96, 12.345, 22.5, 73.45,
            99.95, 100.0, 1234.5678, -0.04, -1.25, -22.55, 1e-7, 123456789.125, 0.1 + 0.2,
        )
        for (d in doubles) {
            for (p in listOf("%.0f", "%.1f", "%.2f", "%.3f")) {
                assertEquals("$p of $d", String.format(Locale.US, p, d), p.format(d))
            }
        }
        val ints = listOf(0, 5, 9, 10, 59, 61, 123, 2026, -7)
        for (n in ints) {
            for (p in listOf("%d", "%02d", "%04d", "%3d", "%-4d|")) {
                assertEquals("$p of $n", String.format(Locale.US, p, n), p.format(n))
            }
        }
        assertEquals(String.format(Locale.US, "%04d-%02d-%02d", 2026, 3, 7), "%04d-%02d-%02d".format(2026, 3, 7))
        assertEquals(String.format(Locale.US, "%d:%02d", 4, 5), "%d:%02d".format(4, 5))
        assertEquals(String.format(Locale.US, "%-36s %-28s %s", "Squat", "3x8", "ok"), "%-36s %-28s %s".format("Squat", "3x8", "ok"))
        assertEquals(String.format(Locale.US, "Next one at %02d:%02d.", 7, 0), "Next one at %02d:%02d.".format(7, 0))
    }

    @Test fun mathRoundIsJavasHalfUp() {
        listOf(0.5, 1.5, 2.5, -0.5, -1.5, -2.5, 0.49999999999999994, 1e15 + 0.5, 22.4999, 7.5).forEach {
            assertEquals("round($it)", java.lang.Math.round(it), Math.round(it))
        }
        listOf(0.5f, 1.5f, 2.5f, -0.5f, -2.5f).forEach {
            assertEquals("round($it)", java.lang.Math.round(it), Math.round(it))
        }
    }

    @Test fun calendarMatchesGregorianCalendarAcrossDstAndMonthEnds() {
        val zones = listOf("Europe/Prague", "America/New_York", "Australia/Sydney", "UTC")
        val saved = TimeZone.getDefault()
        try {
            for (z in zones) {
                TimeZone.setDefault(TimeZone.getTimeZone(z))
                // Start points around both DST changes of 2026 and a month end.
                val starts = listOf(
                    longArrayOf(2026, 2, 28, 12), longArrayOf(2026, 2, 29, 1), longArrayOf(2026, 9, 24, 23),
                    longArrayOf(2026, 0, 31, 8), longArrayOf(2024, 1, 29, 12), longArrayOf(2026, 11, 31, 22),
                )
                for (s in starts) {
                    val j = java.util.Calendar.getInstance()
                    j.clear()
                    j.set(s[0].toInt(), s[1].toInt(), s[2].toInt(), s[3].toInt(), 0, 0)
                    val k = Calendar.getInstance()
                    k.clear()
                    k.set(s[0].toInt(), s[1].toInt(), s[2].toInt(), s[3].toInt(), 0, 0)
                    assertEquals("$z start ${s.toList()}", j.timeInMillis, k.timeInMillis)
                    for (step in listOf(1, -1, 7, -7, 30, -120, 400)) {
                        val jj = j.clone() as java.util.Calendar
                        jj.add(java.util.Calendar.DAY_OF_MONTH, step)
                        val kk = Calendar.getInstance()
                        kk.timeInMillis = k.timeInMillis
                        kk.add(Calendar.DAY_OF_MONTH, step)
                        assertEquals("$z ${s.toList()} +$step days", jj.timeInMillis, kk.timeInMillis)
                        for (f in listOf(Calendar.YEAR, Calendar.MONTH, Calendar.DAY_OF_MONTH, Calendar.DAY_OF_WEEK, Calendar.DAY_OF_YEAR, Calendar.HOUR_OF_DAY)) {
                            assertEquals("$z field $f", jj.get(f), kk.get(f))
                        }
                    }
                    // Midnight of the same day, as weekStart() and the reminder build it.
                    val jm = j.clone() as java.util.Calendar
                    jm.set(java.util.Calendar.HOUR_OF_DAY, 0); jm.set(java.util.Calendar.MINUTE, 0)
                    jm.set(java.util.Calendar.SECOND, 0); jm.set(java.util.Calendar.MILLISECOND, 0)
                    val km = Calendar.getInstance()
                    km.timeInMillis = k.timeInMillis
                    km.set(Calendar.HOUR_OF_DAY, 0); km.set(Calendar.MINUTE, 0)
                    km.set(Calendar.SECOND, 0); km.set(Calendar.MILLISECOND, 0)
                    assertEquals("$z midnight ${s.toList()}", jm.timeInMillis, km.timeInMillis)
                }
                // Lenient: the 32nd of January is the 1st of February.
                val j = java.util.Calendar.getInstance().apply { clear(); set(2026, 0, 32) }
                val k = Calendar.getInstance().apply { clear(); set(2026, 0, 32) }
                assertEquals(j.timeInMillis, k.timeInMillis)
            }
        } finally {
            TimeZone.setDefault(saved)
        }
    }

    @Test fun uriEncodeMatchesAndroidUriEncode() {
        // android.net.Uri.encode keeps letters, digits and -_.!~*'() and encodes the rest as UTF-8.
        assertEquals("2026-11-15", uriEncode("2026-11-15"))
        assertEquals("lift%3Aupperc", uriEncode("lift:upperc"))
        assertEquals("Bulgarian%20Split%20Squat%20exercise%20how%20to", uriEncode("Bulgarian Split Squat exercise how to"))
        assertEquals("caf%C3%A9", uriEncode("café"))
        assertEquals("a%2Bb%26c%3Dd", uriEncode("a+b&c=d"))
    }

    @Test fun parsedUrlReadsTheSupabaseShapes() {
        val u = ParsedUrl.parse("https://abc.supabase.co/rest/v1/")!!
        assertEquals("https", u.protocol)
        assertEquals("abc.supabase.co", u.host)
        assertEquals(-1, u.port)
        assertEquals("/rest/v1/", u.path)
        assertEquals(54321, ParsedUrl.parse("http://localhost:54321")!!.port)
        assertNull(ParsedUrl.parse("not a url"))
        assertNull(ParsedUrl.parse("https://has space.co"))
    }

    @Test fun jsonPrefsRoundTripsEveryType() {
        var stored: String? = null
        val p = JsonPrefs({ stored }, { stored = it })
        p.edit().putString("s", "x").putInt("i", 7).putLong("l", 1L shl 40).putFloat("f", 2.5f)
            .putBoolean("b", true).putStringSet("set", setOf("a", "b")).apply()
        val q = JsonPrefs({ stored }, { stored = it })
        assertEquals("x", q.getString("s", null))
        assertEquals(7, q.getInt("i", 0))
        assertEquals(1L shl 40, q.getLong("l", 0))
        assertEquals(2.5f, q.getFloat("f", 0f), 0f)
        assertTrue(q.getBoolean("b", false))
        assertEquals(setOf("a", "b"), q.getStringSet("set", null))
        q.edit().remove("s").apply()
        assertNull(JsonPrefs({ stored }, { stored = it }).getString("s", null))
        q.edit().clear().apply()
        assertFalse(JsonPrefs({ stored }, { stored = it }).contains("i"))
    }

    @Test fun wavHeaderIsAValidPcmWav() {
        val pcm = ShortArray(100) { (it * 100).toShort() }
        val wav = wavOf(pcm, 22050)
        assertEquals(44 + 200, wav.size)
        val stream = javax.sound.sampled.AudioSystem.getAudioInputStream(java.io.ByteArrayInputStream(wav))
        assertEquals(22050f, stream.format.sampleRate, 0f)
        assertEquals(16, stream.format.sampleSizeInBits)
        assertEquals(1, stream.format.channels)
        assertEquals(100L, stream.frameLength)
    }
}

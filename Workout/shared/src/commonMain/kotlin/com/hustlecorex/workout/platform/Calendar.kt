package com.hustlecorex.workout.platform

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * java.util.Calendar's subset, in the phone's own time zone, on kotlinx-datetime.
 *
 * The Android code does all of its calendar-day work through Calendar (local dates,
 * never UTC, so a day never rolls back east of Greenwich), and the call sites are
 * kept as they are. Same field numbers, MONTH zero-based, DAY_OF_WEEK Sunday = 1,
 * lenient set() (a 32nd day rolls into the next month), and add() on days moves the
 * WALL CLOCK date, so a DST change never skips or repeats a day.
 *
 * The state is the wall-clock date and time; timeInMillis converts through the
 * system zone, as GregorianCalendar does.
 */
class Calendar private constructor(private var wall: LocalDateTime) {

    private val zone: TimeZone get() = TimeZone.currentSystemDefault()

    var timeInMillis: Long
        get() = wall.toInstant(zone).toEpochMilliseconds()
        set(value) {
            wall = Instant.fromEpochMilliseconds(value).toLocalDateTime(zone)
        }

    fun get(field: Int): Int = when (field) {
        YEAR -> wall.year
        MONTH -> wall.month.number - 1
        DAY_OF_MONTH -> wall.day
        DAY_OF_YEAR -> wall.dayOfYear
        DAY_OF_WEEK -> wall.dayOfWeek.isoDayNumber % 7 + 1
        HOUR_OF_DAY -> wall.hour
        MINUTE -> wall.minute
        SECOND -> wall.second
        MILLISECOND -> wall.nanosecond / 1_000_000
        else -> throw IllegalArgumentException("Calendar field $field is not supported")
    }

    fun set(field: Int, value: Int) {
        var y = wall.year
        var mo = wall.month.number - 1
        var d = wall.day
        var h = wall.hour
        var mi = wall.minute
        var s = wall.second
        var ms = wall.nanosecond / 1_000_000
        when (field) {
            YEAR -> y = value
            MONTH -> mo = value
            DAY_OF_MONTH -> d = value
            DAY_OF_YEAR -> {
                mo = 0; d = value
            }
            HOUR_OF_DAY -> h = value
            MINUTE -> mi = value
            SECOND -> s = value
            MILLISECOND -> ms = value
            else -> throw IllegalArgumentException("Calendar field $field is not supported")
        }
        wall = lenient(y, mo, d, h, mi, s, ms)
    }

    fun set(year: Int, month: Int, date: Int) {
        wall = lenient(year, month, date, wall.hour, wall.minute, wall.second, wall.nanosecond / 1_000_000)
    }

    fun set(year: Int, month: Int, date: Int, hourOfDay: Int, minute: Int, second: Int) {
        wall = lenient(year, month, date, hourOfDay, minute, second, wall.nanosecond / 1_000_000)
    }

    /** Every field back to the epoch's wall clock: 1970-01-01 00:00:00.000 local. */
    fun clear() {
        wall = LocalDateTime(1970, 1, 1, 0, 0, 0, 0)
    }

    fun add(field: Int, amount: Int) {
        wall = when (field) {
            YEAR -> LocalDateTime(wall.date.plus(DatePeriod(years = amount)), wall.time)
            MONTH -> LocalDateTime(wall.date.plus(DatePeriod(months = amount)), wall.time)
            DAY_OF_MONTH, DAY_OF_YEAR, DAY_OF_WEEK -> LocalDateTime(wall.date.plus(amount, DateTimeUnit.DAY), wall.time)
            HOUR_OF_DAY -> lenient(wall.year, wall.month.number - 1, wall.day, wall.hour + amount, wall.minute, wall.second, wall.nanosecond / 1_000_000)
            MINUTE -> lenient(wall.year, wall.month.number - 1, wall.day, wall.hour, wall.minute + amount, wall.second, wall.nanosecond / 1_000_000)
            SECOND -> lenient(wall.year, wall.month.number - 1, wall.day, wall.hour, wall.minute, wall.second + amount, wall.nanosecond / 1_000_000)
            MILLISECOND -> lenient(wall.year, wall.month.number - 1, wall.day, wall.hour, wall.minute, wall.second, wall.nanosecond / 1_000_000 + amount)
            else -> throw IllegalArgumentException("Calendar field $field is not supported")
        }
    }

    companion object {
        const val YEAR = 1
        const val MONTH = 2
        const val DAY_OF_MONTH = 5
        const val DAY_OF_YEAR = 6
        const val DAY_OF_WEEK = 7
        const val HOUR_OF_DAY = 11
        const val MINUTE = 12
        const val SECOND = 13
        const val MILLISECOND = 14

        const val SUNDAY = 1
        const val MONDAY = 2
        const val TUESDAY = 3
        const val WEDNESDAY = 4
        const val THURSDAY = 5
        const val FRIDAY = 6
        const val SATURDAY = 7

        fun getInstance(): Calendar =
            Calendar(Instant.fromEpochMilliseconds(System.currentTimeMillis()).toLocalDateTime(TimeZone.currentSystemDefault()))

        /** Java's lenient field resolution: out-of-range values carry into the next unit. */
        private fun lenient(y: Int, month0: Int, d: Int, h: Int, mi: Int, s: Int, ms: Int): LocalDateTime {
            val yy = y + month0.floorDiv(12)
            val mm = month0.mod(12)
            var date = LocalDate(yy, mm + 1, 1).plus(d - 1, DateTimeUnit.DAY)
            val total = h * 3_600_000L + mi * 60_000L + s * 1_000L + ms
            val dayMs = 86_400_000L
            date = date.plus(total.floorDiv(dayMs).toInt(), DateTimeUnit.DAY)
            val tod = total.mod(dayMs)
            return LocalDateTime(date, LocalTime.fromMillisecondOfDay(tod.toInt()))
        }
    }
}

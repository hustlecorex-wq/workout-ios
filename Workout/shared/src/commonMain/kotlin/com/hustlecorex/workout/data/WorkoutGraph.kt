package com.hustlecorex.workout.data

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.hustlecorex.workout.data.db.WorkoutDatabase
import com.hustlecorex.workout.domain.DayPlan
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.addDaysIso
import com.hustlecorex.workout.domain.dayFor
import com.hustlecorex.workout.domain.dayKeyOfIso
import com.hustlecorex.workout.domain.getActivePhase
import com.hustlecorex.workout.domain.todayISO
import com.hustlecorex.workout.notify.ReminderContent
import com.hustlecorex.workout.platform.Calendar
import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.platform.System
import com.hustlecorex.workout.platform.WeeklyReminder
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlin.concurrent.Volatile

/**
 * Where the database file lives and how Room opens it: the app's Documents folder on
 * iOS, ~/.workout-desktop on the PC. Each returns Room's builder for that path.
 */
internal expect fun databaseBuilder(fileName: String): RoomDatabase.Builder<WorkoutDatabase>

/**
 * THE SERVICE LOCATOR. Two singletons and a factory, by hand.
 *
 * WHY NOT A DI FRAMEWORK
 * It would add a processor, a plugin and build time to hand out exactly two
 * objects that have exactly one implementation each and no scoping beyond "one
 * per process".
 *
 * The Context argument is kept so the call sites read as they do on Android;
 * there is only one Context on iPhone and the desktop.
 */
object WorkoutGraph {

    @Volatile private var dbRef: WorkoutDatabase? = null
    @Volatile private var repoRef: WorkoutRepository? = null
    private val lock = SynchronizedObject()

    /**
     * Double-checked locking, and the @Volatile is what makes it correct. The
     * reminder scheduler and the UI can both be the first to ask, on different
     * threads, on a cold start - which is the exact race the naive version
     * loses, and it loses it by handing out two Room instances over one file.
     */
    fun database(@Suppress("UNUSED_PARAMETER") context: Context): WorkoutDatabase {
        dbRef?.let { return it }
        return synchronized(lock) {
            dbRef ?: databaseBuilder(WorkoutDatabase.NAME)
                // Room KMP: SQLite compiled into the app (the same version on every
                // phone), queries on the IO pool.
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                // Acceptable at version 1 ONLY. See WorkoutDatabase for what has
                // to change before there is a version 2, and why forgetting is
                // the same as deleting the training history.
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
                .also { dbRef = it }
        }
    }

    fun repository(context: Context): WorkoutRepository {
        repoRef?.let { return it }
        return synchronized(lock) {
            repoRef ?: run {
                val app = context.applicationContext
                WorkoutRepository(database(app), app).also { repoRef = it }
            }
        }
    }

    /**
     * WHAT THE DAILY REMINDER SAYS, for each of the next seven fire times.
     *
     * Android built the notification at the moment the alarm fired. iOS shows a
     * local notification whose text was fixed when it was scheduled, so the text is
     * built ahead: one repeating weekly reminder per weekday, each carrying the
     * plan of its NEXT occurrence. The app rebuilds all seven every time it opens
     * or the plan changes, so the text is current whenever the app is used, and
     * the reminders keep firing even if it is not opened for a while.
     */
    suspend fun weeklyReminders(context: Context, hour: Int, minute: Int): List<WeeklyReminder> {
        val repo = repository(context)
        val now = System.currentTimeMillis()
        val today = todayISO()
        val firesToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis > now
        return (0..6).map { ahead ->
            // Today's slot has already fired: its next fire is a week from today.
            val iso = addDaysIso(today, if (ahead == 0 && !firesToday) 7 else ahead)
            val content = contentFor(context, repo, iso)
            val dayKey = dayKeyOfIso(iso)
            WeeklyReminder(
                isoWeekday = DAY_ORDER.indexOf(dayKey.wire) + 1,
                hour = hour,
                minute = minute,
                title = content.title,
                body = content.body,
                expanded = buildString {
                    append(content.body)
                    content.detail?.let { append("\n\n").append(it) }
                    if (content.alsoDue.isNotEmpty()) append("\n\nAlso today: ").append(content.alsoDue.joinToString(", "))
                },
                trainable = content.trainable,
            )
        }
    }

    private val DAY_ORDER = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
}

/** Epoch ms at local midday of an ISO date, for the phase of a future day. */
private fun middayOf(iso: String): Long {
    val p = iso.split("-")
    val c = Calendar.getInstance()
    c.clear()
    c.set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt(), 12, 0, 0)
    return c.timeInMillis
}

/**
 * THE REMINDER'S VIEW OF ONE DAY. The Android todayContent(), for any date.
 *
 * Read even on a rest day. A rest day usually still has a sauna or a run on it,
 * and suppressing the list makes the notification wrong on exactly the days it
 * is most useful - the days with nothing else to remind you.
 */
private suspend fun contentFor(context: Context, repo: WorkoutRepository, iso: String): ReminderContent {
    val program = repo.programOnce()
    val dayKey = dayKeyOfIso(iso)
    val info = runCatching { getActivePhase(program, middayOf(iso)) }.getOrNull()
    // v21: that day's Gym / Home pick, so the reminder names the twin he will train.
    VenuePrefs.load(context)
    val venue = VenuePrefs.venueOn(iso)
    val day: DayPlan? = info?.let { dayFor(program, it.phase, dayKey, it.weekInCycle, venue) }
    val alsoDue = repo.dueTodayTitles(dayKey, iso)

    return if (day == null || day.isRest) {
        ReminderContent(
            title = "Rest day",
            body = when {
                alsoDue.isEmpty() -> "Nothing scheduled today."
                alsoDue.size == 1 -> "No lifting. One thing still on today."
                else -> "No lifting. ${alsoDue.size} things still on today."
            },
            detail = null,
            // No session to open, so the Start action would go nowhere.
            trainable = false,
            alsoDue = alsoDue,
        )
    } else {
        ReminderContent(
            title = day.title,
            body = bodyLine(day),
            detail = mainLifts(day),
            trainable = true,
            alsoDue = alsoDue,
        )
    }
}

/** "Squat, hinge, calves - 7 exercises, about 52 min" */
private fun bodyLine(day: DayPlan): String {
    val count = day.exercises.size
    val noun = if (count == 1) "exercise" else "exercises"
    val tail = "$count $noun, about ${estimateMinutes(day)} min"
    val focus = day.focus?.trim()?.takeIf { it.isNotEmpty() } ?: return tail
    return "$focus - $tail"
}

/**
 * Working time, not door to door: sets multiplied by rest plus 40 seconds of
 * actual work per set. Deliberately rough - the number exists to answer "have I
 * got time for this before work", and anything more precise would be a guess
 * wearing a better suit.
 *
 * The floor of 5 is there because a two-exercise warm-up day rounds to 2 and
 * "about 2 min" reads as a bug rather than as a short day.
 */
private fun estimateMinutes(day: DayPlan): Int {
    val seconds = day.exercises.sumOf { it.sets * ((it.rest ?: 90) + 40) }
    return maxOf(5, seconds / 60)
}

/**
 * The main lifts only. This is the line that has to survive being read at 7am
 * with one eye open, so it names the two or three things the day is actually
 * about rather than listing the warm-up and the core work as equals.
 */
private fun mainLifts(day: DayPlan): String? {
    val mains = day.exercises.filter { it.kind == ExerciseKind.MAIN }.map { it.name }
    if (mains.isNotEmpty()) return mains.joinToString(", ")
    // A day with no MAIN at all (a skills or conditioning day) still has
    // something worth naming. Only the warm-up is never worth naming.
    val rest = day.exercises.filter { it.kind != ExerciseKind.WARMUP }.map { it.name }
    return rest.takeIf { it.isNotEmpty() }?.joinToString(", ")
}

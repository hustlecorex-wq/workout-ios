package com.hustlecorex.workout.notify

import com.hustlecorex.workout.data.AppScope
import com.hustlecorex.workout.data.WorkoutGraph
import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.platform.ReminderScheduler
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * THE DAILY "HERE IS TODAY'S SESSION" NOTIFICATION, iPhone edition.
 *
 * Android armed one exact alarm at a time with AlarmManager, built the text when
 * it fired, re-armed from a boot receiver and a WorkManager backstop. None of that
 * exists on iOS. What does: local notifications with a calendar trigger, delivered
 * by the system at the exact minute, through reboots and app updates, with the app
 * not running. So this schedules seven REPEATING weekly notifications, one per
 * weekday, each carrying that day's plan (WorkoutGraph.weeklyReminders), and
 * rebuilds them whenever the app opens or the reminder settings change.
 *
 * Because they repeat, a reminder can never silently stop the way an Android
 * alarm chain could: that is the job the backstop worker did there. The cost is
 * that a day far ahead shows the text from when the app was last opened.
 */
object DailyReminder {

    /** Default fire time. Overridden by whatever the user picks in Settings. */
    const val DEFAULT_HOUR = 7
    const val DEFAULT_MINUTE = 0

    private var pending: Job? = null

    /**
     * Completed by the app root once the program and the week tracker are seeded.
     * On a first launch the reminder would otherwise be built from empty tables
     * and say "Nothing scheduled" for every day of the first week.
     */
    private val seeded = CompletableDeferred<Unit>()

    fun markSeeded() {
        seeded.complete(Unit)
    }

    /** Kept so callers read as they did on Android. iOS has no channels. */
    @Suppress("UNUSED_PARAMETER")
    fun ensureChannel(context: Context) = Unit

    /** Rebuilds the seven weekly reminders at [hour]:[minute]. */
    fun schedule(context: Context, hour: Int, minute: Int) {
        val app = context.applicationContext
        pending?.cancel()
        pending = AppScope.io.launch {
            seeded.await()
            val items = runCatching { WorkoutGraph.weeklyReminders(app, hour, minute) }.getOrNull() ?: return@launch
            runCatching { ReminderScheduler.schedule(items) }
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun cancel(context: Context) {
        pending?.cancel()
        runCatching { ReminderScheduler.cancelAll() }
    }

    /** Re-arms with the saved time when the reminder is on. App start and every return to the front. */
    fun refresh(context: Context) {
        if (ReminderPrefs.enabled(context)) {
            val (h, m) = ReminderPrefs.read(context)
            schedule(context, h, m)
        } else {
            cancel(context)
        }
    }
}

/**
 * The notification's "Start" button, routed into the running app. The iOS
 * notification delegate calls [startTodayRequested]; the app root watches [startToday].
 */
object ReminderRoute {
    private val _startToday = kotlinx.coroutines.flow.MutableStateFlow(false)
    val startToday: kotlinx.coroutines.flow.StateFlow<Boolean> = _startToday

    fun startTodayRequested() {
        _startToday.value = true
    }

    fun consumed() {
        _startToday.value = false
    }
}

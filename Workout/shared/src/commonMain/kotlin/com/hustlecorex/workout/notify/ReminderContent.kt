package com.hustlecorex.workout.notify

/**
 * WHAT THE 7AM NOTIFICATION SAYS.
 *
 * This is the seam between the alarm machinery and the training data. The
 * receiver knows how to post a notification and nothing about squats; the data
 * layer knows the program and nothing about AlarmManager. Everything the
 * notification renders arrives as this one value.
 *
 * It is deliberately plain data with no Android types on it, so the whole
 * "what does today say" decision is testable without a device.
 */
data class ReminderContent(
    /** "Lower" / "Rings EVO" / "Rest day". Becomes the notification title. */
    val title: String,
    /** "Squat, hinge, calves - 7 exercises, about 52 min". The body line. */
    val body: String,
    /** Longer text for the expanded notification. Null keeps it collapsed. */
    val detail: String? = null,
    /** False on a rest day with nothing ticked - suppresses the action button. */
    val trainable: Boolean = true,
    /** Sauna, mobility, runs and anything else due today, already formatted. */
    val alsoDue: List<String> = emptyList(),
)

/** Implemented by the data layer. Called on a background thread, never the main one. */
fun interface TodayProvider {
    fun today(): ReminderContent
}

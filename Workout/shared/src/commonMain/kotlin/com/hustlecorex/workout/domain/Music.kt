package com.hustlecorex.workout.domain

/**
 * MUSIC OR SILENCE, ONE RULE PER SESSION (v28, 2026-11-04).
 *
 * His first ask: no relying on music to train, for mental resilience, with a
 * red or green music icon on every session and Spotify blocked while a red one
 * runs. The reasoning and the sources are in docs/v28-music.md.
 *
 * SAME DAY, HIS CHANGE: EVERY LIFTING DAY IS GREEN. He asked whether silence
 * would cost him results and what top athletes do. Music gives a small boost on
 * hard and high-rep sets, and most top lifters train with it, while skill work,
 * combat and competition run without it. So the five gym days (and their home
 * twins) allow music for the whole session, and the rest stay silent. An
 * activity is silent when any of these holds:
 *
 *   1. it is a skill or technique (a combat drill, a stretch), where music
 *      takes attention the work needs, or covers a sound the work uses (his own
 *      breathing). v31, HIS CHANGE: jump rope is green, he wants a beat for it;
 *   2. discomfort is the point (the sauna, the all-out 1 km);
 *   3. it is a number compared over time (the 1 km), which only compares when
 *      the conditions never change;
 *   4. music changes the work itself (a beat pulls an easy run's pace up).
 *
 * Green means allowed, never required. A lifting day's rule follows its DAY, so
 * the home twin gets the same rule as the gym day.
 */
enum class Music { ALLOWED, OFF }

data class MusicCall(val music: Music, val why: String) {
    val allowed: Boolean get() = music == Music.ALLOWED
    val headline: String get() = if (allowed) "Music allowed" else "No music"
    /** What the app does about it, under the reason. */
    val effect: String
        get() = if (allowed) "Your call. Allowed, never required."
        else "Spotify pauses the moment it starts while this session is open."
}

private fun off(why: String) = MusicCall(Music.OFF, why)
private fun allowed(why: String) = MusicCall(Music.ALLOWED, why)

private val DAY_MUSIC: Map<DayKey, MusicCall> = mapOf(
    DayKey.MONDAY to allowed(
        "Music helps you push the hard sets, and most top lifters train with it. " +
            "If it throws off your handstand or back lever, turn it down for those.",
    ),
    DayKey.WEDNESDAY to allowed(
        "Music helps on the heavy pull-ups and dips. On a max test week, do the test the same way every time, " +
            "with music or without, so the numbers compare.",
    ),
    DayKey.THURSDAY to allowed(
        "High-rep leg sets are where music helps the most.",
    ),
    DayKey.FRIDAY to allowed(
        "Music helps on the presses and pulldowns. The 1 km after it stays silent, so its time compares week to week.",
    ),
    DayKey.SATURDAY to allowed(
        "Music helps on the heavy hinge and leg work. If it throws off your muscle-up or front lever, turn it down for those.",
    ),
)

private val DEFAULT_OFF = off("No music by default. Train with nothing in your ears.")

// v31, his call: jump rope allows music. A beat helps the rhythm. If a trick falls apart, turn it down for that one.
private val ROPE = allowed(
    "Music is fine here and a beat can help your rhythm. The tap of the rope on the floor is still your timing, so turn it down if a trick falls apart.",
)
private val BOXING = off(
    "Breathe out on every strike and listen to it. Your own feet set the rhythm, not a song's beat.",
)
private val MUAY_THAI = off(
    "Technique, pads and drills. You need to hear your coach or partner and your own breathing. Nobody fights with earbuds in.",
)
private val NECK = off(
    "Slow, strict reps on the one muscle you can never afford to strain. Ten minutes of full attention.",
)
private val SAUNA = off(
    "Sitting in the heat with only your thoughts is the training. Most earbuds are rated to 35 °C and a sauna runs 70 to 100 °C.",
)
// v35, his call: mobility allows music. Keep it low enough to hear your breathing, and turn it down if a stretch pulls you past where it stops.
private val MOBILITY = allowed(
    "Music is fine for the stretches and the slow work. Keep it low enough to hear your breathing, and stop where each stretch stops even if the song tells you to go on.",
)
private val EASY_RUN = off(
    "A song's beat pulls your pace up without you noticing, and this run has to stay easy. Your breathing is the gauge: if you cannot talk, slow down. " +
        "Thirty minutes with only your thoughts is the resilience training you asked for.",
)
private val ONE_KM = off(
    "You compare this time week to week, so the conditions have to stay the same, and that means no music. Push the last 300 m on your own.",
)

/** A lifting day, gym or home twin. */
fun musicForDay(key: DayKey): MusicCall = DAY_MUSIC[key] ?: DEFAULT_OFF

/** A week-tracker item, by its kind and title (Seeds.kt). */
fun musicForActivity(kind: String, title: String): MusicCall = when (kind) {
    "rope" -> ROPE
    "boxing" -> if (title.contains("muay", ignoreCase = true)) MUAY_THAI else BOXING
    "neck" -> NECK
    "sauna" -> SAUNA
    // "posture" was the daily Neck & Posture routine until v34, now part of Mobility.
    "mobility", "posture" -> MOBILITY
    "run" -> if (title.contains("1 km", ignoreCase = true)) ONE_KM else EASY_RUN
    else -> DEFAULT_OFF
}

/** A live session: a routine follows its activity, a lifting day its day. */
fun musicForSession(s: ActiveSession): MusicCall = when (s.routineId) {
    null -> musicForDay(s.dayKey)
    else -> musicForActivity(s.routineId, s.title)
}

/** Every day with music allowed: all five lifting days. */
val MUSIC_DAYS: Set<DayKey> get() = DAY_MUSIC.filterValues { it.allowed }.keys

// ─── The block ────────────────────────────────────────────────────────────

/**
 * ONE REASON SPOTIFY IS BLOCKED. Several can be open at once (a lifting day
 * still minimised while a timer runs), keyed by where they came from:
 * "session" (a live lifting day or routine), "timer", "rope". Each one ends on
 * its own: when the session closes, or at `until` if it never does, so a crash
 * can never leave Spotify blocked for good.
 */
data class MusicHold(val key: String, val label: String, val until: Long, val since: Long)

/** The hold that names the block right now: the newest one still open. */
fun activeHold(holds: Collection<MusicHold>, now: Long): MusicHold? =
    holds.filter { it.until > now }.maxByOrNull { it.since }

/** A hold refreshed with the same label keeps its start, so the newest-wins order holds still. */
fun renewHold(old: MusicHold?, key: String, label: String, minutes: Int, now: Long): MusicHold =
    MusicHold(
        key = key,
        label = label,
        until = now + minutes * 60_000L,
        since = if (old != null && old.label == label && old.until > now) old.since else now,
    )

/** Stored as "until|since|label", one line per key. Null for anything unreadable. */
fun encodeHold(h: MusicHold): String = "${h.until}|${h.since}|${h.label}"

fun decodeHold(key: String, s: String?): MusicHold? {
    if (s == null) return null
    val parts = s.split('|', limit = 3)
    if (parts.size != 3) return null
    val until = parts[0].toLongOrNull() ?: return null
    val since = parts[1].toLongOrNull() ?: return null
    return MusicHold(key, parts[2], until, since)
}

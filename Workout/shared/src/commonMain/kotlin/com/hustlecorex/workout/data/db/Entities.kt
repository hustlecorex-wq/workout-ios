package com.hustlecorex.workout.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.hustlecorex.workout.domain.ActivityLog

/**
 * THE TABLES. Local storage is the source of truth, not a cache of the
 * dashboard.
 *
 * That is the whole design constraint: a gym basement has no signal, so every
 * screen has to render and every set has to save with the radio off. Nothing in
 * here has a "pending fetch" state and no read can fail for network reasons,
 * because there is no network in the read path at all.
 *
 * TWO THINGS ARE DELIBERATELY NOT STORED, inherited from server/api/cardio.ts
 * and kept for the same reason: running PACE and rope JUMPS PER MINUTE. Both
 * are a division of two columns that are already here. Storing a derived number
 * lets it drift out of step with the numbers it came from, and then nothing can
 * say which of the two is the lie. Derive at read time, always.
 *
 * THE TEMPLATE / HISTORY SPLIT (ActivityTemplateEntity vs CompletionEntity) is
 * the other load-bearing shape. The template is "a sauna every Wednesday". The
 * completion is "the sauna on Wednesday the 3rd". Keeping them apart is what
 * lets the tracker work backwards: ticking a missed day writes a row dated to
 * that day, and editing or re-seeding the template afterwards can never rewrite
 * what was already done.
 */

// ─── The lifting log ──────────────────────────────────────────────────────

/**
 * One finished workout. `date` is indexed because every read is either "most
 * recent first" or "since a date" - the progress charts, the trend index and
 * the per-set history lookup all scan by date and nothing scans by id.
 *
 * `synced` is for a future push to app.hustlecorex.com and is false for
 * everything written here. It exists now rather than later because adding a
 * column to a table holding real training history means a migration, and this
 * app is explicitly on fallbackToDestructiveMigration at version 1.
 */
@Entity(
    tableName = "session_logs",
    indices = [Index(value = ["date"]), Index(value = ["synced"])],
)
data class SessionLogEntity(
    @PrimaryKey val id: String,
    /** YYYY-MM-DD, LOCAL. Never a UTC slice - see isoOf() in SessionLogic. */
    val date: String,
    val createdAt: Long,
    val activityType: String = "Workout",
    val workoutName: String,
    val phase: String? = null,
    val dayKey: String? = null,
    /** MINUTES, clamped 1..90 by finishSession(). */
    val duration: Int,
    /** List<LoggedExercise> as JSON. See Converters for why it is one column. */
    val exercisesJson: String,
    val weekInPhase: Int? = null,
    val totalInPhase: Int? = null,
    val weekInCycle: Int? = null,
    val cycleNumber: Int? = null,
    val synced: Boolean = false,
)

fun SessionLogEntity.toDomain(): ActivityLog = ActivityLog(
    id = id,
    date = date,
    createdAt = createdAt,
    activityType = activityType,
    workoutName = workoutName,
    phase = phase,
    dayKey = dayKey,
    duration = duration,
    exercises = Converters.decodeExercises(exercisesJson),
    weekInPhase = weekInPhase,
    totalInPhase = totalInPhase,
    weekInCycle = weekInCycle,
    cycleNumber = cycleNumber,
)

fun ActivityLog.toEntity(synced: Boolean = false): SessionLogEntity = SessionLogEntity(
    id = id,
    date = date,
    createdAt = createdAt,
    activityType = activityType,
    workoutName = workoutName,
    phase = phase,
    dayKey = dayKey,
    duration = duration,
    exercisesJson = Converters.encodeExercises(exercises),
    weekInPhase = weekInPhase,
    totalInPhase = totalInPhase,
    weekInCycle = weekInCycle,
    cycleNumber = cycleNumber,
    synced = synced,
)

// ─── The week around the lifting ──────────────────────────────────────────

/**
 * THE TEMPLATE. One row per item per weekday, never one "combat block" row,
 * because the tracker ticks these individually and a combined row could only
 * ever be all or nothing.
 *
 * WEEKDAY IS SUNDAY-FIRST (0 = Sunday), matching training_activities in the
 * dashboard. DayKey in the domain is MONDAY-first. They do not agree and the
 * mismatch is silent: an off-by-one here shows a Wednesday sauna on Tuesday and
 * nothing throws. Convert through DayKey.sundayFirstIndex at every boundary,
 * never by passing an ordinal straight through.
 *
 * `timeOfDay` is read but never seeded. An item belongs to a day, not an hour.
 * Rope is a Tuesday thing, not a 17:30 thing, and pinning it to a clock only
 * ever produced a to-do that looked late from 17:31.
 */
@Entity(
    tableName = "activity_templates",
    indices = [Index(value = ["weekday"]), Index(value = ["active"])],
)
data class ActivityTemplateEntity(
    @PrimaryKey val id: String,
    /** 0 = Sunday. NOT DayKey.ordinal. */
    val weekday: Int,
    /** ActivityKind.wire, kept as a String so a kind from a newer build survives a round trip. */
    val kind: String,
    val title: String,
    val timeOfDay: String = "",
    val durationMin: Int = 0,
    val note: String = "",
    val active: Boolean = true,
    /** Double, not Int, so an item can be dropped between two neighbours without renumbering the list. */
    val sortOrder: Double = 0.0,
)

/**
 * THE HISTORY. (doneOn, refId) is UNIQUE, which is what makes a re-tick replace
 * in place instead of stacking a second row behind the first. The tick is
 * addressed by (date, item) everywhere for the same reason: that is what the
 * caller has in hand. It knows which box it just cleared, not which row id
 * happens to be behind it.
 *
 * title, kind and durationMin are COPIED off the template rather than joined,
 * so renaming "Sauna" to "Sauna and cold plunge" next month does not
 * retroactively rewrite what last month's history says was done.
 */
@Entity(
    tableName = "completions",
    // One index, not two. doneOn is the leftmost column of the composite, so
    // SQLite already uses this index for a plain "everything done on the 3rd"
    // scan and a separate doneOn index would only cost writes.
    indices = [Index(value = ["doneOn", "refId"], unique = true)],
)
data class CompletionEntity(
    @PrimaryKey val id: String,
    /** YYYY-MM-DD, local. */
    val doneOn: String,
    /** The template id, or any stable string for a one-off. */
    val refId: String,
    val kind: String,
    val title: String,
    val durationMin: Int = 0,
    val note: String = "",
    val createdAt: Long,
)

// ─── Cardio ───────────────────────────────────────────────────────────────

/**
 * A run. PACE IS NOT A COLUMN and must never become one: it is durationSec /
 * distanceKm, derived at read time. Distance records come out of the same rule.
 * There is no "5k PB" row anywhere - a 5k record is the best pace held over 5km
 * by any run that went at least that far, so a 7km run at 4:30/km beats a
 * 5.1km run at 4:50/km on that line.
 */
@Entity(tableName = "runs", indices = [Index(value = ["date"])])
data class RunEntity(
    @PrimaryKey val id: String,
    val date: String,
    val distanceKm: Double,
    val durationSec: Int,
    /** easy | fast (the 1 km effort) | tempo | intervals | long | race */
    val kind: String = "easy",
    /** 1..10. Null means not recorded, which is not the same as an easy run. */
    val rpe: Int? = null,
    val avgHr: Int? = null,
    val elevationM: Int? = null,
    val route: String? = null,
    val notes: String? = null,
    val createdAt: Long,
)

/**
 * A rope session. JUMPS PER MINUTE IS NOT A COLUMN, same rule as pace: it is
 * jumps / durationSec * 60. It is also the only rope number that genuinely
 * trends, so it is the one most worth keeping honest.
 */
@Entity(tableName = "rope_sessions", indices = [Index(value = ["date"])])
data class RopeSessionEntity(
    @PrimaryKey val id: String,
    val date: String,
    /** freestyle | speed | endurance | skill */
    val kind: String = "freestyle",
    val durationSec: Int,
    /** Null means not counted. Zero would mean a session where nothing landed. */
    val jumps: Int? = null,
    /** List<String> of skill names, as JSON. */
    val skillsJson: String = "[]",
    val notes: String? = null,
    val createdAt: Long,
)

/**
 * The rope ladder. sortOrder IS the progression, not the alphabet: the list is
 * meant to be worked down in order, which is also why a partial seed slots each
 * new move into the right rung instead of onto the end.
 */
@Entity(tableName = "rope_skills", indices = [Index(value = ["sortOrder"])])
data class RopeSkillEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** beginner | intermediate | advanced */
    val difficulty: String = "beginner",
    /** cant | learning | can */
    val status: String = "cant",
    val videoUrl: String? = null,
    val description: String? = null,
    val sortOrder: Double = 0.0,
)

// ─── Single-row tables ────────────────────────────────────────────────────

/**
 * The program, one row, id "program".
 *
 * A fixed primary key rather than "the newest row" is what makes a save an
 * overwrite. Two screens saving at once both write id "program" and the loser
 * is simply overwritten, where an append-only table would leave two programs
 * behind and no rule for picking one.
 */
@Entity(tableName = "program")
data class ProgramEntity(
    @PrimaryKey val id: String = ID,
    val programJson: String,
    val updatedAt: Long,
) {
    companion object { const val ID = "program" }
}

/**
 * The workout in progress, one row, id "live". This is why closing the app
 * mid-session loses nothing.
 *
 * It is written on every set rather than on the way out, because there is no
 * reliable "app is closing" callback on Android: onStop is not guaranteed and a
 * process death gets no callback at all.
 *
 * A row here can be STALE rather than live - the phone was put down mid-session
 * and picked up the next day. WorkoutRepository.recoverLiveSession() owns that
 * decision and is the only thing that should ever resume or close one.
 */
@Entity(tableName = "live_session")
data class LiveSessionEntity(
    @PrimaryKey val id: String = ID,
    val sessionJson: String,
    val updatedAt: Long,
) {
    companion object { const val ID = "live" }
}

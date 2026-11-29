package com.hustlecorex.workout.data.db

import com.hustlecorex.workout.domain.ActiveSession
import com.hustlecorex.workout.domain.LoggedExercise
import com.hustlecorex.workout.domain.WorkoutProgram
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * THE JSON SEAM BETWEEN ROOM AND THE DOMAIN TYPES.
 *
 * The nested training structures (a program's phases -> days -> exercises, a
 * session's exercises -> sets) are stored as one JSON column rather than
 * shredded into child tables. Shredding buys queries nobody runs - nothing ever
 * asks "every set of 12 across all history" in SQL, it asks for whole sessions
 * and reasons over them in Kotlin - and costs a four-table join plus a
 * migration every time an optional field appears.
 *
 * WHY ignoreUnknownKeys MATTERS, and it is not hypothetical
 * A row written by a newer build carries fields this build has never heard of.
 * Without this flag decodeFromString THROWS on the first one, and because these
 * rows are the training history that means the whole log list disappears rather
 * than one field being ignored. That happens on a downgrade, on a reinstall
 * over an existing database, and on any row the dashboard sync writes ahead of
 * the app. The strict default turns a forwards-compatible schema change into
 * data loss.
 *
 * explicitNulls = false keeps the rows small and, more usefully, makes an
 * absent field and an explicit null decode identically - so adding a nullable
 * field later needs no migration at all.
 *
 * encodeDefaults = true is the other half of that: a field left at its default
 * is still written, so a later build that CHANGES a default reads the value
 * that was actually in force when the row was written rather than silently
 * re-interpreting old data under the new default.
 *
 * TRAP for whoever wires up the push to the dashboard (SessionLogEntity.synced):
 * enum values serialise as their KOTLIN names here (WEIGHTED, MAIN), not the
 * `wire` strings the dashboard expects. That is harmless today because the only
 * thing that syncs is exercisesJson, whose types (LoggedExercise, LoggedSet)
 * hold no enums at all. Anything carrying LoadMode, ExerciseKind, PhaseKey or
 * DayKey - so the program blob and the live session - needs an explicit
 * wire-name mapping before it goes anywhere near the API.
 */
object Converters {

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    // Explicit serializers rather than the reified helpers: the reified form
    // resolves against whatever `decodeFromString` overload is imported, and
    // getting that wrong fails at runtime with a cryptic serializer-not-found
    // rather than at compile time.
    private val exercises = ListSerializer(LoggedExercise.serializer())
    private val strings = ListSerializer(String.serializer())

    fun encodeExercises(value: List<LoggedExercise>): String =
        json.encodeToString(exercises, value)

    /**
     * Every decode here returns a fallback instead of throwing. A single
     * unreadable row must cost exactly that row: the alternative is a Flow that
     * throws on collection, which in Compose means a blank screen with no way
     * back short of clearing app data.
     */
    fun decodeExercises(raw: String): List<LoggedExercise> =
        runCatching { json.decodeFromString(exercises, raw) }.getOrDefault(emptyList())

    fun encodeStrings(value: List<String>): String = json.encodeToString(strings, value)

    fun decodeStrings(raw: String): List<String> =
        runCatching { json.decodeFromString(strings, raw) }.getOrDefault(emptyList())

    fun encodeProgram(value: WorkoutProgram): String =
        json.encodeToString(WorkoutProgram.serializer(), value)

    /** Null means "unreadable", which the repository answers with the default program. */
    fun decodeProgram(raw: String): WorkoutProgram? =
        runCatching { json.decodeFromString(WorkoutProgram.serializer(), raw) }.getOrNull()

    fun encodeSession(value: ActiveSession): String =
        json.encodeToString(ActiveSession.serializer(), value)

    /** Null means "unreadable", which the repository treats as no session in progress. */
    fun decodeSession(raw: String): ActiveSession? =
        runCatching { json.decodeFromString(ActiveSession.serializer(), raw) }.getOrNull()
}

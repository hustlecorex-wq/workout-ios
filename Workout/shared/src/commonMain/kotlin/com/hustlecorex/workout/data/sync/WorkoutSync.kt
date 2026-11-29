package com.hustlecorex.workout.data.sync

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.data.WorkoutRepository
import com.hustlecorex.workout.data.db.Converters
import com.hustlecorex.workout.domain.ActivityLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * THE TWO-WAY MIRROR BETWEEN THIS PHONE AND `healthactivity`.
 *
 * The point of it is one specific symptom: 43 real sessions sit on the server
 * and the phone had none, so every exercise opened on "First time - set a
 * baseline" and every progression suggestion was a guess with no history behind
 * it. Pulling those rows in is what makes "last time" true.
 *
 * THREE RULES, in order of how much damage breaking them does.
 *
 * 1. MERGE, NEVER WIPE. The local database is the source of truth for training
 *    because the gym has no signal. A session logged on this phone that is not
 *    on the server has to survive the sync, which means the pull upserts by id
 *    and never clears the table first. A "replace local with remote" sync would
 *    delete tonight's workout the first time it ran on a train.
 *
 * 2. PUSH BEFORE PULL. A local row that also exists remotely is the collision
 *    case. Pulling first overwrites the local edit with the server's older copy,
 *    and the push then sends that older copy back up - the edit is gone from
 *    both sides and nothing reports it. Pushing first means the server already
 *    holds this phone's version by the time the pull overwrites anything.
 *
 * 3. IDEMPOTENT ON THE ROW ID. Running this twice, or twice at once, writes the
 *    same rows twice and produces the same database. Nothing here generates an
 *    id, allocates a row, or appends.
 */
object WorkoutSync {

    /** Only these rows are this app's business. Runs and rope live elsewhere. */
    private const val WORKOUT_TYPE = "Workout"

    suspend fun run(context: Context, repo: WorkoutRepository): SyncResult =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            if (!SyncConfig.isConfigured(app)) return@withContext SyncResult.NotConfigured

            val baseUrl = SyncConfig.baseUrl(app)
            val anonKey = SyncConfig.anonKey(app)

            // Deletes go first. A workout deleted on this phone is still on the
            // server, and the pull below would put it straight back otherwise.
            // A failure here is reported with the push error and does not stop
            // the rest: the ids stay queued and the pull keeps skipping them.
            val deleteError = flushDeletes(app, baseUrl, anonKey)

            // Rule 2. A push failure is reported but does NOT abort the sync:
            // the pull is the half that fixes the empty-history symptom, and a
            // phone that cannot write - a revoked key, a table gone read-only -
            // would otherwise never receive the 43 sessions it is missing.
            var pushed = 0
            var pushError: String? = null
            try {
                pushed = push(baseUrl, anonKey, repo)
            } catch (e: SyncError) {
                pushError = e.text
            } catch (t: Throwable) {
                pushError = internalMessage(t)
            }
            if (deleteError != null) {
                pushError = listOfNotNull(pushError, "Deleting failed: $deleteError").joinToString("\n\n")
            }

            try {
                // Read AFTER the push, so this is what is genuinely still owed
                // to the server. Any row in here is a local edit the server has
                // not accepted, and the pull must not flatten it with a stale
                // remote copy. That is rule 1 applied to a row that exists on
                // both sides rather than only on one.
                val heldBack = repo.unsyncedLogs().map { it.id }.toSet()
                val pulled = pull(app, baseUrl, anonKey, repo, heldBack)
                SyncConfig.record(app, pulled = pulled, pushed = pushed, error = pushError)
                SyncResult.Ok(
                    pulled = pulled,
                    pushed = pushed,
                    heldBack = heldBack.size,
                    pushError = pushError,
                )
            } catch (e: SyncError) {
                SyncConfig.record(app, 0, pushed, e.text)
                SyncResult.Failed(e.text)
            } catch (t: Throwable) {
                val message = internalMessage(t)
                SyncConfig.record(app, 0, pushed, message)
                SyncResult.Failed(message)
            }
        }

    /**
     * Sends every queued delete. Returns null when all of them went through,
     * otherwise the reason the last failure gave. Ids leave the queue only
     * once the server has answered, so a dropped connection costs a retry,
     * never a resurrected workout.
     */
    private suspend fun flushDeletes(context: Context, baseUrl: String, anonKey: String): String? {
        var error: String? = null
        SyncConfig.pendingDeletes(context).forEach { id ->
            try {
                SupabaseClient.deleteWorkout(baseUrl, anonKey, id)
                SyncConfig.removePendingDelete(context, id)
            } catch (e: SyncError) {
                error = e.text
            } catch (t: Throwable) {
                error = internalMessage(t)
            }
        }
        return error
    }

    /** Queued deletes only, for right after a delete is tapped. Silent when not configured. */
    suspend fun flushDeletesNow(context: Context): Unit = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (!SyncConfig.isConfigured(app)) return@withContext
        flushDeletes(app, SyncConfig.baseUrl(app), SyncConfig.anonKey(app))
        Unit
    }

    /**
     * Anything that is not a SyncError is a defect on this side. Say so in those
     * words rather than blaming the network, so a real bug does not spend a
     * month being mistaken for bad wifi.
     */
    private fun internalMessage(t: Throwable): String =
        "Something went wrong inside the app: " + (t.message ?: t::class.simpleName ?: "error")

    // ── Pull ─────────────────────────────────────────────────────────────────

    /**
     * Remote rows into Room, one upsert each. Returns how many landed.
     *
     * A row that will not decode is SKIPPED, not fatal. One malformed session
     * out of a hundred must cost exactly that session: throwing here would mean
     * the whole history fails to arrive because of a single bad row, which is
     * the same failure mode Converters exists to prevent on the local side.
     */
    private suspend fun pull(
        context: Context,
        baseUrl: String,
        anonKey: String,
        repo: WorkoutRepository,
        heldBack: Set<String>,
    ): Int {
        val rows = SupabaseClient.fetchWorkouts(baseUrl, anonKey)
        var written = 0
        rows.forEach { row ->
            if (row.id in heldBack) return@forEach
            // Re-read per row, not once: a delete tapped while this pull is
            // running must not be undone by the row being written back.
            if (row.id in SyncConfig.pendingDeletes(context)) return@forEach
            val log = decode(row) ?: return@forEach
            // synced = true: a row that came DOWN from the server is by
            // definition already on it, so marking it unsynced would push the
            // whole history straight back up on the next run.
            repo.saveSyncedLog(log)
            written++
        }
        return written
    }

    /**
     * One remote row into an ActivityLog, or null when it is not readable.
     *
     * TWO SHAPE FIXES HAPPEN HERE and nowhere else.
     *
     * THE ID. Verified against the live table: not one of the 43 rows carries an
     * `id` inside its `data` object - the id exists only as the row's own
     * column. ActivityLog.id is non-null with no default, so decoding `data`
     * straight would throw MissingFieldException on every single row. The id is
     * injected first, which is also what makes the sync idempotent: the row id
     * becomes the primary key in Room, so a second pull overwrites rather than
     * appends.
     *
     * THE LEGACY preWorkout / postWorkout ROWS. Three of the 43 predate the
     * single `exercises` array and carry two arrays of the same shape instead,
     * one for the warm-up and one for the work after it. ActivityLog has no such
     * fields and logExercises() does not fall back to them, so without this
     * those three sessions import with zero exercises - present in the history
     * list, invisible to every "last time" lookup, which is the worst of both
     * states because nothing looks broken. They are concatenated in the order
     * they were done. `exercises` present but EMPTY takes the same path as
     * absent: an empty array is what a partially written legacy row looks like,
     * and preferring it would throw the real sets away.
     */
    internal fun decode(row: RemoteRow): ActivityLog? {
        val src = row.data

        // Defensive, not redundant. The server-side filter already restricts to
        // workouts, but a wrong filter would import runs and saunas as lifting
        // sessions, and that corruption is invisible until a progression
        // suggestion quotes a sauna.
        val type = runCatching { src["activityType"]?.jsonPrimitive?.content }.getOrNull()
        if (type != null && type != WORKOUT_TYPE) return null

        val patched = HashMap<String, JsonElement>(src)
        patched["id"] = JsonPrimitive(row.id)

        if (isEmptyArray(patched["exercises"])) {
            val legacy = ArrayList<JsonElement>()
            elementsOf(src["preWorkout"], legacy)
            elementsOf(src["postWorkout"], legacy)
            if (legacy.isEmpty()) {
                // Neither shape has anything in it. A session with no exercises
                // at all is still a session that happened, so it is kept rather
                // than dropped - the duration and the date are real.
                patched["exercises"] = JsonArray(emptyList())
            } else {
                patched["exercises"] = JsonArray(legacy)
            }
        }

        // decodeFromJsonElement rather than a re-serialise round trip. Converters
        // .json is the same lenient instance Room decodes with -
        // ignoreUnknownKeys is what lets the legacy rows' mainWorkoutName and
        // mainWorkoutCompleted through without throwing, and explicitNulls =
        // false is what makes the 29 rows with no weekInPhase decode as null
        // rather than as a missing field.
        return runCatching {
            Converters.json.decodeFromJsonElement(ActivityLog.serializer(), JsonObject(patched))
        }.getOrNull()
    }

    private fun isEmptyArray(element: JsonElement?): Boolean {
        if (element == null) return true
        val arr = runCatching { element.jsonArray }.getOrNull() ?: return true
        return arr.isEmpty()
    }

    private fun elementsOf(element: JsonElement?, into: MutableList<JsonElement>) {
        val arr = runCatching { element?.jsonArray }.getOrNull() ?: return
        into.addAll(arr)
    }

    // ── Push ─────────────────────────────────────────────────────────────────

    /**
     * Everything Room still owes the server, upserted and then marked.
     *
     * markLogSynced runs PER ROW after the upsert that carried it, not once at
     * the end over the whole batch. A chunk that fails mid-push then leaves the
     * rows it did not carry still unsynced, and the next run retries exactly
     * those. Marking the batch optimistically would lose a session to a dropped
     * connection with nothing left to say it was ever owed.
     *
     * The `id` field is STRIPPED from the payload object. The server keeps the
     * id in its own column and none of the 43 existing rows carries it inside
     * `data`, so writing it there would make this app's rows the odd shape out
     * and break any consumer that trusts the column.
     */
    private suspend fun push(baseUrl: String, anonKey: String, repo: WorkoutRepository): Int {
        val owed = repo.unsyncedLogs()
        if (owed.isEmpty()) return 0

        var sent = 0
        // One request per row rather than one for the batch. The trade is real:
        // a backlog of 40 sessions is 40 round trips instead of one. It buys the
        // guarantee above, and a backlog that size only happens once, on the
        // first sync after a stretch offline.
        owed.forEach { log ->
            val payload = encodeForServer(log) ?: return@forEach
            SupabaseClient.upsertRows(baseUrl, anonKey, listOf(log.id to payload))
            repo.markLogSynced(log.id)
            sent++
        }
        return sent
    }

    private fun encodeForServer(log: ActivityLog): JsonObject? {
        val encoded = runCatching {
            Converters.json.encodeToJsonElement(ActivityLog.serializer(), log)
        }.getOrNull() ?: return null
        val obj = runCatching { encoded as JsonObject }.getOrNull() ?: return null
        return JsonObject(obj.filterKeys { it != "id" })
    }
}

/**
 * WHAT HAPPENED, in a shape the UI can state out loud.
 *
 * The split that matters is Failed versus Ok-with-a-pushError. Failed means
 * nothing came down and the history is still whatever it was. Ok with a
 * pushError means the history arrived but this phone could not send its own
 * sessions up, which is a completely different next action and must not be
 * reported as a failed sync.
 */
sealed interface SyncResult {

    /** Something to put on screen, already in plain words. */
    val message: String

    /** No URL or key saved. Not an error - the app is meant to work like this. */
    object NotConfigured : SyncResult {
        override val message: String = "Sync is not set up. The app is running fully local."
    }

    data class Ok(
        val pulled: Int,
        val pushed: Int,
        /** Local rows skipped by the pull because they are still owed upwards. */
        val heldBack: Int,
        /** Null when the push worked. The reason in words when it did not. */
        val pushError: String?,
    ) : SyncResult {
        override val message: String
            get() {
                val parts = ArrayList<String>(3)
                parts.add(if (pulled == 1) "Pulled 1 session" else "Pulled $pulled sessions")
                if (pushed > 0) {
                    parts.add(if (pushed == 1) "pushed 1" else "pushed $pushed")
                }
                if (heldBack > 0) {
                    parts.add(
                        if (heldBack == 1) {
                            "1 still waiting to go up"
                        } else {
                            "$heldBack still waiting to go up"
                        },
                    )
                }
                val head = parts.joinToString(", ") + "."
                return if (pushError == null) head else "$head\n\nSending up failed: $pushError"
            }
    }

    data class Failed(val reason: String) : SyncResult {
        override val message: String get() = reason
    }
}

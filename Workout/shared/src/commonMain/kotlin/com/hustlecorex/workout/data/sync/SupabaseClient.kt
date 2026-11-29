package com.hustlecorex.workout.data.sync

import com.hustlecorex.workout.data.db.Converters
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.hustlecorex.workout.platform.Http
import com.hustlecorex.workout.platform.NetFailure
import com.hustlecorex.workout.platform.ParsedUrl
import com.hustlecorex.workout.platform.platformName
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * THE TWO CALLS THIS APP MAKES AGAINST POSTGREST, and nothing else.
 *
 * One GET to read the workout history out of `healthactivity`, one POST to push
 * sessions trained on this phone back up. There is no auth flow, no realtime
 * socket and no second table, because the phone is the source of truth for
 * training and the server is the other half of a two-way mirror, not the
 * authority.
 *
 * WHY PLAIN HTTP AND NOT THE SUPABASE SDK
 * Two JSON calls, neither concurrent, neither streaming, the whole history
 * about 60 kB. The Android app used HttpURLConnection; the iPhone port goes
 * through platform/Http.kt (Ktor, NSURLSession underneath) with the same
 * requests, headers and error messages.
 *
 * EVERY FAILURE HAS TO SAY WHAT TO DO
 * "Network error" is not a message. A wrong key, a wrong project URL, a phone
 * with no signal and a server that is not PostgREST at all are FOUR different
 * next actions, and this app is the only thing in a position to tell them
 * apart. SyncError.kind carries which one it was and the message says the next
 * action in plain words, because the person reading it is standing in a gym.
 */
class SyncError(
    val kind: Kind,
    message: String,
    val httpStatus: Int = 0,
    /** PostgREST's own `code`, e.g. 42P01 for a missing table. Null when absent. */
    val serverCode: String? = null,
) : Exception(message) {

    enum class Kind {
        /** The address itself is not usable. Nothing was sent. */
        BAD_URL,

        /** Nothing was configured. Not a failure, just not set up. */
        NOT_CONFIGURED,

        /** DNS, no route, refused, TLS. The request never got an answer. */
        NETWORK,

        /** An answer was promised and never arrived. */
        TIMEOUT,

        /** Something answered, but it was not a PostgREST endpoint. */
        NOT_POSTGREST,

        /** 401. The anon key is wrong, truncated, or from another project. */
        BAD_KEY,

        /** 403. The key is real but the table is not reachable with it. */
        FORBIDDEN,

        /** 404 on the table. Right server, wrong table name or wrong project. */
        NO_TABLE,

        /** Anything else PostgREST said no to. */
        SERVER,
    }

    /** Never null, unlike Throwable.message. Safe to put straight on screen. */
    val text: String get() = message ?: "Something went wrong during sync."
}

/**
 * One row of `healthactivity` as it comes off the wire.
 *
 * THE ID IS THE COLUMN, NOT A FIELD IN THE PAYLOAD. Checked against the live
 * table: not one of the 43 rows carries an `id` inside its `data` object, so a
 * decode straight into ActivityLog throws on the missing field. WorkoutSync
 * injects this id before decoding, and that is the only place the two halves
 * get joined back together.
 *
 * updatedAt is the SERVER's clock and is kept even though nothing resolves
 * conflicts with it yet. It is the column the pull is ordered by, and it is the
 * only timestamp here that is not the phone's own - ActivityLog.createdAt was
 * written by whichever device logged the session.
 */
data class RemoteRow(
    val id: String,
    val data: JsonObject,
    val updatedAt: String?,
)

object SupabaseClient {

    private const val TABLE = "healthactivity"

    /**
     * POSTGREST CAPS ANY RESPONSE AT 1000 ROWS whatever limit is asked for, so
     * a single GET silently truncates the moment the history passes a thousand
     * sessions and nothing reports it. 43 rows today makes that about twenty
     * years away, which is exactly the kind of deadline that arrives with no
     * warning attached. The loop below pages until a short page comes back.
     */
    private const val PAGE_SIZE = 1000

    /**
     * A stop on the paging loop. A server that keeps answering with full pages
     * forever - a bad offset implementation behind a proxy, say - would
     * otherwise spin until the process is killed, on a phone, on mobile data.
     */
    private const val MAX_PAGES = 50

    /** Rows per POST. Keeps one bad body from being a megabyte of retry. */
    private const val PUSH_CHUNK = 100

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    /** The hosts allowed to be plain http. Everything else must be https. */
    private val CLEARTEXT_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")

    // ── Base URL ─────────────────────────────────────────────────────────────

    /**
     * Turn what he typed into an origin the REST path hangs off.
     *
     * Forgiving about the unambiguous mistakes - a missing scheme, a trailing
     * slash, a "/rest/v1" left on the end by someone who copied the address out
     * of a Supabase docs snippet rather than the project settings page - and
     * refuses everything else with a sentence rather than building a URL that
     * 404s later and looks like a broken table.
     */
    fun normaliseBaseUrl(raw: String): String {
        var s = raw.trim()
        if (s.isEmpty()) {
            throw SyncError(
                SyncError.Kind.BAD_URL,
                "Type the project URL first. It looks like https://yourproject.supabase.co",
            )
        }
        if (!s.contains("://")) s = "https://$s"

        val url = ParsedUrl.parse(s) ?: throw SyncError(
            SyncError.Kind.BAD_URL,
            "\"${raw.trim()}\" is not a web address. It should look like " +
                "https://yourproject.supabase.co",
        )

        val scheme = url.protocol.lowercase()
        val host = url.host.lowercase()
        if (host.isEmpty()) {
            throw SyncError(
                SyncError.Kind.BAD_URL,
                "That address has no host in it. It should look like " +
                    "https://yourproject.supabase.co",
            )
        }
        if (scheme != "https" && scheme != "http") {
            throw SyncError(
                SyncError.Kind.BAD_URL,
                "Only https:// works here. \"$scheme://\" is not something this app can talk to.",
            )
        }
        if (scheme == "http" && host !in CLEARTEXT_HOSTS) {
            throw SyncError(
                SyncError.Kind.BAD_URL,
                "Use https:// for $host. The key is sent on every request and this build will " +
                    "only put it on an encrypted connection.",
            )
        }

        var path = url.path.trimEnd('/')
        // The paste mistake worth fixing rather than reporting: the request
        // already adds /rest/v1, so a base that ends in it produces
        // /rest/v1/rest/v1/healthactivity and a 404 that reads like a missing
        // table rather than a doubled path.
        if (path.endsWith("/rest/v1")) path = path.dropLast(8)
        if (path.endsWith("/rest")) path = path.dropLast(5)

        val port = if (url.port == -1) "" else ":${url.port}"
        return "$scheme://$host$port$path"
    }

    // ── Read ─────────────────────────────────────────────────────────────────

    /**
     * Every workout row on the server, oldest page first, paged past the cap.
     *
     * THE ORDER HAS A PRIMARY-KEY TIEBREAK ON PURPOSE. Offset paging is only
     * correct over a TOTAL order, and updated_at on its own is not one: two rows
     * written in the same transaction share a timestamp, and the database is
     * then free to return them in either order on either page, which silently
     * drops one row and duplicates another across a page boundary. Adding id
     * makes the sort total and the paging exact.
     *
     * The activityType filter is percent-encoded rather than written literally.
     * `data->>activityType` reads fine in a browser bar, but the raw `>` in a
     * query string is what a strict proxy or a hardened HttpURLConnection build
     * rejects, and it rejects it as a 400 that looks like a bad filter.
     */
    suspend fun fetchWorkouts(baseUrl: String, anonKey: String): List<RemoteRow> {
        val out = ArrayList<RemoteRow>()
        var page = 0
        while (page < MAX_PAGES) {
            val offset = page * PAGE_SIZE
            val query = "select=id,data,updated_at" +
                "&data-%3E%3EactivityType=eq.Workout" +
                "&order=updated_at.desc,id.asc" +
                "&limit=$PAGE_SIZE&offset=$offset"
            val body = request(baseUrl, anonKey, "/rest/v1/$TABLE?$query", "GET", null)

            val rows = parseArray(body, baseUrl)
            rows.forEach { element ->
                val obj = runCatching { element.jsonObject }.getOrNull() ?: return@forEach
                val id = runCatching { obj["id"]?.jsonPrimitive?.content }.getOrNull().orEmpty()
                // A row with no id cannot be keyed, and an unkeyed row is the
                // one thing that would import as a duplicate on every sync.
                if (id.isEmpty()) return@forEach
                val data = runCatching { obj["data"]?.jsonObject }.getOrNull() ?: return@forEach
                val updated = runCatching { obj["updated_at"]?.jsonPrimitive?.content }.getOrNull()
                out.add(RemoteRow(id = id, data = data, updatedAt = updated))
            }

            // A short page is the last page. Asking again would cost a round
            // trip to be told the same thing.
            if (rows.size < PAGE_SIZE) return out
            page++
        }
        return out
    }

    // ── Write ────────────────────────────────────────────────────────────────

    /**
     * Upsert whole rows by primary key. `resolution=merge-duplicates` is what
     * turns POST into an upsert rather than a 409 on every row that already
     * exists, which is the normal case on a re-push.
     *
     * WHY THE WHOLE ROW AND NOT A PATCH: a PostgREST upsert is an
     * insert-on-conflict, so Postgres validates the complete tuple against
     * every NOT NULL column before the update branch is ever reached. A partial
     * body fails on columns the caller never intended to touch. Checked against
     * the live table: id is the only NOT NULL column and it is always sent.
     *
     * updated_at is sent explicitly with its UTC offset. The default now() only
     * fires on the insert branch, so without this an edited session pushed a
     * second time would keep the timestamp of its first write and read as
     * older than it is. This is an INSTANT, not a calendar day, which is why an
     * offset-carrying stamp is correct here and would be wrong for
     * ActivityLog.date - that one is a LOCAL day and is never built from UTC.
     */
    suspend fun upsertRows(baseUrl: String, anonKey: String, rows: List<Pair<String, JsonObject>>) {
        if (rows.isEmpty()) return
        val stamp = JsonPrimitive(nowWithOffset())
        rows.chunked(PUSH_CHUNK).forEach { chunk ->
            val payload = JsonArray(
                chunk.map { (id, data) ->
                    JsonObject(
                        mapOf(
                            "id" to JsonPrimitive(id),
                            "data" to data,
                            "updated_at" to stamp,
                        ),
                    )
                },
            )
            request(
                baseUrl = baseUrl,
                anonKey = anonKey,
                path = "/rest/v1/$TABLE",
                method = "POST",
                body = payload.toString(),
            )
        }
    }

    /**
     * Deletes ONE workout row, by id, and nothing else.
     *
     * The id must be a plain token. A DELETE whose filter is malformed can
     * match far more than one row, so anything that is not letters, digits,
     * hyphens or underscores is refused before a request exists. The
     * activityType filter rides along too, so even a correct id can only ever
     * remove a workout, never a run or a sauna row that shares the table.
     */
    suspend fun deleteWorkout(baseUrl: String, anonKey: String, id: String) {
        if (!SAFE_ID.matches(id)) {
            throw SyncError(SyncError.Kind.SERVER, "Refused to delete a session with an unexpected id.")
        }
        // SAFE_ID admits only characters that need no percent-encoding.
        val query = "id=eq." + id +
            "&data-%3E%3EactivityType=eq.Workout"
        request(baseUrl, anonKey, "/rest/v1/$TABLE?$query", "DELETE", null)
    }

    /** Every id in the live table today: 20-hex web ids, UUIDs and ex_ ids. */
    private val SAFE_ID = Regex("^[A-Za-z0-9_-]{4,64}$")

    /**
     * yyyy-MM-ddTHH:mm:ss.SSS+02:00. XXX rather than Z so the offset carries a
     * colon, which is the spelling every timestamptz parser accepts without
     * argument. ASCII digits always, because a stamp with Arabic-Indic digits is
     * one Postgres cannot read. Java's XXX prints "Z" for a zero offset, so does this.
     */
    private fun nowWithOffset(): String {
        val now = Clock.System.now()
        val zone = TimeZone.currentSystemDefault()
        val t = now.toLocalDateTime(zone)
        fun two(n: Int) = n.toString().padStart(2, '0')
        val offsetSec = zone.offsetAt(now).totalSeconds
        val offset = if (offsetSec == 0) "Z" else {
            val a = kotlin.math.abs(offsetSec)
            (if (offsetSec < 0) "-" else "+") + two(a / 3600) + ":" + two(a % 3600 / 60)
        }
        return t.year.toString().padStart(4, '0') + "-" + two(t.month.ordinal + 1) + "-" + two(t.day) +
            "T" + two(t.hour) + ":" + two(t.minute) + ":" + two(t.second) + "." +
            (t.nanosecond / 1_000_000).toString().padStart(3, '0') + offset
    }

    // ── The wire ─────────────────────────────────────────────────────────────

    private class RawResponse(val status: Int, val body: String)

    private suspend fun transport(
        url: String,
        host: String,
        anonKey: String,
        method: String,
        body: String?,
    ): RawResponse {
        // Both headers, every request. PostgREST reads `apikey` to pick the
        // role and the Bearer token to authenticate it, and Supabase's
        // gateway rejects a request carrying only one of the two.
        val headers = LinkedHashMap<String, String>()
        headers["apikey"] = anonKey
        headers["Authorization"] = "Bearer $anonKey"
        headers["Accept"] = "application/json"
        headers["User-Agent"] = "HustleCorexWorkout/1.0 ($platformName)"
        if (body != null) {
            headers["Content-Type"] = "application/json; charset=utf-8"
            // merge-duplicates is the upsert. return=minimal keeps the
            // server from echoing every row back, which on a first push of
            // a whole history is the difference between a few hundred bytes
            // and the entire payload twice.
            headers["Prefer"] = "resolution=merge-duplicates,return=minimal"
        }
        try {
            val r = Http.request(method, url, headers, body, timeoutMs = READ_TIMEOUT_MS.toLong())
            return RawResponse(r.status, r.body)
        } catch (e: Http.HttpFailure) {
            throw when (e.kind) {
                NetFailure.TIMEOUT -> SyncError(
                    SyncError.Kind.TIMEOUT,
                    "$host did not answer within 30 seconds. Your training is all saved on this " +
                        "phone either way - try again when the signal is better.",
                )
                NetFailure.NO_HOST -> SyncError(
                    SyncError.Kind.NETWORK,
                    "Could not find $host. Check the project URL for a typo, and check the phone " +
                        "is online.",
                )
                NetFailure.TLS -> SyncError(
                    SyncError.Kind.NETWORK,
                    "The secure connection to $host failed. If you are on gym or hotel wifi, its " +
                        "sign-in page is probably intercepting the request - open a browser, accept " +
                        "it, then sync again.",
                )
                NetFailure.REFUSED -> SyncError(
                    SyncError.Kind.NETWORK,
                    "$host refused the connection. If that is a dev server, check it is running.",
                )
                NetFailure.OFFLINE, NetFailure.OTHER -> SyncError(
                    SyncError.Kind.NETWORK,
                    "Could not reach $host. Check the phone is online, then sync again." +
                        (e.cause?.message?.let { "\n\n($it)" } ?: ""),
                )
            }
        }
    }

    /**
     * One response body out, or one SyncError thrown with the next action in it.
     */
    private suspend fun request(
        baseUrl: String,
        anonKey: String,
        path: String,
        method: String,
        body: String?,
    ): String {
        if (baseUrl.isEmpty() || anonKey.isEmpty()) {
            throw SyncError(
                SyncError.Kind.NOT_CONFIGURED,
                "No project URL and key saved yet. Open Settings and fill in the Sync section.",
            )
        }

        val url = baseUrl + path
        val parsed = ParsedUrl.parse(url) ?: throw SyncError(
            SyncError.Kind.BAD_URL,
            "The saved project URL is not usable any more. Open Settings and set it again.",
        )

        val host = parsed.host.ifEmpty { baseUrl }
        val response = transport(url, host, anonKey, method, body)
        if (response.status in 200..299) return response.body

        // PostgREST answers an error as a JSON object with message, hint and a
        // Postgres code. Anything else on the error path means the request never
        // reached PostgREST: a proxy, a login wall, or a project that is paused
        // and serving its own holding page.
        val detail = runCatching { Converters.json.parseToJsonElement(response.body).jsonObject }
            .getOrNull()
        val serverMessage = runCatching { detail?.get("message")?.jsonPrimitive?.content }
            .getOrNull().orEmpty().trim()
        val hint = runCatching { detail?.get("hint")?.jsonPrimitive?.content }
            .getOrNull().orEmpty().trim()
        val code = runCatching { detail?.get("code")?.jsonPrimitive?.content }
            .getOrNull()?.trim()?.ifEmpty { null }

        if (detail == null) {
            throw SyncError(
                SyncError.Kind.NOT_POSTGREST,
                "$host answered ${response.status}, and not with JSON. That is usually a proxy or " +
                    "a paused project in front of the database rather than the database itself. " +
                    "Check the project is running in Supabase.",
                response.status,
            )
        }

        val kind = when {
            response.status == 401 -> SyncError.Kind.BAD_KEY
            response.status == 403 -> SyncError.Kind.FORBIDDEN
            response.status == 404 -> SyncError.Kind.NO_TABLE
            else -> SyncError.Kind.SERVER
        }

        val text = when (kind) {
            SyncError.Kind.BAD_KEY ->
                "$host rejected the key. Copy the anon public key again from the Supabase " +
                    "project API settings - a truncated paste and a key from a different " +
                    "project both land here."
            SyncError.Kind.FORBIDDEN ->
                "The key is valid but it is not allowed to read $TABLE. Row level security is " +
                    "on for that table, or the anon role has not been granted it." +
                    (serverMessage.takeIf { it.isNotEmpty() }?.let { "\n\n($it)" } ?: "")
            SyncError.Kind.NO_TABLE ->
                "$host has no $TABLE table reachable over REST. Either this is the wrong project, " +
                    "or PostgREST has not reloaded its schema cache since the table was created."
            else -> {
                val tail = listOf(serverMessage, hint).filter { it.isNotEmpty() }.joinToString(" ")
                if (tail.isNotEmpty()) {
                    "The database refused the request (${response.status}): $tail"
                } else {
                    "The database refused the request (${response.status})."
                }
            }
        }

        throw SyncError(kind, text, response.status, code)
    }

    /**
     * A GET that succeeded but did not return an array means the address points
     * at something that is not this table - most often a project's own web page
     * answering 200 for every path.
     */
    private fun parseArray(raw: String, baseUrl: String): JsonArray {
        val element = runCatching { Converters.json.parseToJsonElement(raw) }.getOrNull()
        if (element is JsonArray) return element
        throw SyncError(
            SyncError.Kind.NOT_POSTGREST,
            "$baseUrl answered, but not with a list of rows. Check the project URL points at " +
                "the Supabase project itself, not at the dashboard or a proxy in front of it.",
        )
    }
}

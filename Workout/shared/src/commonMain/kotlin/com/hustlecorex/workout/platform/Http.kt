package com.hustlecorex.workout.platform

import io.ktor.client.HttpClient
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent

/**
 * THE ONE HTTP CALL, for every network write and read the app makes (Supabase,
 * the dashboard API, Tick, the Body app). Replaces HttpURLConnection: Ktor with the
 * Darwin engine (NSURLSession) on iPhone and the JDK client on the desktop.
 *
 * Never throws on an HTTP status: the caller gets the status and the body and
 * decides, the way the Android code read responseCode. It throws only when no
 * answer came back at all, as [HttpFailure] with the kind of failure attached.
 */
object Http {
    private val client: HttpClient by lazy {
        HttpClient(httpEngine()) {
            expectSuccess = false
            install(HttpTimeout)
        }
    }

    class Response(val status: Int, val body: String)

    class HttpFailure(val kind: NetFailure, val host: String, cause: Throwable) :
        Exception(cause.message ?: kind.name, cause)

    suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        timeoutMs: Long = 30_000,
    ): Response {
        val host = hostOf(url)
        if (!method.equals("GET", ignoreCase = true) && !liveWritesAllowed) {
            throw IllegalStateException("Dry run on the desktop: $method $host not sent")
        }
        try {
            val response = client.request(url) {
                this.method = HttpMethod.parse(method)
                timeout {
                    requestTimeoutMillis = timeoutMs
                    socketTimeoutMillis = timeoutMs
                }
                headers.forEach { (k, v) -> if (!k.equals("Content-Type", ignoreCase = true)) header(k, v) }
                if (body != null) {
                    val type = headers.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
                        ?: "application/json"
                    setBody(TextContent(body, ContentType.parse(type)))
                }
            }
            return Response(response.status.value, response.bodyAsText())
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            val kind = when (t) {
                is HttpRequestTimeoutException, is ConnectTimeoutException, is SocketTimeoutException -> NetFailure.TIMEOUT
                else -> classifyNetworkFailure(t)
            }
            throw HttpFailure(kind, host, t)
        }
    }

    /** The host of an absolute URL, for messages. */
    fun hostOf(url: String): String =
        Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://([^/:?#]*)").find(url)?.groupValues?.get(1)?.ifEmpty { null } ?: url
}

/** java.net.URL's parse, enough for the Supabase project address check. */
class ParsedUrl(val protocol: String, val host: String, val port: Int, val path: String) {
    companion object {
        private val SHAPE = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*)://([^/:?#\\s]*)(?::(\\d{1,5}))?([^?#\\s]*)(\\?[^#\\s]*)?(#\\S*)?$")

        /** Null when it is not an absolute URL at all. */
        fun parse(s: String): ParsedUrl? {
            val m = SHAPE.matchEntire(s) ?: return null
            val port = m.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: -1
            return ParsedUrl(m.groupValues[1], m.groupValues[2], port, m.groupValues[4])
        }
    }
}

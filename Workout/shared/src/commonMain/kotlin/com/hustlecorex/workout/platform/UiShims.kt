package com.hustlecorex.workout.platform

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Replaces androidx.compose.ui.platform.LocalContext: there is one Context. */
val LocalContext = staticCompositionLocalOf { Context.app }

/**
 * android.widget.Toast, same call shape (makeText(...).show()). iOS has no toast, so
 * the message is drawn by [ToastHost] at the bottom of the app root, the way
 * Android draws it: a dark pill that fades out on its own.
 */
class Toast private constructor(private val text: String, private val duration: Int) {
    fun show() {
        ToastBus.post(text, if (duration == LENGTH_LONG) 3_500L else 2_000L)
    }

    companion object {
        const val LENGTH_SHORT = 0
        const val LENGTH_LONG = 1

        fun makeText(@Suppress("UNUSED_PARAMETER") context: Context, text: CharSequence, duration: Int): Toast =
            Toast(text.toString(), duration)
    }
}

internal object ToastBus {
    data class Message(val text: String, val ms: Long, val id: Long)

    private val _current = MutableStateFlow<Message?>(null)
    val current: StateFlow<Message?> = _current
    private var seq = 0L

    fun post(text: String, ms: Long) {
        _current.value = Message(text, ms, ++seq)
    }

    fun clear(id: Long) {
        if (_current.value?.id == id) _current.value = null
    }
}

/** Draws the current toast. Put it last in the root Box so it sits above everything. */
@Composable
fun BoxScope.ToastHost() {
    val msg by ToastBus.current.collectAsState()
    LaunchedEffect(msg?.id) {
        val m = msg ?: return@LaunchedEffect
        delay(m.ms)
        ToastBus.clear(m.id)
    }
    AnimatedVisibility(
        visible = msg != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 110.dp, start = 24.dp, end = 24.dp),
    ) {
        Box(
            Modifier
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xF0303338))
                .padding(horizontal = 18.dp, vertical = 11.dp),
        ) {
            Text(msg?.text ?: "", color = Color(0xFFF4F5F6), fontSize = 14.sp, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Opens a web address in the browser. The root composable hands over Compose's own
 * UriHandler (UIApplication.openURL on iOS, the desktop browser on the PC), so code
 * outside a composable, like the exercise search link, can open one too.
 */
object ExternalLinks {
    var handler: UriHandler? = null

    fun open(url: String) {
        runCatching { handler?.openUri(url) }
    }
}

/** Uri.encode: everything but letters, digits and -_.!~*'() is percent-encoded, UTF-8. */
fun uriEncode(s: String): String {
    val keep = "-_.!~*'()"
    val sb = StringBuilder()
    for (b in s.encodeToByteArray()) {
        val c = (b.toInt() and 0xFF).toChar()
        if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in keep) sb.append(c)
        else {
            val hex = "0123456789ABCDEF"
            val v = b.toInt() and 0xFF
            sb.append('%').append(hex[v shr 4]).append(hex[v and 15])
        }
    }
    return sb.toString()
}

/** A mono 16-bit little-endian PCM WAV, for [playWav]. */
fun wavOf(pcm: ShortArray, rate: Int): ByteArray {
    val dataLen = pcm.size * 2
    val out = ByteArray(44 + dataLen)
    fun str(at: Int, s: String) = s.forEachIndexed { i, c -> out[at + i] = c.code.toByte() }
    fun int32(at: Int, v: Int) {
        out[at] = v.toByte(); out[at + 1] = (v shr 8).toByte(); out[at + 2] = (v shr 16).toByte(); out[at + 3] = (v shr 24).toByte()
    }
    fun int16(at: Int, v: Int) {
        out[at] = v.toByte(); out[at + 1] = (v shr 8).toByte()
    }
    str(0, "RIFF"); int32(4, 36 + dataLen); str(8, "WAVE")
    str(12, "fmt "); int32(16, 16); int16(20, 1); int16(22, 1)
    int32(24, rate); int32(28, rate * 2); int16(32, 2); int16(34, 16)
    str(36, "data"); int32(40, dataLen)
    pcm.forEachIndexed { i, s -> int16(44 + i * 2, s.toInt()) }
    return out
}

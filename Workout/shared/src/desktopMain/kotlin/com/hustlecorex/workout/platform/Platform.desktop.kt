package com.hustlecorex.workout.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.java.Java
import java.awt.FileDialog
import java.awt.Frame
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.ConnectException
import java.net.UnknownHostException
import javax.imageio.ImageIO
import javax.net.ssl.SSLException
import javax.sound.sampled.AudioSystem

/**
 * DESKTOP STAND-INS. The desktop window exists to run the shared code and look at
 * the screens on a PC; nothing here ships. Files live in ~/.workout-desktop, or in
 * the folder named by the WORKOUT_DESKTOP_HOME environment variable.
 */
internal val desktopHome: File by lazy {
    val dir = java.lang.System.getenv("WORKOUT_DESKTOP_HOME")?.let { File(it) }
        ?: File(java.lang.System.getProperty("user.home"), ".workout-desktop")
    dir.mkdirs()
    dir
}

actual val platformName: String = "Desktop"

internal actual val liveWritesAllowed: Boolean =
    java.lang.System.getenv("WORKOUT_DESKTOP_LIVE_WRITES") == "1"

private fun prefsFile(name: String) = File(File(desktopHome, "prefs").apply { mkdirs() }, "$name.json")

internal actual fun readPrefsFile(name: String): String? =
    prefsFile(name).takeIf { it.exists() }?.readText(Charsets.UTF_8)

internal actual fun writePrefsFile(name: String, json: String) {
    prefsFile(name).writeText(json, Charsets.UTF_8)
}

// A plain file. The desktop build is a development stand-in, not a place real keys live.
private fun secretFile(key: String) = File(File(desktopHome, "secrets").apply { mkdirs() }, "$key.txt")

internal actual fun secureRead(key: String): String? =
    secretFile(key).takeIf { it.exists() }?.readText(Charsets.UTF_8)

internal actual fun secureWrite(key: String, value: String?): Boolean = runCatching {
    val f = secretFile(key)
    if (value == null) f.delete() else f.writeText(value, Charsets.UTF_8)
}.isSuccess

/** The desktop has no Tick app. TICK_TOKEN in the environment switches the bridge on for testing. */
actual fun tickDeviceToken(): String? = java.lang.System.getenv("TICK_TOKEN")?.takeIf { it.isNotBlank() }

/** The desktop reads baked link values from the environment, under the same names. */
actual fun buildDefault(key: String): String? = java.lang.System.getenv(key)?.takeIf { it.isNotBlank() }

internal actual fun httpEngine(): HttpClientEngineFactory<*> = Java

internal actual fun classifyNetworkFailure(t: Throwable): NetFailure {
    var c: Throwable? = t
    while (c != null) {
        when (c) {
            is UnknownHostException -> return NetFailure.NO_HOST
            is SSLException -> return NetFailure.TLS
            is ConnectException -> return NetFailure.REFUSED
            is java.net.http.HttpTimeoutException, is java.net.SocketTimeoutException -> return NetFailure.TIMEOUT
        }
        c = c.cause
    }
    return NetFailure.OTHER
}

actual fun setKeepScreenOn(on: Boolean) = Unit

actual fun playWav(wav: ByteArray, durationMs: Long) {
    Thread {
        runCatching {
            val stream = AudioSystem.getAudioInputStream(ByteArrayInputStream(wav))
            val clip = AudioSystem.getClip()
            clip.open(stream)
            clip.start()
            Thread.sleep(durationMs + 150)
            clip.close()
        }
    }.apply { isDaemon = true }.start()
}

actual object MusicSession {
    actual val canPause: Boolean = false
    actual fun interruptOthers() = Unit
    actual fun releaseOthers() = Unit
    actual fun otherAudioPlaying(): Boolean = false
}

actual object ReminderScheduler {
    actual fun requestPermission() = Unit

    /** The desktop has no notifications; the plan is written out so it can be checked. */
    actual fun schedule(items: List<WeeklyReminder>) {
        val f = File(desktopHome, "scheduled-reminders.txt")
        f.writeText(
            items.joinToString("\n\n") {
                "weekday ${it.isoWeekday} at %02d:%02d  [%s]\n%s\n%s".format(
                    it.hour, it.minute, if (it.trainable) "Start" else "no action", it.title, it.expanded,
                )
            },
        )
    }

    actual fun cancelAll() {
        File(desktopHome, "scheduled-reminders.txt").delete()
    }
}

@Composable
actual fun rememberPhotoPicker(max: Int, onPicked: (List<ByteArray>) -> Unit): () -> Unit = remember(max, onPicked) {
    {
        val dialog = FileDialog(null as Frame?, "Pick up to $max photos", FileDialog.LOAD)
        dialog.isMultipleMode = true
        dialog.setFilenameFilter { _, name -> name.lowercase().let { it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") } }
        dialog.isVisible = true
        val picked = dialog.files.orEmpty().take(max).mapNotNull { f -> runCatching { shrinkToJpeg(f) }.getOrNull() }
        if (picked.isNotEmpty()) onPicked(picked)
    }
}

/** 1600 px on the long side, JPEG, the same as the Android upload path. */
private fun shrinkToJpeg(f: File): ByteArray {
    val src = ImageIO.read(f) ?: error("Not an image")
    val long = maxOf(src.width, src.height)
    val k = if (long > 1600) 1600.0 / long else 1.0
    val w = (src.width * k).toInt().coerceAtLeast(1)
    val h = (src.height * k).toInt().coerceAtLeast(1)
    val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
    val g = out.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    g.drawImage(src, 0, 0, w, h, null)
    g.dispose()
    val bytes = ByteArrayOutputStream()
    ImageIO.write(out, "jpg", bytes)
    return bytes.toByteArray()
}

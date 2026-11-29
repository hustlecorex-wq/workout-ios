package com.hustlecorex.workout.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.music.MusicBlock
import com.hustlecorex.workout.platform.LocalContext
import com.hustlecorex.workout.ui.Hcx

/**
 * Whether the app may pause Spotify.
 *
 * Android needed Notification access, granted by hand in Settings, and re-read it
 * every time the app came back to the front. The iPhone needs no permission to
 * interrupt other apps' audio, so this is a constant there (true), and false on
 * the desktop stand-in.
 */
@Composable
fun rememberMusicAccess(): Boolean {
    val context = LocalContext.current
    return remember { MusicBlock.hasAccess(context) }
}

/**
 * Asked when a no-music session starts and the app cannot pause Spotify. On the
 * iPhone it never shows (access is always there). Kept for the desktop stand-in,
 * which cannot touch other apps' audio at all.
 */
@Composable
fun MusicAccessDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Hcx.Surface,
        icon = { Icon(Icons.Filled.MusicOff, contentDescription = null, tint = Hcx.MusicOff, modifier = Modifier.size(28.dp)) },
        title = { Text("No music this session", color = Hcx.Foreground) },
        text = {
            Text(
                "This is a no-music session. This device cannot pause other apps' music, " +
                    "so keep Spotify off yourself until you finish.",
                color = Hcx.Foreground, fontSize = 14.sp, lineHeight = 20.sp,
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK", color = Hcx.Primary) } },
    )
}

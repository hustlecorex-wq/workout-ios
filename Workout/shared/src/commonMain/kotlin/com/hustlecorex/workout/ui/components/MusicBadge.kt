package com.hustlecorex.workout.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.hustlecorex.workout.domain.MusicCall
import com.hustlecorex.workout.ui.Hcx

fun musicColor(call: MusicCall): Color = if (call.allowed) Hcx.MusicOn else Hcx.MusicOff

/** Green note = music allowed. Red crossed note = no music, Spotify blocked. Tap for the reason. */
@Composable
fun MusicIcon(call: MusicCall, onClick: (() -> Unit)?, size: Dp = 20.dp, target: Dp = 40.dp) {
    val base = Modifier.size(target).clip(CircleShape)
    Box(if (onClick != null) base.clickable { onClick() } else base, contentAlignment = Alignment.Center) {
        Icon(
            if (call.allowed) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
            contentDescription = call.headline,
            tint = musicColor(call),
            modifier = Modifier.size(size),
        )
    }
}

/** One line under a Start button: the icon and what it means for this session. */
@Composable
fun MusicLine(call: MusicCall, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.clip(CircleShape).clickable { onClick() }, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (call.allowed) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
            contentDescription = null,
            tint = musicColor(call),
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            if (call.allowed) "Music allowed · your call" else "No music · Spotify pauses until you finish",
            color = musicColor(call), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Why this session is silent or not, in his words. */
@Composable
fun MusicWhyDialog(title: String, call: MusicCall, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Hcx.Surface,
        icon = {
            Icon(
                if (call.allowed) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                contentDescription = null,
                tint = musicColor(call),
                modifier = Modifier.size(28.dp),
            )
        },
        title = { Text(call.headline + " · " + title, color = Hcx.Foreground) },
        text = {
            Column {
                Text(call.why, color = Hcx.Foreground, fontSize = 14.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(12.dp))
                Text(call.effect, color = musicColor(call), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK", color = Hcx.Primary) } },
    )
}

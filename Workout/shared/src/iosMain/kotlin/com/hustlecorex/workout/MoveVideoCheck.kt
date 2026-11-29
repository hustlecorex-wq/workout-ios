package com.hustlecorex.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.domain.moveGuideFor
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.components.MoveVideo

/**
 * CI only: the screen the -moveVideoCheck launch argument opens (MainViewController).
 * Two move videos in the same 16:9 box the guide sheet uses. The screenshot shows
 * YouTube's player with its title and play button when the embed works, or its
 * error text when YouTube refuses it.
 */
@Composable
internal fun MoveVideoCheck() {
    Column(
        Modifier
            .fillMaxSize()
            .background(Hcx.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(18.dp),
    ) {
        listOf("Couch Stretch", "Band Pull-Apart").forEach { name ->
            Text(name, color = Hcx.Foreground, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            val id = moveGuideFor(name)?.videoId
            if (id != null) MoveVideo(id, Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black))
        }
    }
}

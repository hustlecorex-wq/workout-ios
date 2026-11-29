package com.hustlecorex.workout.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

/** The desktop window has no web view: it says where the video plays. */
@Composable
actual fun EmbeddedWebPage(html: String, baseUrl: String, modifier: Modifier) {
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        Text("The video plays here on the phone", color = Color(0xFF9CA3AF), fontSize = 12.sp)
    }
}

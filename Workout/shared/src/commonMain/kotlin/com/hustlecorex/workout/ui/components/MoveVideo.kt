package com.hustlecorex.workout.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hustlecorex.workout.domain.VIDEO_EMBED_BASE
import com.hustlecorex.workout.domain.moveEmbedHtml
import com.hustlecorex.workout.platform.EmbeddedWebPage

/**
 * A move's video, playing inside the app (v34, 2026-11-23). It replaced the
 * stick figure: he found the animation useless and wanted the real video where
 * it was. YouTube's own embed player in a web view, so nothing is downloaded
 * and the app stays small. The page and why it carries an https base URL are in
 * domain/Mobility.kt (moveEmbedHtml). Playback starts on his tap, never by itself.
 * The Android app uses a WebView here, the iPhone a WKWebView (platform/WebPage).
 */
@Composable
fun MoveVideo(videoId: String, modifier: Modifier = Modifier) {
    // if, never an early return: an early return in a composable crashed this app once (SlotTable).
    val html = moveEmbedHtml(videoId)
    if (html != null) EmbeddedWebPage(html, VIDEO_EMBED_BASE, modifier)
}

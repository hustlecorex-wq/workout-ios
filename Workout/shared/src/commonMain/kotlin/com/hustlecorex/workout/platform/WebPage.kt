package com.hustlecorex.workout.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

// ── Move videos (replaces android.webkit.WebView) ───────────────────────────

/**
 * A web page loaded from a string with an https base URL, for the move video
 * that plays inside the app (ui/components/MoveVideo.kt, v34). On the iPhone a
 * WKWebView with inline playback. On the desktop a stand-in that says the video
 * plays on the phone.
 */
@Composable
expect fun EmbeddedWebPage(html: String, baseUrl: String, modifier: Modifier)

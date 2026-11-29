package com.hustlecorex.workout.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSURL
import platform.UIKit.UIColor
import platform.WebKit.WKAudiovisualMediaTypeAll
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration

/**
 * The move video on the iPhone: a WKWebView that plays inline (without
 * allowsInlineMediaPlayback a tap would throw the video full screen), waits for
 * his tap before playing, and does not scroll inside its 16:9 box. The base URL
 * is what gives YouTube's embed the Referer it needs (domain/Mobility.kt).
 */
@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun EmbeddedWebPage(html: String, baseUrl: String, modifier: Modifier) {
    key(html) {
        UIKitView(
            factory = {
                val config = WKWebViewConfiguration()
                config.allowsInlineMediaPlayback = true
                config.mediaTypesRequiringUserActionForPlayback = WKAudiovisualMediaTypeAll
                val view = WKWebView(frame = CGRectZero.readValue(), configuration = config)
                view.backgroundColor = UIColor.blackColor
                view.scrollView.backgroundColor = UIColor.blackColor
                view.scrollView.scrollEnabled = false
                view.loadHTMLString(html, baseURL = NSURL.URLWithString(baseUrl))
                view
            },
            modifier = modifier,
            onRelease = { it.stopLoading() },
        )
    }
}

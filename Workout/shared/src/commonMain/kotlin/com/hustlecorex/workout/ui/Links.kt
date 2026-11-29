package com.hustlecorex.workout.ui

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.platform.ExternalLinks
import com.hustlecorex.workout.platform.uriEncode

/**
 * Opens a Google search for an exercise, for when the name alone does not say
 * what the move looks like. The query asks for the how-to rather than the bare
 * name, so the first results are form guides and videos, not shops.
 *
 * Swallows a missing browser rather than crashing the workout it was opened from.
 */
/** Opens a link (a move's video) in YouTube or the browser. */
fun openLink(@Suppress("UNUSED_PARAMETER") context: Context, url: String) {
    ExternalLinks.open(url)
}

/** URL-encodes a search query. */
fun encodeQuery(s: String): String = uriEncode(s)

fun searchExercise(@Suppress("UNUSED_PARAMETER") context: Context, name: String) {
    val q = uriEncode("$name exercise how to")
    ExternalLinks.open("https://www.google.com/search?q=$q")
}

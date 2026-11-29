package com.hustlecorex.workout.domain

/**
 * ASSISTANCE BANDS (v25).
 *
 * A band under the feet or knees takes weight off a muscle-up, pull-up or dip.
 * It is the one piece of kit that makes the SAME lift easier, so the reps on a
 * thick red band and the reps on a thin black one are not the same number. He
 * picks the band once (thin or thick, and the colour) and the app keeps it for
 * that lift, stamps it on every set, and reads the history against it:
 * progress is more reps on the same band, then a lighter band.
 *
 * Wire format on a set: "<thin|thick>:<colour>", e.g. "thick:red". Null is no
 * band, so every set logged before v25 keeps the shape it always had.
 *
 * The app does NOT rank colours. Brands disagree on which colour is lighter,
 * so "lighter" is his call when the advice says to go one band down.
 */
data class Band(val thick: Boolean, val color: String) {
    val wire: String get() = (if (thick) "thick" else "thin") + ":" + color
    val label: String get() = (if (thick) "Thick " else "Thin ") + bandColorLabel(color).lowercase() + " band"
}

/** A band colour. `argb` is a 0xAARRGGBB literal so the domain does not depend on Compose. */
data class BandColor(val key: String, val label: String, val argb: Long)

val BAND_COLORS: List<BandColor> = listOf(
    BandColor("red", "Red", 0xFFE5484D),
    BandColor("orange", "Orange", 0xFFF97316),
    BandColor("yellow", "Yellow", 0xFFFACC15),
    BandColor("green", "Green", 0xFF22C55E),
    BandColor("blue", "Blue", 0xFF3B82F6),
    BandColor("purple", "Purple", 0xFF8B5CF6),
    BandColor("pink", "Pink", 0xFFEC4899),
    BandColor("black", "Black", 0xFF2A2B30),
)

fun bandColorLabel(key: String): String = BAND_COLORS.firstOrNull { it.key == key }?.label ?: key.replaceFirstChar { it.uppercase() }

/** "thick:red" -> Band. Anything else, including blank, is no band. */
fun parseBand(wire: String?): Band? {
    val t = wire?.trim()?.lowercase().orEmpty()
    val i = t.indexOf(':')
    if (i <= 0 || i == t.lastIndex) return null
    val thickness = t.substring(0, i)
    if (thickness != "thin" && thickness != "thick") return null
    return Band(thickness == "thick", t.substring(i + 1))
}

fun bandWire(thick: Boolean, color: String): String = Band(thick, color).wire

/** "Thick red band" for a wire value, or null when there is no band. */
fun bandLabel(wire: String?): String? = parseBand(wire)?.label

private val BANDABLE = setOf(
    "muscleupnegative", "muscleup", "jumpingmuscleup", "strictmuscleup",
    "pullup", "chinup", "dip", "ringdip", "pistolsquat",
)

/**
 * Lifts a band can assist. Every muscle-up level is in, the negative too: it is
 * where the ladder opens for him, and a band under the foot still takes weight
 * off the way down.
 */
fun canUseBand(name: String): Boolean = norm(name) in BANDABLE

/** The band most of these sets were done on, or null when most were bare. Ties go to the first. */
fun commonBand(sets: List<PrevSet>): String? {
    val banded = sets.mapNotNull { it.band?.takeIf { b -> parseBand(b) != null } }
    if (banded.isEmpty() || banded.size * 2 < sets.size) return null
    return banded.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
}

/** All of the sets reached the top of the rep range. */
fun bandToppedOut(sets: List<PrevSet>, range: RepRange): Boolean =
    !range.open && sets.isNotEmpty() && sets.all { it.reps >= range.max.toInt() }

/**
 * The note under the band row in the runner: what the chosen band means next
 * to last time's. Null when there is nothing to say.
 */
fun bandAdvice(chosen: String?, last: List<PrevSet>, range: RepRange?): String? {
    val lastBand = commonBand(last)
    val topped = range != null && lastBand != null && bandToppedOut(last, range)
    return when {
        chosen == null && lastBand == null -> null
        chosen == null -> "Last time: " + bandLabel(lastBand)!!.lowercase() + ". Tap Band to use it again"
        lastBand == null -> "First time on a band. Log it and it is remembered"
        chosen == lastBand && topped -> "Top of the range on this band. Go one band lighter next"
        chosen == lastBand -> "Same band as last time. More reps is the progress"
        else -> "Last time: " + bandLabel(lastBand)!!.lowercase() + ". New band, so build the reps up again"
    }
}

/**
 * A lift at the top of its range ON A BAND does not get harder by getting
 * heavier: no vest, no next ladder level. The band comes off a notch first.
 * This turns that suggestion into "same level, reps back at the bottom of the
 * range, lighter band". Anything else is returned untouched.
 */
fun adjustForBand(target: String, history: List<List<PrevSet>>, suggestions: List<Suggestion>): List<Suggestion> {
    val last = history.firstOrNull() ?: return suggestions
    val band = commonBand(last) ?: return suggestions
    val range = parseRepTarget(target)?.takeIf { !it.open } ?: return suggestions
    if (!bandToppedOut(last, range)) return suggestions
    val why = "Top of range on the " + bandLabel(band)!!.lowercase() + ". Go one band lighter"
    return suggestions.map {
        it.copy(reps = range.min, weight = 0.0, reason = why, tone = Tone.UP, technique = null, mode = null)
    }
}

package com.hustlecorex.workout.domain

import com.hustlecorex.workout.platform.Calendar
import com.hustlecorex.workout.platform.Math

/**
 * BODY MEASUREMENTS (v23): the tape numbers the 6-week review reads next to
 * the weight and the photos. Photos show the look, the scale shows mass, the
 * tape shows WHERE the mass went: a waist that grows as fast as the arms means
 * eat less, an arm that does not move while the delts do means more arm sets.
 *
 * Pure data, so a test can check that every site has a guide. Values are cm.
 */
enum class Site(
    val label: String,
    /** Where exactly, in the order it is done. */
    val where: String,
    /** How to hold the body and the tape. */
    val how: String,
    /** The mistake that ruins the number. */
    val avoid: String,
    /** Plausible range, to catch a typo like 3.5 for 35. */
    val min: Double,
    val max: Double,
) {
    SHOULDERS(
        "Shoulders", "Around the widest point of the deltoids, over the biggest part of both shoulders and across the chest.",
        "Stand relaxed with the arms hanging, feet together. Have someone pass the tape around you level with the widest part. Read it at the end of a normal breath out.",
        "Pulling the shoulders up or back, or letting the tape tilt. Shrug-free, same relaxed stance every time.",
        80.0, 170.0,
    ),
    CHEST(
        "Chest", "Around the chest at nipple height, under the armpits and across the shoulder blades.",
        "Arms down by the sides, relaxed, normal breath out. Tape level all the way round, snug but not pressing the skin.",
        "Flexing the lats or taking a big breath in. Measure relaxed, not pumped.",
        70.0, 150.0,
    ),
    WAIST(
        "Waist", "Around the waist level with the navel, over the belly button.",
        "Stand relaxed, breathe out normally and let the stomach go. Tape flat and level all the way round, touching the skin without squeezing.",
        "Sucking the stomach in, or measuring at the narrowest point one day and the navel the next. Always the navel.",
        50.0, 140.0,
    ),
    NECK(
        "Neck", "Around the middle of the neck, just under the Adam's apple.",
        "Head level, looking straight ahead, shoulders down. Tape snug, slightly sloping down to the front.",
        "Shrugging or looking down, which both add a centimetre.",
        28.0, 55.0,
    ),
    ARM_RIGHT(
        "Right arm, flexed", "Around the thickest part of the right upper arm, over the peak of the biceps.",
        "Raise the arm to shoulder height with the elbow bent to 90 degrees and the fist toward your head. Flex hard. Tape at the peak, at right angles to the bone.",
        "Measuring tensed on one visit and relaxed on the next. Always the hard flex, at the same height.",
        20.0, 60.0,
    ),
    ARM_LEFT(
        "Left arm, flexed", "Around the thickest part of the left upper arm, over the peak of the biceps.",
        "Same pose as the right arm: arm to shoulder height, elbow at 90 degrees, flex hard, tape at the peak.",
        "Letting the arm drop below shoulder height, which shrinks the number.",
        20.0, 60.0,
    ),
    THIGH(
        "Right thigh", "Around the right thigh halfway between the hip crease and the top of the kneecap.",
        "Stand with the weight on the left leg and the right leg relaxed. Find the midpoint with the tape, then wrap it level around the thigh.",
        "Measuring at a different height. Mark the spot once with a pen on the first visit.",
        35.0, 100.0,
    ),
    CALF(
        "Right calf", "Around the widest part of the right calf, usually a hand below the back of the knee.",
        "Stand with the weight evenly on both feet, calf relaxed. Move the tape up and down to find the widest point, then read it level.",
        "Standing on tiptoe or on a step, which flexes the calf.",
        25.0, 60.0,
    );

    companion object {
        val ORDER: List<Site> = entries.toList()
    }
}

/** When and how the whole set is taken, shown above the guide. */
const val MEASURE_RULES =
    "Once a month, the same morning as the progress photos and the smart scale. First thing, before eating, at the same time of day. Relaxed, with the same flexible tape, snug but not pressing in. Do not train the arms or shoulders in the 12 hours before. " +
        "Take each number twice and write the average. Stand in front of a mirror so the tape stays level. Mark the thigh and calf heights with a pen once so they stay the same."

/**
 * THE SMART SCALE (monthly, same morning as the photos and the tape). The scale
 * has no Bluetooth, so the two numbers are typed in. Bioimpedance swings with
 * water, so the conditions matter more than the scale, and only the monthly
 * trend means anything. Muscle mass is the number that matters most here.
 */
const val SCALE_RULES =
    "Same morning as the photos: after the toilet, before eating or drinking, before training. Barefoot with dry, clean feet, the scale on the same hard floor in the same spot. " +
        "Stand still with the weight spread evenly until it finishes. Copy the body fat % and the muscle mass in kg exactly as shown. One reading says little, the month-to-month trend says a lot."

/** A plausible body fat %, to catch a typo. */
val FAT_RANGE = 3.0..50.0

/** A plausible muscle mass in kg, to catch a typo. */
val MUSCLE_RANGE = 20.0..100.0

/** The month an ISO date is in, "2026-10". */
fun monthOf(iso: String): String = iso.take(7)

/** True when no set was taken in today's month yet: the monthly check-in still wants it. */
fun dueThisMonth(lastDate: String?, today: String): Boolean = lastDate == null || monthOf(lastDate) != monthOf(today)

/** The shoulder-to-waist ratio. About 1.6 is the classic "V" look, so higher is better. */
fun shoulderWaistRatio(m: Map<Site, Double>): Double? {
    val s = m[Site.SHOULDERS] ?: return null
    val w = m[Site.WAIST] ?: return null
    if (w <= 0.0) return null
    return Math.round(s / w * 100.0) / 100.0
}

fun daysBetweenIso(from: String, to: String): Int {
    fun parse(s: String): Calendar {
        val p = s.split("-")
        return Calendar.getInstance().apply {
            set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt(), 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    val ms = parse(to).timeInMillis - parse(from).timeInMillis
    return Math.round(ms / 86_400_000.0).toInt()
}

package com.hustlecorex.workout.domain

/**
 * WHEN THE CABLES ARE TAKEN (v24). Every cable exercise, and the machines that
 * fill up with them, has one stand-in that trains the same muscle in the same
 * stretched range with free weights or a bar. The runner's Replace button swaps
 * to it before the first set, and swaps back the same way.
 *
 * Each stand-in is a lift that already exists in the plan or the history, so it
 * has a muscle count, an implement and often a load to start from. What is
 * logged is what was done: a swapped lift keeps its own history.
 */
data class Swap(val name: String, val cue: String)

private val SWAPS: Map<String, Swap> = mapOf(
    "cablelateralraise" to Swap("Lateral Raise", "Cables busy: dumbbell, one arm, hold the rack and lean away so the bottom of the raise is loaded"),
    "machinelateralraise" to Swap("Lateral Raise", "Machine busy: dumbbell, one arm, hold the rack and lean away so the bottom of the raise is loaded"),
    "bayesiancablecurl" to Swap("Incline Dumbbell Curl", "Cables busy: lean back on an incline bench so the arm hangs behind you. Same stretch on the biceps"),
    "straightarmcablepulldown" to Swap("Straight-Arm Pullover", "Cables busy: one dumbbell across the bench, elbows in, big stretch behind the head"),
    "tricepspushdown" to Swap("Dumbbell Skull Crusher", "Cables busy: lying on a bench, lower the dumbbells beside the head, elbows still"),
    "cablecrunch" to Swap("Weighted Crunch", "Cables busy: lie over the end of a bench or a rolled towel, plate on the chest, curl the ribs down to the hips"),
    "latpulldown" to Swap("Pull-Up", "Pulldown busy: pull-ups for reps, full hang at the bottom, chest to the bar. The vest goes on once 12 is clean"),
    "machinechestsupportedrow" to Swap("Chest-Supported Dumbbell Row", "Machine busy: chest on an incline bench, two dumbbells, elbows at 45 degrees, squeeze at the top"),
    "standingsinglelegcurl" to Swap("Seated Leg Curl", "Standing curl busy: seated leg curl, lean forward over the pad for more stretch, slow on the way back"),
    "cablereardeltfly" to Swap("Rear Delt Fly", "Cables busy: dumbbells, chest on an incline bench, arms long, sweep wide, 1 s at the top"),
    "reversecurl" to Swap("Dumbbell Reverse Curl", "EZ bar busy: two dumbbells, palms down, elbows by the sides, no swing"),
    "pecdeck" to Swap("Dumbbell Fly", "Pec deck busy: flat bench, a dumbbell in each hand, slight bend in the elbows, 2 s in the stretch at the bottom"),
)

/** The stand-in for a lift, or null when it has none. */
fun swapOf(name: String): Swap? = SWAPS[norm(name)]

/** Every lift that has a stand-in, normalised. */
val SWAPPABLE: Set<String> get() = SWAPS.keys

/**
 * Where the Replace button on this exercise goes: to the stand-in, or back to
 * the plan's lift when the stand-in is what is showing. Null = no button.
 */
fun swapTarget(name: String, planName: String?): String? {
    if (planName != null && norm(planName) != norm(name) && swapOf(planName)?.let { norm(it.name) == norm(name) } == true) return planName
    return swapOf(name)?.name
}

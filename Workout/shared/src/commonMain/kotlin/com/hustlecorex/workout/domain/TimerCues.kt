package com.hustlecorex.workout.domain

/**
 * WHAT A TIMER SOUNDS AND WHEN (v25).
 *
 * Every timer in the app works the same way now:
 *
 *   1. GET READY. Pressing Start does not start the clock, it starts a 10
 *      second countdown to get into position. The last three seconds tick
 *      (3, 2, 1) and a higher "go" tone starts the real timer.
 *   2. THE TIMER RUNS in silence until three seconds are left in a block.
 *   3. THE LAST THREE SECONDS tick again (3, 2, 1).
 *   4. THE END. Between blocks (a round, a rest) a "go" tone starts the next
 *      one. At the very end a bell rings.
 *
 * The phone is on the floor and he is not looking at it, so every one of these
 * is a sound, never only a number on the screen.
 *
 * This file is the schedule only, with no Android in it, so a JVM test can pin
 * it down. The sounds themselves are ui/session/Cues.kt.
 */
enum class Cue { NONE, TICK, GO, BELL, WARN }

/** The get-ready countdown before a timer starts. */
const val PREPARE_SECS: Int = 10

/** The last seconds of any block tick, counted down out loud as it were. */
const val COUNT_IN_SECS: Int = 3

/** What to sound when the get-ready countdown shows `secondsLeft`. */
fun prepareCue(secondsLeft: Int): Cue = when {
    secondsLeft in 1..COUNT_IN_SECS -> Cue.TICK
    secondsLeft <= 0 -> Cue.GO
    else -> Cue.NONE
}

/**
 * What to sound when a running block shows `secondsLeft`. `lastBlock` is the
 * end of the whole timer: it rings the bell. Any earlier block ends with the
 * same "go" tone that started the timer, because the next block starts now.
 */
fun blockCue(secondsLeft: Int, lastBlock: Boolean): Cue = when {
    secondsLeft in 1..COUNT_IN_SECS -> Cue.TICK
    secondsLeft <= 0 -> if (lastBlock) Cue.BELL else Cue.GO
    else -> Cue.NONE
}

/**
 * THE REST CLOCK (v26): a two-note heads-up 10 seconds before the end, so there
 * is time to pick the weight up and get set, then 3, 2, 1 and the bell. A rest
 * too short to fit both skips the heads-up: it would land on the ticks.
 */
const val REST_WARN_SECS: Int = 10

fun restCue(secondsLeft: Int, totalSecs: Int): Cue = when {
    secondsLeft == REST_WARN_SECS && totalSecs > REST_WARN_SECS + COUNT_IN_SECS -> Cue.WARN
    else -> blockCue(secondsLeft, lastBlock = true)
}

/** Whole seconds still to go, rounded UP, so a clock showing 3 sounds at 3.0 and not at 2.1. */
fun secondsLeft(leftMs: Long): Int = if (leftMs <= 0) 0 else ((leftMs + 999) / 1000).toInt()

/**
 * THE HOLD CLOCK STOPS AT ITS TARGET. A hold counts up from the go tone, and the
 * target is the seconds the SECONDS box said when the clock started. When the
 * clock reaches it, it stops on exactly that number: it never runs on past it.
 * More time comes only from changing the number, before the hold or with + and
 * - while it runs.
 */
fun holdReachedTarget(elapsedSec: Int, target: Int): Boolean = target > 0 && elapsedSec >= target

/** The target after a + or - while the hold runs. It never drops to or under the seconds already held. */
fun holdTargetAfter(target: Int, elapsedSec: Int, delta: Int): Int = maxOf(elapsedSec + 1, target + delta)

/**
 * Remembers the last second it saw, so a timer polled every 100 ms sounds a
 * cue ONCE per second and never twice for the same one.
 */
class CueTracker {
    private var last: Int = Int.MAX_VALUE

    /** The cue for this reading, or NONE when it is still the same second as the last reading. */
    fun update(secondsLeft: Int, cueFor: (Int) -> Cue): Cue {
        if (secondsLeft == last) return Cue.NONE
        last = secondsLeft
        return cueFor(secondsLeft)
    }

    /** A new block starts: forget the last second. */
    fun reset() {
        last = Int.MAX_VALUE
    }
}

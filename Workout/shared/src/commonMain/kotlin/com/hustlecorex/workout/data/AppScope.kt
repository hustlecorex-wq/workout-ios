package com.hustlecorex.workout.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob

/**
 * A WRITE SCOPE THAT OUTLIVES THE SCREEN THAT STARTED IT.
 *
 * rememberCoroutineScope() is cancelled the moment its composable leaves the
 * composition, which is correct for anything feeding that screen and WRONG for
 * a write that must land. Finishing a workout does both at once: it saves the
 * session and then navigates away, and on the navigation the scope dies. The
 * launch had no reason to have finished first, so the outcome was a coin flip
 * between "saved" and "silently lost the whole workout, and left the live
 * session sitting there offering to resume a session that was already over".
 *
 * That is the bug this exists to make impossible. Anything whose loss would be
 * data loss rather than a wasted query belongs here.
 *
 * SupervisorJob so one failed write cannot take the others down with it, and
 * IO because every caller is touching Room or the network. There is deliberately
 * no cancel(): this scope is meant to live exactly as long as the process, and
 * a cancel() on it would only ever be a bug waiting to be written.
 */
object AppScope {
    val io: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}

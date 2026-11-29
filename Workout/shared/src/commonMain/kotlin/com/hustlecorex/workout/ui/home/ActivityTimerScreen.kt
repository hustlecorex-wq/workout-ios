package com.hustlecorex.workout.ui.home

import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hustlecorex.workout.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.data.AppScope
import com.hustlecorex.workout.data.WorkoutRepository
import com.hustlecorex.workout.data.isOneKmFast
import com.hustlecorex.workout.data.db.ActivityTemplateEntity
import com.hustlecorex.workout.domain.Cue
import com.hustlecorex.workout.domain.CueTracker
import com.hustlecorex.workout.domain.PREPARE_SECS
import com.hustlecorex.workout.domain.blockCue
import com.hustlecorex.workout.domain.formatClock
import com.hustlecorex.workout.domain.musicForActivity
import com.hustlecorex.workout.music.MusicBlock
import com.hustlecorex.workout.ui.components.MusicIcon
import com.hustlecorex.workout.ui.components.MusicWhyDialog
import com.hustlecorex.workout.domain.prepareCue
import com.hustlecorex.workout.domain.secondsLeft
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.components.GhostButton
import com.hustlecorex.workout.ui.components.Meter
import com.hustlecorex.workout.ui.components.PrimaryButton
import com.hustlecorex.workout.ui.session.Cues
import com.hustlecorex.workout.ui.session.FINISHED
import com.hustlecorex.workout.ui.session.KeepScreenOn
import com.hustlecorex.workout.ui.session.TICK
import com.hustlecorex.workout.ui.run.RunSheet
import com.hustlecorex.workout.ui.session.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.hustlecorex.workout.platform.System

/** Work and rest in seconds, repeated `rounds` times. rest = 0 is one straight countdown. */
internal data class TimerPlan(
    val workSec: Int,
    val restSec: Int,
    val rounds: Int,
    val workLabel: String,
    val restLabel: String,
)

/**
 * What the timer runs for a week-tracker item.
 *
 *   1 km fast      one 5 min countdown. Press Done when the km is done.
 *   Boxing         2 min rounds, 30 s between, filling the programmed minutes.
 *   Everything else one countdown of its minutes (sauna, easy run).
 */
internal fun timerPlanFor(t: ActivityTemplateEntity): TimerPlan {
    val minutes = maxOf(1, t.durationMin)
    return when {
        isOneKmFast(t) -> TimerPlan(300, 0, 1, "Fast 1 km", "")
        t.kind == "boxing" -> TimerPlan(120, 30, maxOf(1, minutes * 60 / 150), "Round", "Rest")
        else -> TimerPlan(minutes * 60, 0, 1, t.title, "")
    }
}

/**
 * A plain timer for a week-tracker item that is not a routine: sauna, runs,
 * the 1 km fast, boxing rounds. Start gives 10 seconds to get ready, ticks
 * 3, 2, 1 and starts the clock with a go tone. The last three seconds of
 * every block tick again, the next block starts with the go tone and the end
 * of the timer rings a bell (domain/TimerCues.kt). "Done" ticks the item for
 * the day it was opened from and closes.
 */
@Composable
fun ActivityTimerScreen(
    repo: WorkoutRepository,
    templateId: String,
    date: String,
    onExit: () -> Unit,
) {
    KeepScreenOn()
    BackHandler { onExit() }

    val template by produceState<ActivityTemplateEntity?>(null, templateId) { value = repo.templateOnce(templateId) }
    val t = template
    // Seconds on the clock when Done was pressed on a run, while the log sheet is open.
    var logRunAfter by remember { mutableStateOf<Int?>(null) }
    var whyOpen by remember { mutableStateOf(false) }

    // v28: opening the timer is starting the session. A no-music one blocks Spotify
    // until the screen closes (Done, the arrow or Back). The minutes are only the
    // safety end for a screen that never closes.
    val context = LocalContext.current
    val music = t?.let { musicForActivity(it.kind, it.title) }
    DisposableEffect(t?.id, music?.allowed) {
        if (t != null && music != null && !music.allowed) MusicBlock.hold(context, "timer", t.title, t.durationMin + 30)
        onDispose { MusicBlock.release(context, "timer") }
    }

    fun tick(item: ActivityTemplateEntity) {
        AppScope.io.launch {
            repo.setCompletion(item.id, item.kind, item.title, date, done = true, durationMin = item.durationMin, note = item.note)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Hcx.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable { onExit() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Close", tint = Hcx.Muted)
            }
            Spacer(Modifier.size(6.dp))
            Text(t?.title ?: "", color = Hcx.Foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            music?.let { MusicIcon(it, onClick = { whyOpen = true }, size = 24.dp, target = 44.dp) }
        }
        if (t != null) TimerBody(t, onDone = { elapsedSec ->
            if (t.kind == "run") {
                // A run is ticked by logging it: distance and time, so it shows up in Progress.
                logRunAfter = elapsedSec
            } else {
                tick(t)
                onExit()
            }
        })
    }

    if (whyOpen && t != null && music != null) {
        MusicWhyDialog(title = t.title, call = music, onDismiss = { whyOpen = false })
    }

    val sheetSeconds = logRunAfter
    if (t != null && sheetSeconds != null) {
        val fast = isOneKmFast(t)
        RunSheet(
            initial = null,
            presetKind = if (fast) "fast" else "easy",
            presetKm = if (fast) 1.0 else 0.0,
            presetDurationSec = sheetSeconds,
            presetDate = date,
            // Cancel goes back to the timer. The Home tick box is still there for a run you do not want logged.
            onDismiss = { logRunAfter = null },
            onSave = { run ->
                AppScope.io.launch { repo.saveRun(run) }
                tick(t)
                onExit()
            },
        )
    }
}

@Composable
private fun TimerBody(t: ActivityTemplateEntity, onDone: (elapsedSec: Int) -> Unit) {
    val plan = remember(t.id) { timerPlanFor(t) }
    // Phase index runs work, rest, work, rest... and ends after the last work.
    val phases = remember(plan) {
        buildList {
            repeat(plan.rounds) { r ->
                add(plan.workSec to "${plan.workLabel}${if (plan.rounds > 1) " ${r + 1}/${plan.rounds}" else ""}")
                if (plan.restSec > 0 && r < plan.rounds - 1) add(plan.restSec to plan.restLabel)
            }
        }
    }
    val haptic = rememberHaptics()
    var index by remember { mutableStateOf(0) }
    var endsAt by remember { mutableStateOf<Long?>(null) }
    // Non-null for the 10 seconds between pressing Start and the clock starting.
    var prepEndsAt by remember { mutableStateOf<Long?>(null) }
    var pausedLeftMs by remember { mutableLongStateOf(phases.first().first * 1000L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var finished by remember { mutableStateOf(false) }
    val tracker = remember { CueTracker() }

    fun sound(cue: Cue) {
        when (cue) {
            Cue.NONE -> Unit
            Cue.TICK -> haptic(TICK)
            Cue.GO -> haptic(TICK)
            Cue.BELL -> haptic(FINISHED)
            Cue.WARN -> haptic(TICK)
        }
        Cues.play(cue)
    }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            val prep = prepEndsAt
            val end = endsAt
            if (prep != null) {
                sound(tracker.update(secondsLeft(prep - now), ::prepareCue))
                if (now >= prep) {
                    prepEndsAt = null
                    endsAt = now + pausedLeftMs
                    tracker.reset()
                }
            } else if (end != null) {
                val lastBlock = index == phases.lastIndex
                sound(tracker.update(secondsLeft(end - now)) { blockCue(it, lastBlock) })
                if (now >= end) {
                    tracker.reset()
                    if (!lastBlock) {
                        index += 1
                        endsAt = end + phases[index].first * 1000L
                    } else {
                        endsAt = null
                        pausedLeftMs = 0
                        finished = true
                    }
                }
            }
            delay(100)
        }
    }

    val preparing = prepEndsAt != null
    val leftMs = prepEndsAt?.let { maxOf(0L, it - now) } ?: endsAt?.let { maxOf(0L, it - now) } ?: pausedLeftMs
    val phaseTotal = if (preparing) PREPARE_SECS * 1000L else phases[index].first * 1000L
    val running = endsAt != null || preparing
    val untouched = index == 0 && !preparing && endsAt == null && pausedLeftMs == phases.first().first * 1000L

    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            when {
                finished -> "Done"
                preparing -> "Get ready"
                else -> phases[index].second
            },
            color = when {
                preparing -> Hcx.Amber
                index % 2 == 1 && plan.restSec > 0 -> Hcx.Muted
                else -> Hcx.Primary
            },
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            if (preparing) secondsLeft(leftMs).toString() else formatClock(secondsLeft(leftMs)),
            color = if (preparing) Hcx.Amber else Hcx.Foreground,
            fontSize = 72.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
        Meter(
            fraction = if (phaseTotal <= 0) 0f else 1f - leftMs.toFloat() / phaseTotal,
            modifier = Modifier.fillMaxWidth(),
            color = if (preparing) Hcx.Amber else Hcx.Primary,
        )
        if (t.note.isNotBlank()) {
            Text(t.note, color = Hcx.Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(20.dp))
        if (!finished) {
            PrimaryButton(
                if (running) "Pause" else if (untouched) "Start" else "Resume",
                onClick = {
                    if (preparing) {
                        // Pausing the get-ready just takes you back to the start button.
                        prepEndsAt = null
                        tracker.reset()
                    } else if (endsAt != null) {
                        pausedLeftMs = leftMs
                        endsAt = null
                    } else if (untouched) {
                        tracker.reset()
                        prepEndsAt = System.currentTimeMillis() + PREPARE_SECS * 1000L
                    } else {
                        endsAt = System.currentTimeMillis() + pausedLeftMs
                    }
                },
                tall = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        PrimaryButton(
            if (t.kind == "run") "Done - log the run" else "Done - tick it off",
            onClick = {
                // Time on the clock for a single countdown (the runs). Nothing before Start has run.
                val workedMs = phases.first().first * 1000L - leftMs
                onDone(if (preparing || untouched) 0 else (workedMs / 1000L).toInt().coerceAtLeast(0))
            },
            tall = true,
            color = Hcx.Success,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!finished && (running || !untouched)) {
            GhostButton("Reset", onClick = {
                index = 0
                endsAt = null
                prepEndsAt = null
                tracker.reset()
                pausedLeftMs = phases.first().first * 1000L
            }, modifier = Modifier.fillMaxWidth())
        }
    }
}

package com.hustlecorex.workout.ui.rope

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.data.WorkoutRepository
import com.hustlecorex.workout.data.db.Converters
import com.hustlecorex.workout.data.db.RopeSessionEntity
import com.hustlecorex.workout.data.db.RopeSkillEntity
import com.hustlecorex.workout.domain.eid
import com.hustlecorex.workout.domain.formatClock
import com.hustlecorex.workout.domain.isoOf
import com.hustlecorex.workout.domain.todayISO
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.NumberMedium
import com.hustlecorex.workout.ui.ScreenHeader
import com.hustlecorex.workout.ui.components.BigClock
import com.hustlecorex.workout.ui.components.Chip
import com.hustlecorex.workout.ui.components.EmptyState
import com.hustlecorex.workout.ui.components.GhostButton
import com.hustlecorex.workout.ui.components.NumberField
import com.hustlecorex.workout.ui.components.Panel
import com.hustlecorex.workout.ui.components.PrimaryButton
import com.hustlecorex.workout.ui.components.SectionHeader
import com.hustlecorex.workout.ui.components.Segmented
import com.hustlecorex.workout.ui.components.StatTile
import com.hustlecorex.workout.ui.components.Well
import com.hustlecorex.workout.ui.session.FINISHED
import com.hustlecorex.workout.ui.session.KeepScreenOn
import com.hustlecorex.workout.ui.session.REST_DONE
import com.hustlecorex.workout.ui.session.TICK
import com.hustlecorex.workout.ui.session.beep
import com.hustlecorex.workout.ui.session.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.hustlecorex.workout.platform.Calendar
import kotlin.math.max
import kotlin.math.roundToInt
import com.hustlecorex.workout.platform.System
import com.hustlecorex.workout.platform.ExternalLinks
import com.hustlecorex.workout.platform.uriEncode

/**
 * JUMP ROPE.
 *
 * The timer is the reason this screen exists and everything else is history
 * around it. It has to be usable one tap from cold, with the phone on the
 * floor, so the clock is enormous, the controls are two fat rows and every
 * phase change makes a noise and a buzz.
 *
 * JUMPS PER MINUTE IS NEVER STORED, the same rule the entity file states for
 * pace: it is jumps / durationSec * 60, derived on read. It is also the only
 * rope number that genuinely trends, which makes it the one most worth keeping
 * honest.
 */

private val TAP = 44.dp

private val REST_BLUE = Color(0xFF3B9EFF)
private val BEGINNER = Color(0xFF34D399)

private val INTERMEDIATE = Color(0xFFFBBF24)
private val ADVANCED = Color(0xFFF43F5E)

private enum class RopeKind(val wire: String, val label: String, val color: Color) {
    FREESTYLE("freestyle", "Freestyle", Color(0xFFA855F7)),
    SPEED("speed", "Speed", Hcx.Primary),
    ENDURANCE("endurance", "Endurance", REST_BLUE),
    SKILL("skill", "Skill", BEGINNER);

    companion object {
        val ALL: List<RopeKind> = entries.toList()
        fun from(s: String?): RopeKind = ALL.firstOrNull { it.wire == s } ?: FREESTYLE
    }
}

private enum class TimerMode { STRAIGHT, INTERVALS }

// ─── Derived numbers ──────────────────────────────────────────────────────

/** Jumps per minute, or null when either half is missing. Never a column. */
private fun jpmOf(jumps: Int?, durationSec: Int): Double? =
    if (jumps == null || jumps <= 0 || durationSec <= 0) null
    else jumps.toDouble() / durationSec * 60.0

private fun formatJpm(v: Double?): String = if (v == null) "-" else v.roundToInt().toString()

private val MONTHS = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)
private val WEEKDAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

/** Local MIDDAY, not midnight. Midnight does not exist on a spring-forward day. */
private fun isoToMillis(iso: String): Long? {
    val p = iso.split("-")
    if (p.size != 3) return null
    val y = p[0].toIntOrNull() ?: return null
    val m = p[1].toIntOrNull() ?: return null
    val d = p[2].toIntOrNull() ?: return null
    val c = Calendar.getInstance()
    c.clear()
    c.set(y, m - 1, d, 12, 0, 0)
    return c.timeInMillis
}

private fun shiftIso(iso: String, days: Int): String {
    val ms = isoToMillis(iso) ?: return iso
    val c = Calendar.getInstance()
    c.timeInMillis = ms
    c.add(Calendar.DAY_OF_MONTH, days)
    return isoOf(c.timeInMillis)
}

private fun dateLabel(iso: String, weekday: Boolean = false): String {
    val ms = isoToMillis(iso) ?: return iso
    val c = Calendar.getInstance()
    c.timeInMillis = ms
    val head = if (weekday) WEEKDAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + " " else ""
    return head + c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[c.get(Calendar.MONTH)]
}

// ─── The interval clock ───────────────────────────────────────────────────

private data class IntervalState(
    /** 0 based. */
    val roundIndex: Int,
    val working: Boolean,
    val phaseRemainingSec: Int,
    /** Work milliseconds only. This is what gets logged - see the note below. */
    val workMsDone: Long,
    val completedRounds: Int,
    val finished: Boolean,
)

/**
 * The whole interval state, derived from ONE number: milliseconds elapsed.
 *
 * Nothing counts ticks and nothing accumulates per phase. A tick counter drifts
 * the moment the app is backgrounded or the OS throttles the coroutine, and
 * the drift lands in the session time, which is the one number the session was
 * for. Derived from elapsed, a throttled app is simply a stale repaint that
 * corrects itself on the next frame.
 *
 * The trailing rest after the final round is trimmed on purpose. A session ends
 * when the last work block ends, not after a rest nobody is going to take.
 */
private fun intervalStateOf(
    elapsedMs: Long,
    workSec: Int,
    restSec: Int,
    rounds: Int,
): IntervalState {
    val workMs = workSec * 1000L
    val restMs = restSec * 1000L
    val cycleMs = workMs + restMs
    if (workMs <= 0L || rounds <= 0 || cycleMs <= 0L) {
        return IntervalState(0, true, 0, 0L, 0, true)
    }

    val idx = (elapsedMs / cycleMs).toInt()
    val within = elapsedMs % cycleMs
    val done = idx >= rounds || (idx == rounds - 1 && within >= workMs)
    if (done) {
        return IntervalState(
            roundIndex = rounds - 1,
            working = false,
            phaseRemainingSec = 0,
            workMsDone = rounds * workMs,
            completedRounds = rounds,
            finished = true,
        )
    }

    val working = within < workMs
    val remaining = if (working) workMs - within else cycleMs - within
    return IntervalState(
        roundIndex = idx,
        working = working,
        // Ceiling, so a freshly started 60s block reads "1:00" rather than
        // "0:59" for its first millisecond.
        phaseRemainingSec = ((remaining + 999) / 1000).toInt(),
        workMsDone = idx * workMs + if (working) within else workMs,
        completedRounds = if (working) idx else idx + 1,
        finished = false,
    )
}

// ─── The screen ───────────────────────────────────────────────────────────

@Composable
fun RopeScreen(repo: WorkoutRepository) {
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()

    val sessions by repo.ropeSessions().collectAsState(initial = emptyList())
    val skills by repo.ropeSkills().collectAsState(initial = emptyList())

    // SKILLS ONLY since 2026-09-28: he manages rope skills here and does not
    // log rope sessions on the phone. The session timer and log below still
    // compile and still read the table, so bringing them back is setting this
    // to 0 and restoring the segmented control.
    val tabIndex = 1

    // ── Timer state, hoisted on purpose ──────────────────────────────────
    // The timer panel is a LazyColumn item and a LazyColumn disposes an item
    // the moment it scrolls off screen. State remembered down there would zero
    // the clock and kill the tick loop every time you scrolled to the log.
    var mode by remember { mutableStateOf(TimerMode.STRAIGHT) }
    var workSec by remember { mutableIntStateOf(60) }
    var restSec by remember { mutableIntStateOf(30) }
    var rounds by remember { mutableIntStateOf(8) }

    var running by remember { mutableStateOf(false) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var accumulatedMs by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastPhase by remember { mutableStateOf("") }

    // THE CLOCK IS WALL-CLOCK DERIVED. accumulatedMs is what previous runs
    // banked, and the live part is measured against System.currentTimeMillis()
    // every repaint. The tick below only forces that repaint - it is not the
    // clock and nothing is counted by it.
    val elapsedMs = accumulatedMs + if (running) (now - startedAt).coerceAtLeast(0L) else 0L
    val iv = intervalStateOf(elapsedMs, workSec, restSec, rounds)
    val armed = running || accumulatedMs > 0L

    if (running) KeepScreenOn()

    LaunchedEffect(running) {
        while (running) {
            now = System.currentTimeMillis()
            delay(200)
        }
    }

    // Every phase change makes a noise. The phone is on the floor and you are
    // not looking at it, so a silent transition is a transition that did not
    // happen as far as the person on the rope is concerned.
    val phaseKey = if (mode == TimerMode.INTERVALS && running && !iv.finished) {
        iv.roundIndex.toString() + if (iv.working) "w" else "r"
    } else {
        ""
    }
    LaunchedEffect(phaseKey) {
        if (phaseKey.isEmpty()) {
            lastPhase = ""
            return@LaunchedEffect
        }
        if (lastPhase.isEmpty() || lastPhase == phaseKey) {
            // Arming, not a transition. The first work block follows a button
            // press, and beeping at your own tap is noise.
            lastPhase = phaseKey
            return@LaunchedEffect
        }
        lastPhase = phaseKey
        beep()
        // Work gets the longer two pulse pattern and rest the single short
        // tick, so which one started is readable from a pocket.
        haptic(if (phaseKey.endsWith("w")) REST_DONE else TICK)
    }

    fun stopClock() {
        if (running) {
            accumulatedMs += (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
            running = false
        }
    }

    fun resetClock() {
        running = false
        accumulatedMs = 0L
        startedAt = 0L
        lastPhase = ""
    }

    // All rounds done. Freeze on the PLANNED total rather than the elapsed
    // figure: the 200ms tick means elapsed overshoots the last round by up to
    // a fifth of a second, and that would be logged.
    LaunchedEffect(iv.finished, running, mode) {
        if (mode == TimerMode.INTERVALS && running && iv.finished) {
            accumulatedMs = rounds * workSec * 1000L + (rounds - 1) * restSec * 1000L
            running = false
            beep(2)
            haptic(FINISHED)
        }
    }

    // ── The log sheet ────────────────────────────────────────────────────
    var sheetOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<RopeSessionEntity?>(null) }
    var prefillSec by remember { mutableIntStateOf(0) }
    var prefillNote by remember { mutableStateOf("") }
    var cameFromTimer by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<RopeSessionEntity?>(null) }
    var skillFilter by remember { mutableIntStateOf(0) }

    fun openTimerLog() {
        stopClock()
        val frozen = accumulatedMs
        val state = intervalStateOf(frozen, workSec, restSec, rounds)
        // IN INTERVAL MODE THE LOGGED DURATION IS WORK TIME ONLY.
        // Rest is not time on the rope. Counting it would divide the same jump
        // count by a bigger number and deflate every jumps-per-minute figure
        // afterwards, which then drags the whole trend line down for no reason
        // other than how the timer was configured.
        prefillSec = if (mode == TimerMode.INTERVALS) {
            (state.workMsDone / 1000L).toInt()
        } else {
            (frozen / 1000L).toInt()
        }
        prefillNote = if (mode == TimerMode.INTERVALS) {
            val done = if (state.finished) rounds else state.roundIndex + 1
            "Intervals " + workSec + "s work / " + restSec + "s rest x " + done + " rounds"
        } else {
            ""
        }
        editing = null
        cameFromTimer = true
        sheetOpen = true
    }

    val totalJumps = sessions.sumOf { it.jumps ?: 0 }
    val bestJpm = sessions.mapNotNull { jpmOf(it.jumps, it.durationSec) }.maxOrNull()

    val sevenDaysAgo = shiftIso(todayISO(), -6)
    val lastWeek = sessions.filter { it.date >= sevenDaysAgo }
    val lastWeekSec = lastWeek.sumOf { it.durationSec }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Rope skills",
            subtitle = skills.count { it.status == "can" }.toString() + " of " + skills.size + " landed",
        )
        Spacer(Modifier.height(2.dp))

        LazyColumn(
            // weight, not fillMaxSize: an unweighted child in a Column gets the
            // FULL parent height, not what is left, and the last rows then sit
            // under the bottom bar.
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (tabIndex == 0) {
                item {
                    TimerPanel(
                        mode = mode,
                        onMode = { if (!armed) mode = it },
                        locked = armed,
                        workSec = workSec,
                        restSec = restSec,
                        rounds = rounds,
                        onWork = { workSec = it },
                        onRest = { restSec = it },
                        onRounds = { rounds = it },
                        running = running,
                        elapsedMs = elapsedMs,
                        interval = iv,
                        onStart = {
                            startedAt = System.currentTimeMillis()
                            now = startedAt
                            running = true
                        },
                        onPause = { stopClock() },
                        onReset = { resetClock() },
                        onStopAndLog = { openTimerLog() },
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatTile(
                                label = "Best pace",
                                value = formatJpm(bestJpm),
                                sub = "jumps a minute",
                                modifier = Modifier.weight(1f),
                            )
                            StatTile(
                                label = "Total jumps",
                                value = totalJumps.toString(),
                                sub = "all time",
                                accent = REST_BLUE,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatTile(
                                label = "Last 7 days",
                                value = (lastWeekSec / 60).toString() + " min",
                                sub = lastWeek.size.toString() + " sessions",
                                accent = Hcx.Success,
                                modifier = Modifier.weight(1f),
                            )
                            StatTile(
                                label = "Sessions",
                                value = sessions.size.toString(),
                                sub = "on the rope",
                                accent = Hcx.Warning,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                item {
                    Panel {
                        SectionHeader(
                            "Jumps a minute",
                            "Last 24 sessions that have both a time and a count, oldest on the left",
                        )
                        JpmChart(
                            sessions
                                .filter { jpmOf(it.jumps, it.durationSec) != null }
                                .take(24)
                                .reversed(),
                        )
                    }
                }

                item { SectionHeader("The log", sessions.size.toString() + " sessions") }

                if (sessions.isEmpty()) {
                    item {
                        EmptyState(
                            title = "Nothing on the rope yet",
                            body = "Run the timer and hit Stop and log, or log one by hand.",
                        )
                    }
                } else {
                    items(sessions, key = { it.id }) { s ->
                        RopeRow(
                            session = s,
                            onEdit = {
                                editing = s
                                cameFromTimer = false
                                sheetOpen = true
                            },
                            onDelete = { confirmDelete = s },
                        )
                    }
                }
            } else {
                // ── Skills ───────────────────────────────────────────────
                val learning = skills.count { it.status == "learning" }
                val cant = skills.count { it.status == "cant" }
                val can = skills.count { it.status == "can" }

                item {
                    Segmented(
                        options = listOf(
                            "All " + skills.size,
                            "Learning " + learning,
                            "Not yet " + cant,
                            "Can do " + can,
                        ),
                        selectedIndex = skillFilter,
                        onSelect = { skillFilter = it },
                    )
                }

                if (skills.isEmpty()) {
                    item {
                        Panel {
                            EmptyState(
                                title = "No skills on the ladder",
                                body = "The standard progression is built in. Add it and work down it in order.",
                            )
                            PrimaryButton(
                                text = "Seed the standard ladder",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { scope.launch { repo.seedRopeSkills() } },
                            )
                        }
                    }
                } else {
                    val wanted = when (skillFilter) {
                        1 -> "learning"
                        2 -> "cant"
                        3 -> "can"
                        else -> null
                    }
                    val shown = if (wanted == null) skills else skills.filter { it.status == wanted }
                    if (shown.isEmpty()) {
                        item {
                            EmptyState(
                                title = "Nothing in that state",
                                body = "Switch the filter back to All to see the whole ladder.",
                            )
                        }
                    } else {
                        items(shown, key = { it.id }) { skill ->
                            SkillRow(skill) { status ->
                                scope.launch { repo.setRopeSkillStatus(skill.id, status) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (sheetOpen) {
        RopeSheet(
            initial = editing,
            prefillSec = prefillSec,
            prefillNote = prefillNote,
            allSkills = skills.map { it.name },
            onDismiss = {
                // The timer is deliberately NOT reset here. Closing the sheet by
                // accident must not throw away the session you just finished.
                sheetOpen = false
                editing = null
            },
            onSave = { row ->
                scope.launch { repo.saveRopeSession(row) }
                if (cameFromTimer) resetClock()
                sheetOpen = false
                editing = null
                cameFromTimer = false
            },
        )
    }

    confirmDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Hcx.Surface,
            title = { Text("Delete this session?", color = Hcx.Foreground) },
            text = {
                Text(
                    formatClock(s.durationSec) + " on " + dateLabel(s.date) +
                        ". Your best pace and total jumps are worked out from the log, " +
                        "so deleting this can change them.",
                    color = Hcx.Muted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = s.id
                    confirmDelete = null
                    scope.launch { repo.deleteRopeSession(id) }
                }) { Text("Delete", color = Hcx.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Keep it", color = Hcx.Muted) }
            },
        )
    }
}

// ─── The timer ────────────────────────────────────────────────────────────

@Composable
private fun TimerPanel(
    mode: TimerMode,
    onMode: (TimerMode) -> Unit,
    locked: Boolean,
    workSec: Int,
    restSec: Int,
    rounds: Int,
    onWork: (Int) -> Unit,
    onRest: (Int) -> Unit,
    onRounds: (Int) -> Unit,
    running: Boolean,
    elapsedMs: Long,
    interval: IntervalState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onStopAndLog: () -> Unit,
) {
    val intervals = mode == TimerMode.INTERVALS
    val working = !intervals || interval.working
    val accent = if (working) Hcx.Primary else REST_BLUE

    Panel(accent = accent.copy(alpha = 0.34f)) {
        Segmented(
            options = listOf("Straight", "Intervals"),
            selectedIndex = if (intervals) 1 else 0,
            onSelect = { onMode(if (it == 1) TimerMode.INTERVALS else TimerMode.STRAIGHT) },
        )
        if (locked) {
            Spacer(Modifier.height(5.dp))
            Text(
                "Mode is locked until you reset. Switching mid-session would change what gets logged.",
                color = Hcx.Muted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }

        // Config only while stopped AND reset. Changing the work length halfway
        // through would move every phase boundary already behind you.
        if (intervals && !locked) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StackedStepper(
                    label = "Work",
                    value = workSec.toString() + "s",
                    accent = Hcx.Primary,
                    onMinus = { onWork((workSec - 5).coerceAtLeast(5)) },
                    onPlus = { onWork((workSec + 5).coerceAtMost(600)) },
                )
                StackedStepper(
                    label = "Rest",
                    value = restSec.toString() + "s",
                    accent = REST_BLUE,
                    onMinus = { onRest((restSec - 5).coerceAtLeast(0)) },
                    onPlus = { onRest((restSec + 5).coerceAtMost(600)) },
                )
                StackedStepper(
                    label = "Rounds",
                    value = rounds.toString(),
                    accent = Hcx.Success,
                    onMinus = { onRounds((rounds - 1).coerceAtLeast(1)) },
                    onPlus = { onRounds((rounds + 1).coerceAtMost(60)) },
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (intervals) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Chip(
                        if (interval.finished) "Done" else if (working) "Work" else "Rest",
                        accent,
                        filled = true,
                    )
                    Text(
                        "Round " + (interval.roundIndex + 1).coerceAtMost(rounds) + " / " + rounds,
                        color = Hcx.Muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            BigClock(
                text = if (intervals) {
                    formatClock(interval.phaseRemainingSec)
                } else {
                    formatClock((elapsedMs / 1000L).toInt())
                },
                color = if (running) accent else Hcx.Foreground,
            )

            Text(
                if (intervals) "left in this phase" else "on the rope",
                color = Hcx.Muted,
                fontSize = 11.sp,
            )

            if (intervals) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    repeat(rounds) { i ->
                        Box(
                            Modifier
                                .size(width = 16.dp, height = 6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (i < interval.completedRounds) Hcx.Primary else Hcx.SurfaceRaised,
                                ),
                        )
                    }
                }
            }
        }

        // TWO ROWS, not three across. Three buttons on a 343dp row leaves
        // "Stop and log" about 139dp wide and it truncates to "Stop and l...".
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(
                text = if (elapsedMs > 0L) "Resume" else "Start",
                enabled = !running,
                modifier = Modifier.weight(1f),
                onClick = onStart,
            )
            GhostButton(
                text = "Pause",
                enabled = running,
                modifier = Modifier.weight(1f),
                onClick = onPause,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(
                text = "Reset",
                color = Hcx.Muted,
                modifier = Modifier.weight(1f),
                onClick = onReset,
            )
            PrimaryButton(
                text = "Stop and log",
                enabled = elapsedMs > 0L,
                color = Hcx.Success,
                modifier = Modifier.weight(1f),
                onClick = onStopAndLog,
            )
        }

        if (intervals) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Logged time is work only. Rest is not time on the rope and counting it " +
                    "would deflate every jumps-a-minute figure after it.",
                color = Hcx.Muted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }
    }
}

/**
 * The value sits ABOVE its own minus and plus.
 *
 * Three of these across a 343dp phone is 282dp with the gaps. The Kit
 * NumberField puts them in a row instead, which is 3 x 150dp and does not fit.
 */
@Composable
private fun StackedStepper(
    label: String,
    value: String,
    accent: Color,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label.uppercase(), color = Hcx.Muted, fontSize = 10.sp, letterSpacing = 0.8.sp)
        Spacer(Modifier.height(3.dp))
        Text(value, color = Hcx.Foreground, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StepBox(minus = true, accent = accent, onClick = onMinus)
            StepBox(minus = false, accent = accent, onClick = onPlus)
        }
    }
}

@Composable
private fun StepBox(minus: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(TAP)
            .clip(RoundedCornerShape(11.dp))
            .background(Hcx.SurfaceRaised)
            .border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(11.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (minus) Icons.Filled.Remove else Icons.Filled.Add,
            contentDescription = if (minus) "Less" else "More",
            tint = accent,
            modifier = Modifier.size(19.dp),
        )
    }
}

// ─── The chart ────────────────────────────────────────────────────────────

@Composable
private fun JpmChart(points: List<RopeSessionEntity>) {
    if (points.size < 2) {
        EmptyState(
            title = "Not enough to draw",
            body = "Two sessions with a time and a jump count and the line starts.",
        )
        return
    }

    val values = points.map { jpmOf(it.jumps, it.durationSec) ?: 0.0 }
    val lo = values.min()
    val hi = values.max()
    val span = (hi - lo).takeIf { it > 0.0 } ?: 1.0

    Row(Modifier.fillMaxWidth()) {
        Column(
            Modifier.width(34.dp).height(130.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            Text(hi.roundToInt().toString(), color = Hcx.Muted, fontSize = 9.sp)
            Text(((hi + lo) / 2).roundToInt().toString(), color = Hcx.Muted, fontSize = 9.sp)
            Text(lo.roundToInt().toString(), color = Hcx.Muted, fontSize = 9.sp)
        }
        Spacer(Modifier.width(6.dp))
        Canvas(Modifier.weight(1f).height(130.dp)) {
            drawLine(
                color = Hcx.Border,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1f,
            )
            val stepX = size.width / (values.size - 1)
            val pad = 6f
            val usable = max(1f, size.height - pad * 2)
            var prev: Offset? = null
            values.forEachIndexed { i, v ->
                // Inverted: a bigger number has to sit higher on screen.
                val y = pad + (1f - ((v - lo) / span).toFloat()) * usable
                val cur = Offset(i * stepX, y)
                prev?.let {
                    drawLine(Hcx.Primary, it, cur, strokeWidth = 2.5f, cap = StrokeCap.Round)
                }
                drawCircle(Hcx.Primary, radius = 3f, center = cur)
                prev = cur
            }
        }
    }

    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        Text(
            points.first().let { dateLabel(it.date) },
            color = Hcx.Muted,
            fontSize = 10.sp,
            modifier = Modifier.weight(1f),
        )
        Text(points.last().let { dateLabel(it.date) }, color = Hcx.Muted, fontSize = 10.sp)
    }
}

// ─── Rows ─────────────────────────────────────────────────────────────────

@Composable
private fun RopeRow(
    session: RopeSessionEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val kind = RopeKind.from(session.kind)
    val practised = remember(session.skillsJson) { Converters.decodeStrings(session.skillsJson) }

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Chip(kind.label, kind.color, filled = true)
                    Spacer(Modifier.width(8.dp))
                    Text(dateLabel(session.date, weekday = true), color = Hcx.Muted, fontSize = 12.sp)
                }
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatClock(session.durationSec), color = Hcx.Foreground, style = NumberMedium)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        session.jumps?.let { it.toString() + " jumps" } ?: "not counted",
                        color = Hcx.Muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    formatJpm(jpmOf(session.jumps, session.durationSec)),
                    color = Hcx.Primary,
                    style = NumberMedium,
                )
                Text("jumps /min", color = Hcx.Muted, fontSize = 10.sp)
            }
        }

        if (practised.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                practised.forEach { Chip(it, Hcx.Muted) }
            }
        }

        session.notes?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(7.dp))
            Text(it, color = Hcx.Muted, fontSize = 12.sp, lineHeight = 16.sp)
        }

        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconAction(Icons.Filled.Edit, "Edit this session", Hcx.Foreground, onEdit)
            IconAction(Icons.Filled.Delete, "Delete this session", Hcx.Danger, onDelete)
        }
    }
}

/**
 * THE STATE CONTROL IS ALWAYS ON SCREEN.
 *
 * Not a menu, not a long press. Marking a move off is the entire reason this
 * row exists, and a control you have to discover is a control that does not
 * exist on a phone held in one hand.
 */
@Composable
private fun SkillRow(skill: RopeSkillEntity, onStatus: (String) -> Unit) {
    val difficultyColor = when (skill.difficulty) {
        "advanced" -> ADVANCED
        "intermediate" -> INTERMEDIATE
        else -> BEGINNER
    }

    val context = com.hustlecorex.workout.platform.LocalContext.current
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    skill.name,
                    color = Hcx.Foreground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Chip(skill.difficulty, difficultyColor, filled = true)
            }
            // The guide is a plain Google search for the skill, not a YouTube
            // link: he wants written how-tos and a choice of results, and the
            // YouTube app tripped his launcher's time reminder.
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier
                    .heightIn(min = TAP)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Hcx.Primary.copy(alpha = 0.14f))
                    .border(1.dp, Hcx.Primary.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .clickable {
                        val q = uriEncode(skill.name + " jump rope trick tutorial")
                        ExternalLinks.open("https://www.google.com/search?q=" + q)
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = Hcx.Primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("Guide", color = Hcx.Foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        skill.description?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, color = Hcx.Muted, fontSize = 12.sp, lineHeight = 16.sp)
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            StatusButton("Can't", skill.status == "cant", Hcx.Muted, Modifier.weight(1f)) {
                onStatus("cant")
            }
            StatusButton("Learning", skill.status == "learning", Hcx.Warning, Modifier.weight(1f)) {
                onStatus("learning")
            }
            StatusButton("Can", skill.status == "can", Hcx.Success, Modifier.weight(1f)) {
                onStatus("can")
            }
        }
    }
}

@Composable
private fun StatusButton(
    text: String,
    on: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .heightIn(min = TAP)
            .clip(RoundedCornerShape(12.dp))
            .background(if (on) color.copy(alpha = 0.18f) else Hcx.SurfaceRaised)
            .border(1.dp, if (on) color else Hcx.Border, RoundedCornerShape(12.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (on) color else Hcx.Muted,
            fontSize = 13.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun IconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(TAP)
            .clip(RoundedCornerShape(12.dp))
            .background(Hcx.SurfaceRaised)
            .border(1.dp, Hcx.Border, RoundedCornerShape(12.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
    }
}

// ─── The log sheet ────────────────────────────────────────────────────────

private enum class TypedField { MINUTES, SECONDS, JUMPS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RopeSheet(
    initial: RopeSessionEntity?,
    prefillSec: Int,
    prefillNote: String,
    allSkills: List<String>,
    onDismiss: () -> Unit,
    onSave: (RopeSessionEntity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val seeded = initial?.durationSec ?: prefillSec

    var date by remember { mutableStateOf(initial?.date ?: todayISO()) }
    var kindIndex by remember {
        mutableIntStateOf(RopeKind.ALL.indexOf(RopeKind.from(initial?.kind)).coerceAtLeast(0))
    }
    var minutes by remember { mutableIntStateOf(seeded / 60) }
    var seconds by remember { mutableIntStateOf(seeded % 60) }
    var jumps by remember { mutableIntStateOf(initial?.jumps ?: 0) }
    var notes by remember { mutableStateOf(initial?.notes ?: prefillNote) }
    var picked by remember {
        mutableStateOf(
            initial?.let { Converters.decodeStrings(it.skillsJson) }?.toSet() ?: emptySet(),
        )
    }
    var typing by remember { mutableStateOf<TypedField?>(null) }

    val durationSec = minutes * 60 + seconds
    val valid = durationSec > 0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Hcx.Surface,
        contentColor = Hcx.Foreground,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
        ) {
            Text(
                if (initial == null) "Log a session" else "Edit this session",
                color = Hcx.Foreground,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(14.dp))

            FieldLabel("Date")
            DateRow(date) { date = it }
            Spacer(Modifier.height(14.dp))

            FieldLabel("Type")
            Segmented(
                options = RopeKind.ALL.map { it.label },
                selectedIndex = kindIndex,
                onSelect = { kindIndex = it },
            )
            Spacer(Modifier.height(14.dp))

            FieldLabel("Duration")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    value = minutes.toDouble(),
                    onChange = { minutes = it.roundToInt() },
                    step = 1.0,
                    min = 0.0,
                    max = 240.0,
                    label = "m",
                    modifier = Modifier.weight(1f),
                    onTapValue = { typing = TypedField.MINUTES },
                )
                NumberField(
                    value = seconds.toDouble(),
                    onChange = { seconds = it.roundToInt() },
                    step = 5.0,
                    min = 0.0,
                    max = 59.0,
                    label = "s",
                    modifier = Modifier.weight(1f),
                    onTapValue = { typing = TypedField.SECONDS },
                )
            }
            Spacer(Modifier.height(14.dp))

            FieldLabel("Jumps")
            NumberField(
                value = jumps.toDouble(),
                onChange = { jumps = it.roundToInt() },
                step = 10.0,
                min = 0.0,
                max = 20000.0,
                onTapValue = { typing = TypedField.JUMPS },
            )
            Text(
                "Off the rope's counter, or your own count. Tap the number to type it.",
                color = Hcx.Muted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
            Spacer(Modifier.height(10.dp))

            Well {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PACE", color = Hcx.Muted, fontSize = 10.sp, letterSpacing = 0.8.sp)
                        Text(
                            if (jumps > 0 && valid) {
                                "Worked out from what you typed"
                            } else {
                                "Needs a time and a jump count"
                            },
                            color = Hcx.Muted,
                            fontSize = 11.sp,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            formatJpm(jpmOf(jumps.takeIf { it > 0 }, durationSec)),
                            color = if (jumps > 0 && valid) Hcx.Primary else Hcx.Muted,
                            style = NumberMedium,
                        )
                        Text("jumps /min", color = Hcx.Muted, fontSize = 10.sp)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            FieldLabel("Skills practised")
            if (allSkills.isEmpty()) {
                Text(
                    "The skill ladder is empty. Seed it on the Skills tab.",
                    color = Hcx.Muted,
                    fontSize = 12.sp,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    allSkills.forEach { name ->
                        val on = name in picked
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = TAP)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (on) Hcx.Primary.copy(alpha = 0.14f) else Hcx.SurfaceRaised)
                                .border(
                                    1.dp,
                                    if (on) Hcx.Primary else Hcx.Border,
                                    RoundedCornerShape(12.dp),
                                )
                                // Re-reads `picked` at TAP time rather than
                                // reusing `on`, which was worked out during the
                                // last composition. Two taps landing inside one
                                // frame would otherwise both act on the same
                                // stale set and the second one would be lost.
                                .clickable {
                                    picked = if (name in picked) picked - name else picked + name
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                name,
                                color = if (on) Hcx.Foreground else Hcx.Muted,
                                fontSize = 14.sp,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (on) Chip("practised", Hcx.Primary, filled = true)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            FieldLabel("Notes")
            TextInput(notes, { notes = it }, "What you worked on", singleLine = false)
            Spacer(Modifier.height(10.dp))

            if (!valid) {
                Text("A session needs a duration above zero.", color = Hcx.Warning, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Cancel", onClick = onDismiss, color = Hcx.Muted, modifier = Modifier.weight(1f))
                PrimaryButton(
                    text = if (initial == null) "Save session" else "Save changes",
                    enabled = valid,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onSave(
                            RopeSessionEntity(
                                id = initial?.id ?: eid(),
                                date = date,
                                kind = RopeKind.ALL[kindIndex].wire,
                                durationSec = durationSec,
                                // Null, not zero. Zero means a session where
                                // nothing landed, which is a different claim.
                                jumps = jumps.takeIf { it > 0 },
                                skillsJson = Converters.encodeStrings(picked.toList()),
                                notes = notes.trim().takeIf { it.isNotBlank() },
                                createdAt = initial?.createdAt ?: System.currentTimeMillis(),
                            ),
                        )
                    },
                )
            }
        }
    }

    typing?.let { field ->
        val (title, current) = when (field) {
            TypedField.MINUTES -> "Minutes" to minutes.toString()
            TypedField.SECONDS -> "Seconds" to seconds.toString()
            TypedField.JUMPS -> "Jumps" to jumps.toString()
        }
        TypeNumberDialog(
            title = title,
            initial = current,
            onDismiss = { typing = null },
            onSet = { v ->
                when (field) {
                    TypedField.MINUTES -> minutes = v.coerceIn(0, 240)
                    TypedField.SECONDS -> seconds = v.coerceIn(0, 59)
                    TypedField.JUMPS -> jumps = v.coerceIn(0, 20000)
                }
                typing = null
            },
        )
    }
}

// ─── Small shared pieces ──────────────────────────────────────────────────

@Composable
private fun FieldLabel(text: String) {
    Text(
        text.uppercase(),
        color = Hcx.Muted,
        fontSize = 10.sp,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(bottom = 5.dp),
    )
}

/** Forward stops at today. A session logged into the future is always a slip. */
@Composable
private fun DateRow(date: String, onChange: (String) -> Unit) {
    val today = todayISO()
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.Filled.ChevronLeft, "A day earlier", Hcx.Foreground) {
            onChange(shiftIso(date, -1))
        }
        Box(
            Modifier.weight(1f).heightIn(min = TAP).clickable { onChange(today) },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    dateLabel(date, weekday = true),
                    color = Hcx.Foreground,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (date == today) "Today" else "Tap for today",
                    color = Hcx.Muted,
                    fontSize = 10.sp,
                )
            }
        }
        IconAction(
            Icons.Filled.ChevronRight,
            "A day later",
            if (date >= today) Hcx.Muted else Hcx.Foreground,
        ) {
            if (date < today) onChange(shiftIso(date, 1))
        }
    }
}

@Composable
private fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    singleLine: Boolean = true,
) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = singleLine,
        textStyle = TextStyle(color = Hcx.Foreground, fontSize = 15.sp),
        cursorBrush = SolidColor(Hcx.Primary),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (singleLine) TAP else 76.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Hcx.SurfaceRaised)
                    .border(1.dp, Hcx.Border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        hint,
                        color = Hcx.Muted,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
        },
    )
}

/** The keypad half of NumberField, for the edits a stepper cannot reach. */
@Composable
private fun TypeNumberDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onSet: (Int) -> Unit,
) {
    var text by remember(title) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Hcx.Surface,
        title = { Text(title, color = Hcx.Foreground) },
        text = {
            BasicTextField(
                value = text,
                onValueChange = { raw ->
                    // Filtered on the way in. A field that cannot hold a bad
                    // value never needs an error message.
                    text = raw.filter { it.isDigit() }.take(6)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = TextStyle(
                    color = Hcx.Foreground,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                ),
                cursorBrush = SolidColor(Hcx.Primary),
                decorationBox = { inner ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = TAP)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Hcx.SurfaceRaised)
                            .border(1.dp, Hcx.Border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) { inner() }
                },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSet(text.toIntOrNull() ?: 0) }) {
                Text("Set", color = Hcx.Primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = Hcx.Muted) }
        },
    )
}

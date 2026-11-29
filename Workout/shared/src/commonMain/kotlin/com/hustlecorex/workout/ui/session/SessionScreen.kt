package com.hustlecorex.workout.ui.session

import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FlagCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import com.hustlecorex.workout.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.hustlecorex.workout.data.AppScope
import com.hustlecorex.workout.data.WorkoutRepository
import com.hustlecorex.workout.data.WeightStep
import com.hustlecorex.workout.domain.ActiveSession
import com.hustlecorex.workout.domain.musicForSession
import com.hustlecorex.workout.ui.components.MusicIcon
import com.hustlecorex.workout.ui.components.MusicWhyDialog
import com.hustlecorex.workout.domain.BAND_COLORS
import com.hustlecorex.workout.domain.Cue
import com.hustlecorex.workout.domain.CueTracker
import com.hustlecorex.workout.domain.PREPARE_SECS
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.LoadMode
import com.hustlecorex.workout.domain.MAX_SESSION_MS
import com.hustlecorex.workout.domain.PrevSet
import com.hustlecorex.workout.domain.SessionExercise
import com.hustlecorex.workout.domain.SetRef
import com.hustlecorex.workout.domain.SetEntry
import com.hustlecorex.workout.domain.Suggestion
import com.hustlecorex.workout.domain.Tone
import com.hustlecorex.workout.domain.adjustAfterSet
import com.hustlecorex.workout.domain.applyMode
import com.hustlecorex.workout.domain.bandAdvice
import com.hustlecorex.workout.domain.bandLabel
import com.hustlecorex.workout.domain.bandWire
import com.hustlecorex.workout.domain.blockCue
import com.hustlecorex.workout.domain.finishSession
import com.hustlecorex.workout.domain.holdReachedTarget
import com.hustlecorex.workout.domain.holdTargetAfter
import com.hustlecorex.workout.domain.formatLongClock
import com.hustlecorex.workout.domain.groupThousands
import com.hustlecorex.workout.domain.parseBand
import com.hustlecorex.workout.domain.parseRepTarget
import com.hustlecorex.workout.domain.prepareCue
import com.hustlecorex.workout.domain.roundToPlate
import com.hustlecorex.workout.domain.roundWhole
import com.hustlecorex.workout.domain.nextInSuperset
import com.hustlecorex.workout.domain.restBefore
import com.hustlecorex.workout.domain.restCue
import com.hustlecorex.workout.domain.secondsLeft
import com.hustlecorex.workout.domain.supersetLabel
import com.hustlecorex.workout.domain.supersetRows
import com.hustlecorex.workout.domain.swapTarget
import com.hustlecorex.workout.domain.techniqueLabel
import com.hustlecorex.workout.domain.techniqueShort
import com.hustlecorex.workout.domain.todayISO
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.NumberMedium
import com.hustlecorex.workout.ui.components.Eyebrow
import com.hustlecorex.workout.ui.components.Meter
import com.hustlecorex.workout.ui.components.NumberEntryDialog
import com.hustlecorex.workout.ui.components.PrimaryButton
import com.hustlecorex.workout.ui.components.Ring
import com.hustlecorex.workout.ui.components.pressable
import com.hustlecorex.workout.ui.components.repeatingClick
import com.hustlecorex.workout.ui.components.trimNumber
import com.hustlecorex.workout.ui.searchExercise
import com.hustlecorex.workout.domain.hasMoveGuide
import com.hustlecorex.workout.domain.primerSteps
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.hustlecorex.workout.platform.UUID
import kotlin.math.max
import com.hustlecorex.workout.platform.System
import com.hustlecorex.workout.platform.format

private const val DEFAULT_REST = 90

/** One cell of the sheet: exercise row, set column. */
private data class Cell(val ex: Int, val set: Int)

/**
 * v26: one colour per superset letter, so A1 and A2 match at a glance. Lime is
 * the selection and amber the technique tag, so neither is used here.
 */
private fun supersetColor(label: String?): Color = when (label?.firstOrNull()) {
    'A' -> Hcx.Violet
    'B' -> Hcx.Cyan
    'C' -> Hcx.Pink
    else -> Hcx.Blue
}

/** What the rest band says comes next: "A2 Lat Pulldown". */
private fun nextName(exs: List<SessionExercise>, c: Cell): String? =
    exs.getOrNull(c.ex)?.let { e -> listOfNotNull(supersetLabel(exs, c.ex), e.name).joinToString(" ") }

/** What a row's cells hold. MACHINE is the number on a machine's stack and reps. */
private enum class CellKind { WEIGHT, MACHINE, REPS, SECONDS, CHECK }

private fun kindOf(ex: SessionExercise): CellKind = when {
    ex.timed -> CellKind.SECONDS
    parseRepTarget(ex.reps) == null -> CellKind.CHECK
    ex.mode == LoadMode.MACHINE -> CellKind.MACHINE
    ex.mode == LoadMode.WEIGHTED -> CellKind.WEIGHT
    else -> CellKind.REPS
}

/** The target as it reads in the sheet: "3 x 8-12", "2 x 60 s", "10-15 min". */
private fun targetText(ex: SessionExercise): String = when {
    ex.timed -> ex.sets.size.toString() + " × " + ex.reps + " s"
    parseRepTarget(ex.reps) == null -> ex.reps
    else -> ex.sets.size.toString() + " × " + ex.reps
}

/** kg × reps. A weighted set with no load chosen yet shows just "× reps". A machine set is "#7×10", "#?×10" before a number is picked. */
private fun cellText(kind: CellKind, reps: Int, weight: Double): String = when (kind) {
    CellKind.WEIGHT -> if (weight > 0) trimNumber(weight) + "×" + reps else "×$reps"
    CellKind.MACHINE -> "#" + (if (weight > 0) trimNumber(weight) else "?") + "×" + reps
    CellKind.REPS -> reps.toString()
    CellKind.SECONDS -> (if (weight > 0) "+" + trimNumber(weight) + " " else "") + reps + "s"
    CellKind.CHECK -> ""
}

private fun isOpen(s: ActiveSession, c: Cell): Boolean =
    s.exercises.getOrNull(c.ex)?.sets?.getOrNull(c.set)?.done == false

private fun firstOpen(s: ActiveSession): Cell? {
    s.exercises.forEachIndexed { e, ex ->
        val r = ex.sets.indexOfFirst { !it.done }
        if (r >= 0) return Cell(e, r)
    }
    return null
}

/** Next set of the same exercise, then the next exercise with anything left, then anything left anywhere. */
private fun nextCell(s: ActiveSession, from: Cell): Cell? {
    val exs = s.exercises
    val ex = exs.getOrNull(from.ex) ?: return firstOpen(s)
    for (r in from.set + 1 until ex.sets.size) if (isOpen(s, Cell(from.ex, r))) return Cell(from.ex, r)
    for (r in 0 until ex.sets.size) if (isOpen(s, Cell(from.ex, r))) return Cell(from.ex, r)
    for (e in from.ex + 1 until exs.size) {
        val r = exs[e].sets.indexOfFirst { !it.done }
        if (r >= 0) return Cell(e, r)
    }
    return firstOpen(s)
}

/** Last time's set i, as logged. */
private fun lastOf(ex: SessionExercise, i: Int): PrevSet? {
    val h = ex.ref.history.firstOrNull()
    if (h != null) return h.getOrNull(i)
    return ex.ref.prevSets.getOrNull(i)
}

/**
 * THE LIVE WORKOUT, AS A SHEET.
 *
 * One row per exercise, one column per set, the whole session in view. Every
 * cell is pre-filled with the suggestion, with last time's number under it.
 * Tap a cell and the dock edits it: weight in 1 kg steps, reps in 1, seconds
 * in 1, every button repeating when held, and one big Log button. Logging
 * moves to the next cell and starts the rest clock, so following the plan is
 * one tap per set.
 *
 * THE END OF THE SESSION IS PART OF THE SHEET (v12): the last row of the list
 * is the summary and the End session button, so finishing is where the list
 * finishes, not a button in a corner.
 *
 * SMOOTHNESS: the clocks tick inside their own small composables. The sheet
 * itself only recomposes when a number changes, never four times a second.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SessionScreen(repo: WorkoutRepository, onExit: () -> Unit, onFinished: (String?) -> Unit = { onExit() }) {
    KeepScreenOn()
    val haptic = rememberHaptics()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val stored by remember { repo.liveSession() }.collectAsState(initial = null)
    var session by remember(stored?.startedAt, stored?.ruleVersion) { mutableStateOf(stored) }

    var hadSession by remember { mutableStateOf(false) }
    LaunchedEffect(stored) { if (stored != null) hadSession = true }

    val s = session
    if (s == null) {
        if (hadSession) {
            LaunchedEffect(Unit) { onExit() }
        } else {
            LaunchedEffect(Unit) {
                delay(1500)
                if (session == null) onExit()
            }
        }
        Box(Modifier.fillMaxSize().background(Hcx.Background))
        return
    }

    BackHandler { onExit() }

    fun update(next: ActiveSession) {
        session = next
        AppScope.io.launch { repo.saveLiveSession(next) }
    }

    fun mutate(index: Int, transform: (SessionExercise) -> SessionExercise) {
        val cur = session ?: return
        update(cur.copy(exercises = cur.exercises.mapIndexed { i, ex -> if (i == index) transform(ex) else ex }))
    }

    var cell by remember(s.startedAt, s.ruleVersion) { mutableStateOf(firstOpen(s)) }
    val sel = cell?.takeIf { c -> s.exercises.getOrNull(c.ex)?.sets?.getOrNull(c.set) != null }

    var restEndsAt by remember { mutableStateOf<Long?>(null) }
    var restTotal by remember { mutableStateOf(0) }
    var restNext by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }
    // 2026-11-22: the mobility guide (figure, how, video) for the move whose name was tapped.
    var moveGuide by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var musicWhyOpen by remember { mutableStateOf(false) }
    var finishing by remember { mutableStateOf(false) }

    fun finish() {
        if (finishing) return
        finishing = true
        val cur = session ?: return
        val log = finishSession(cur, System.currentTimeMillis()) { UUID.randomUUID().toString() }
        haptic(FINISHED)
        AppScope.io.launch {
            if (log != null) repo.saveLog(log)
            val ref = cur.activityRefId
            if (log != null && ref != null) {
                val t = repo.templateOnce(ref)
                repo.setCompletion(
                    refId = ref,
                    kind = t?.kind ?: "other",
                    title = t?.title ?: cur.title,
                    doneOn = cur.date ?: todayISO(),
                    done = true,
                    durationMin = t?.durationMin ?: 0,
                    note = t?.note ?: "",
                )
            }
            repo.saveLiveSession(null)
        }
        session = null
        // A routine goes straight home. A lifting day shows its summary.
        if (log != null && cur.routineId == null) onFinished(log.id) else onExit()
    }

    fun discard() {
        AppScope.io.launch { repo.saveLiveSession(null) }
        session = null
        onExit()
    }

    // The session cap, without a clock ticking through the whole screen.
    LaunchedEffect(s.startedAt) {
        val left = s.startedAt + MAX_SESSION_MS - System.currentTimeMillis()
        if (left > 0) delay(left)
        finish()
    }

    // The rest clock ends on its own timer, not on a screen-wide tick. Ten
    // seconds before the end a two-note heads-up, then 3, 2, 1 and the bell
    // (domain/TimerCues.kt, restCue).
    LaunchedEffect(restEndsAt) {
        val end = restEndsAt ?: return@LaunchedEffect
        val tracker = CueTracker()
        while (restEndsAt == end) {
            val left = end - System.currentTimeMillis()
            val cue = tracker.update(secondsLeft(left)) { restCue(it, restTotal) }
            if (cue != Cue.NONE) {
                Cues.play(cue)
                haptic(if (cue == Cue.BELL) REST_DONE else TICK)
            }
            if (left <= 0) {
                restEndsAt = null
                break
            }
            delay(100)
        }
    }

    val totalSets = s.exercises.sumOf { it.sets.size }
    val doneSets = s.exercises.sumOf { ex -> ex.sets.count { it.done } }
    val maxSets = max(1, s.exercises.maxOfOrNull { it.sets.size } ?: 1)

    val listState = rememberLazyListState()

    fun log(c: Cell, entry: SetEntry) {
        val cur = session ?: return
        val ex = cur.exercises[c.ex]
        val wasDone = ex.sets[c.set].done
        // A set remembers if it was done on a machine, so switching the mode
        // later cannot turn a stack number into kilos. Re-saving a logged set
        // keeps what it was logged as.
        val onMachine = if (wasDone) entry.machine else ex.mode == LoadMode.MACHINE
        // The same for the band: a set remembers the band it was done on, and
        // only a bodyweight set has one.
        val onBand = if (wasDone) entry.band else ex.band.takeIf { ex.canUseBand && ex.mode == LoadMode.BODYWEIGHT }
        val next = cur.copy(
            exercises = cur.exercises.mapIndexed { i, e ->
                if (i != c.ex) e
                else e.copy(sets = e.sets.mapIndexed { j, v -> if (j == c.set) entry.copy(done = true, machine = onMachine, band = onBand) else v })
                    // v32: the untouched sets left follow this one (RepOut.kt, adjustAfterSet).
                    .let { if (wasDone) it else adjustAfterSet(it, c.set) }
            },
        )
        update(next)
        haptic(TICK)
        if (wasDone) return
        // v26: inside a superset the partner's set is next, round by round
        // (domain/Supersets.kt). Anything else moves on as it always did.
        val from = SetRef(c.ex, c.set)
        val to = nextInSuperset(next.exercises, from)?.let { Cell(it.ex, it.set) } ?: nextCell(next, c)
        cell = to
        if (ex.kind != ExerciseKind.WARMUP && kindOf(ex) != CellKind.CHECK) {
            val rest = restBefore(next.exercises, from, to?.let { SetRef(it.ex, it.set) }) ?: DEFAULT_REST
            if (rest > 0 && to != null) {
                restTotal = rest
                restNext = nextName(next.exercises, to)
                restEndsAt = System.currentTimeMillis() + rest * 1000L
            }
        }
        if (to == null) {
            // Everything logged: bring the end of the sheet into view.
            scope.launch { listState.animateScrollToItem(next.exercises.size) }
        }
    }

    // ── Hold and drag to reorder ─────────────────────────────────────────
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }

    fun move(from: Int, to: Int) {
        val cur = session ?: return
        val list = cur.exercises.toMutableList()
        list.add(to, list.removeAt(from))
        update(cur.copy(exercises = list))
        cell = cell?.let { c ->
            val e = when {
                c.ex == from -> to
                from < to && c.ex in (from + 1)..to -> c.ex - 1
                from > to && c.ex in to until from -> c.ex + 1
                else -> c.ex
            }
            Cell(e, c.set)
        }
    }

    fun dragBy(id: String, dy: Float) {
        dragOffset += dy
        val cur = session ?: return
        val from = cur.exercises.indexOfFirst { it.planId == id }
        if (from < 0) return
        val items = listState.layoutInfo.visibleItemsInfo
        val me = items.firstOrNull { it.index == from } ?: return
        val center = me.offset + dragOffset + me.size / 2f
        val target = items.firstOrNull { it.index != from && it.index < cur.exercises.size && center > it.offset && center < it.offset + it.size }
            ?: return
        dragOffset -= (target.offset - me.offset)
        move(from, target.index)
        haptic(TICK)
    }

    fun endDrag() {
        dragId = null
        dragOffset = 0f
        val cur = session ?: return
        AppScope.io.launch { repo.saveExerciseOrder(cur) }
    }

    LaunchedEffect(sel) {
        val c = sel ?: return@LaunchedEffect
        val info = listState.layoutInfo
        val row = info.visibleItemsInfo.firstOrNull { it.index == c.ex }
        val fullyVisible = row != null && row.offset >= 0 && row.offset + row.size <= info.viewportEndOffset
        if (!fullyVisible) listState.animateScrollToItem(max(0, c.ex - 1))
    }

    Column(Modifier.fillMaxSize().background(Hcx.Background)) {

        // ── Header ───────────────────────────────────────────────────────
        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xFF12160A), Hcx.Background)))
                .statusBarsPadding()
                .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable { onExit() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Minimise workout", tint = Hcx.Muted)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        s.title,
                        color = Hcx.Foreground,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "$doneSets of $totalSets sets" + (s.focus?.let { " · $it" } ?: ""),
                        color = Hcx.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                // v28: red = no music, Spotify blocked while this is open. Green = your call.
                MusicIcon(musicForSession(s), onClick = { musicWhyOpen = true })
                ElapsedClock(s.startedAt)
                Box {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).clickable { menuOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = Hcx.Muted)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("End session now", color = Hcx.Foreground) },
                            onClick = {
                                menuOpen = false
                                confirm = if (doneSets == 0) "empty" else if (doneSets < totalSets) "finish" else null
                                if (confirm == null) finish()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Discard workout", color = Hcx.Danger) },
                            onClick = {
                                menuOpen = false
                                confirm = "discard"
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Meter(
                fraction = if (totalSets == 0) 0f else doneSets.toFloat() / totalSets,
                color = Hcx.Primary,
                height = 5.dp,
                modifier = Modifier.padding(horizontal = 10.dp),
            )

            AnimatedVisibility(visible = restEndsAt != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                val end = restEndsAt
                if (end != null) {
                    RestBand(
                        endsAt = end,
                        total = restTotal,
                        next = restNext,
                        onAdjust = { d ->
                            restEndsAt = restEndsAt?.let { max(System.currentTimeMillis(), it + d * 1000L) }
                            restTotal = max(1, restTotal + d)
                        },
                        onSkip = { restEndsAt = null },
                    )
                }
            }
        }

        // ── Column labels ────────────────────────────────────────────────
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(NAME_W + 6.dp))
            repeat(maxSets) { i ->
                Text(
                    "SET " + (i + 1),
                    color = Hcx.Faint,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
            }
        }

        // ── The sheet ────────────────────────────────────────────────────
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(s.exercises, key = { _, ex -> ex.planId }) { index, ex ->
                val dragging = dragId == ex.planId
                Box(
                    Modifier
                        .then(if (dragging) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = tween(220)))
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (dragging) dragOffset else 0f
                            val k = if (dragging) 1.03f else 1f
                            scaleX = k
                            scaleY = k
                            alpha = if (dragId != null && !dragging) 0.8f else 1f
                        }
                        .reorderGesture(
                            onStart = {
                                dragId = ex.planId
                                dragOffset = 0f
                                haptic(TICK)
                            },
                            onDrag = { dy -> dragBy(ex.planId, dy) },
                            onEnd = { endDrag() },
                        ),
                ) {
                    SheetRow(
                        ex = ex,
                        ssLabel = supersetLabel(s.exercises, index),
                        maxSets = maxSets,
                        selectedSet = sel?.takeIf { it.ex == index }?.set,
                        onCell = { set -> cell = Cell(index, set) },
                        onName = { if (hasMoveGuide(ex.name)) moveGuide = ex.name else searchExercise(context, ex.name) },
                    )
                }
            }
            item(key = "end") {
                EndCard(
                    session = s,
                    doneSets = doneSets,
                    totalSets = totalSets,
                    onEnd = {
                        when {
                            doneSets == 0 -> confirm = "empty"
                            doneSets < totalSets -> confirm = "finish"
                            else -> finish()
                        }
                    },
                )
            }
        }

        // ── The dock ─────────────────────────────────────────────────────
        // The last cell is kept through the exit animation, so the dock
        // slides away showing what it showed rather than going blank first.
        val lastSel = remember { arrayOfNulls<Cell>(1) }
        if (sel != null) lastSel[0] = sel
        val c = sel ?: lastSel[0]?.takeIf { l -> s.exercises.getOrNull(l.ex)?.sets?.getOrNull(l.set) != null }
        AnimatedVisibility(
            visible = sel != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            if (c != null) {
                val ex = s.exercises[c.ex]
                key(s.startedAt, c.ex, c.set, ex.mode) {
                    Dock(
                        ex = ex,
                        superset = supersetLine(s.exercises, c.ex),
                        setIndex = c.set,
                        entry = ex.sets[c.set],
                        last = lastOf(ex, c.set),
                        suggestion = ex.ref.suggestions.getOrNull(c.set),
                        onChange = { entry ->
                            mutate(c.ex) { e ->
                                val old = e.sets[c.set].weight
                                // A new load on one set carries to the later
                                // open sets that were on the same load, so the
                                // working weight is set once, not per set.
                                val carry = entry.weight != old
                                e.copy(sets = e.sets.mapIndexed { j, v ->
                                    when {
                                        j == c.set -> entry
                                        carry && j > c.set && !v.done && v.weight == old -> v.copy(weight = entry.weight)
                                        else -> v
                                    }
                                })
                            }
                        },
                        onLog = { entry -> log(c, entry) },
                        onUndo = {
                            mutate(c.ex) { e -> e.copy(sets = e.sets.mapIndexed { j, v -> if (j == c.set) v.copy(done = false) else v }) }
                        },
                        onMode = { mode -> mutate(c.ex) { applyMode(it, mode) } },
                        onBand = { wire ->
                            repo.rememberBand(ex.name, wire)
                            mutate(c.ex) { it.copy(band = wire) }
                        },
                        onName = { if (hasMoveGuide(ex.name)) moveGuide = ex.name else searchExercise(context, ex.name) },
                        onLevel = { level ->
                            val cur = session
                            if (cur != null) {
                                scope.launch {
                                    val rebuilt = repo.rebuildAtLevel(cur, c.ex, level)
                                    if (rebuilt != null) mutate(c.ex) { rebuilt }
                                }
                            }
                        },
                        onSwap = {
                            val cur = session
                            if (cur != null) {
                                scope.launch {
                                    val swapped = repo.swapExercise(cur, c.ex)
                                    if (swapped != null) mutate(c.ex) { swapped }
                                }
                            }
                        },
                        onAddSet = {
                            mutate(c.ex) { e ->
                                val lastSet = e.sets.lastOrNull() ?: SetEntry()
                                e.copy(sets = e.sets + lastSet.copy(done = false, rpe = null))
                            }
                        },
                        onRemoveSet = {
                            val e = s.exercises[c.ex]
                            if (e.sets.size > 1 && !e.sets.last().done) {
                                if (c.set == e.sets.lastIndex) cell = Cell(c.ex, c.set - 1)
                                mutate(c.ex) { x -> x.copy(sets = x.sets.dropLast(1)) }
                            }
                        },
                        onClose = { cell = null },
                    )
                }
            }
        }
    }

    if (musicWhyOpen) {
        MusicWhyDialog(title = s.title, call = musicForSession(s), onDismiss = { musicWhyOpen = false })
    }

    moveGuide?.let { name -> MoveGuideSheet(name) { moveGuide = null } }

    when (confirm) {
        "finish" -> ConfirmDialog(
            title = "End the session?",
            body = (totalSets - doneSets).toString() + " sets are not logged. Only the logged ones are saved, and skipped work does not count toward the day." +
                // A skill block with nothing logged is the one that gets skipped quietly, so name it.
                s.exercises.filter { it.timed && it.ladderId != null && it.sets.none { x -> x.done } }.map { it.name }.let { skipped ->
                    if (skipped.isEmpty()) "" else "\n\nSkill work with no sets logged: " + skipped.joinToString(", ") + "."
                },
            confirmText = "End session",
            confirmColor = Hcx.Primary,
            onConfirm = { confirm = null; finish() },
            onDismiss = { confirm = null },
        )
        "empty" -> ConfirmDialog(
            title = "Nothing logged",
            body = "No sets are logged yet, so there is nothing to save.",
            confirmText = "Discard",
            confirmColor = Hcx.Danger,
            onConfirm = { confirm = null; discard() },
            onDismiss = { confirm = null },
        )
        "discard" -> ConfirmDialog(
            title = "Discard this workout?",
            body = "The $doneSets logged sets will not be saved.",
            confirmText = "Discard",
            confirmColor = Hcx.Danger,
            onConfirm = { confirm = null; discard() },
            onDismiss = { confirm = null },
        )
    }
}

/** The elapsed clock, ticking on its own so nothing else recomposes with it. */
@Composable
private fun ElapsedClock(startedAt: Long) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    Text(
        formatLongClock(((now - startedAt).coerceAtLeast(0) / 1000).toInt()),
        color = Hcx.Foreground,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        style = NumberMedium.copy(fontSize = 15.sp, letterSpacing = 0.sp),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Hcx.SurfaceRaised)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

private val NAME_W = 118.dp

@Composable
private fun SheetRow(
    ex: SessionExercise,
    ssLabel: String?,
    maxSets: Int,
    selectedSet: Int?,
    onCell: (Int) -> Unit,
    onName: () -> Unit,
) {
    val kind = kindOf(ex)
    val allDone = ex.sets.isNotEmpty() && ex.sets.all { it.done }
    val active = selectedSet != null
    val lastWorkKg = ex.ref.history.firstOrNull()?.filter { it.reps > 0 }?.maxOfOrNull { it.weight } ?: 0.0
    val rowBg by animateColorAsState(
        when {
            active -> Hcx.SurfaceRaised
            allDone -> Hcx.Surface.copy(alpha = 0.5f)
            else -> Hcx.Surface
        },
        tween(200), label = "rowbg",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(18.dp))
            .background(rowBg)
            .border(1.dp, if (active) Hcx.Primary.copy(alpha = 0.35f) else Hcx.BorderSoft, RoundedCornerShape(18.dp))
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // v26: a superset lift carries its letter's colour down its left edge.
        // The bar comes out of the name column, so the set columns stay lined up.
        if (ssLabel != null) {
            Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(supersetColor(ssLabel)))
        }
        Column(
            Modifier
                .width(if (ssLabel != null) NAME_W - 3.dp else NAME_W)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onName() }
                .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (allDone) {
                    Icon(Icons.Filled.Check, null, tint = Hcx.Primary, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                }
                Text(
                    ex.name,
                    color = if (allDone) Hcx.Muted else Hcx.Foreground,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (ssLabel != null) {
                    SupersetChip(ssLabel)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    targetText(ex) + (ex.rir?.let { " · RIR $it" } ?: ""),
                    color = Hcx.Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val tag = techniqueShort(ex.technique) ?: ex.level?.let { "Level " + (it + 1) + "/" + (ex.levelCount ?: (it + 1)) }
                ?: if (ex.mode == LoadMode.MACHINE) "Machine" else null
            if (tag != null) {
                Spacer(Modifier.height(3.dp))
                Text(
                    tag,
                    color = if (ex.technique != null) Hcx.Amber else Hcx.Cyan,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background((if (ex.technique != null) Hcx.Amber else Hcx.Cyan).copy(alpha = 0.12f))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(maxSets) { i ->
                val entry = ex.sets.getOrNull(i)
                if (entry == null) {
                    Spacer(Modifier.weight(1f))
                } else {
                    SetCell(
                        kind = kind,
                        entry = entry,
                        last = lastOf(ex, i),
                        lastWorkKg = lastWorkKg,
                        selected = selectedSet == i,
                        modifier = Modifier.weight(1f),
                        onClick = { onCell(i) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SetCell(
    kind: CellKind,
    entry: SetEntry,
    last: PrevSet?,
    lastWorkKg: Double,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        when {
            entry.done -> Hcx.Primary.copy(alpha = 0.16f)
            selected -> Hcx.SurfaceHigh
            else -> Color(0xFF0C0D10)
        },
        tween(220), label = "cellbg",
    )
    val borderColor by animateColorAsState(
        when {
            selected -> Hcx.Primary
            entry.done -> Hcx.Primary.copy(alpha = 0.3f)
            else -> Hcx.BorderSoft
        },
        tween(220), label = "cellborder",
    )
    Box(
        modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(bg)
            .border(if (selected) 1.6.dp else 1.dp, borderColor, RoundedCornerShape(13.dp))
            .pressable(scaleTo = 0.94f) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        // NO early return in here: Box is inline, and leaving its content
        // early skips the group end Compose expects (SlotTable crash).
        if (kind == CellKind.CHECK) {
            if (entry.done) {
                Icon(Icons.Filled.Check, contentDescription = "Done", tint = Hcx.Primary, modifier = Modifier.size(22.dp))
            } else {
                Box(Modifier.size(20.dp).clip(CircleShape).border(1.6.dp, Hcx.Faint, CircleShape))
            }
        } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                // v32: the rep-out set reads "9×20+" until it is logged: 20 is the least.
                cellText(kind, entry.reps, entry.weight) + if (entry.out && !entry.done && (kind == CellKind.WEIGHT || kind == CellKind.MACHINE || kind == CellKind.REPS)) "+" else "",
                color = when {
                    entry.done -> Hcx.Primary
                    selected -> Hcx.Foreground
                    else -> Hcx.Foreground.copy(alpha = 0.7f)
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                last?.let { cellText(kind, it.reps, it.weight) } ?: " ",
                color = Hcx.Faint,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
        if (!entry.done && (kind == CellKind.WEIGHT || kind == CellKind.MACHINE) && lastWorkKg > 0 && entry.weight > 0) {
            val up = entry.weight > lastWorkKg
            val down = entry.weight < lastWorkKg
            if (up || down) {
                Icon(
                    if (up) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                    contentDescription = if (up) "Load up" else "Load down",
                    tint = if (up) Hcx.Primary else Hcx.Amber,
                    modifier = Modifier.align(Alignment.TopEnd).size(16.dp),
                )
            }
        }
    }
}

/** v26: "A1" in its superset's colour. */
@Composable
private fun SupersetChip(label: String) {
    val color = supersetColor(label)
    Text(
        label,
        color = color,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** v26: the dock's superset line, "Superset A1 with A2 Lat Pulldown · 45 s rest between". Null for a straight lift. */
private fun supersetLine(exs: List<SessionExercise>, ex: Int): String? {
    val rows = supersetRows(exs, ex)
    if (rows.size < 2) return null
    val me = exs[ex]
    val others = rows.filter { it != ex }.joinToString(", ") { r -> listOfNotNull(supersetLabel(exs, r), exs[r].name).joinToString(" ") }
    return "Superset " + supersetLabel(exs, ex) + " with " + others + "  ·  " + (me.ssRest ?: me.rest ?: DEFAULT_REST) + " s rest between"
}

/** The rest band: its own clock, so the sheet does not tick with it. */
@Composable
private fun RestBand(endsAt: Long, total: Int, next: String?, onAdjust: (Int) -> Unit, onSkip: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(200)
        }
    }
    val remaining = max(0L, (endsAt - now + 999) / 1000L).toInt()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 10.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Hcx.SurfaceRaised)
            .border(1.dp, Hcx.Primary.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(
            fraction = if (total <= 0) 0f else remaining.toFloat() / total,
            color = Hcx.Primary,
            stroke = 4.dp,
            modifier = Modifier.size(42.dp),
        ) {
            Icon(Icons.Filled.Timer, null, tint = Hcx.Primary, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("REST", color = Hcx.Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text(
                "%d:%02d".format(remaining / 60, remaining % 60),
                color = Hcx.Foreground,
                style = NumberMedium,
            )
            // v26: what the rest is for, so a superset never leaves him guessing which lift is next.
            if (next != null) {
                Text(
                    "Next: $next",
                    color = Hcx.Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        SmallButton("-15") { onAdjust(-15) }
        Spacer(Modifier.width(6.dp))
        SmallButton("+15") { onAdjust(15) }
        Spacer(Modifier.width(6.dp))
        SmallButton("Skip", Hcx.Primary) { onSkip() }
    }
}

@Composable
private fun SmallButton(text: String, color: Color = Hcx.Foreground, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Hcx.SurfaceHigh)
            .pressable(scaleTo = 0.92f) { onClick() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

// ─── The end of the sheet ─────────────────────────────────────────────────

@Composable
private fun EndCard(session: ActiveSession, doneSets: Int, totalSets: Int, onEnd: () -> Unit) {
    val allDone = totalSets > 0 && doneSets == totalSets
    // A machine number is not kilos, so machine sets move no "kg".
    val volume = session.exercises.sumOf { ex -> ex.sets.filter { it.done && !ex.timed && !it.machine }.sumOf { it.weight * it.reps } }
    val exercisesDone = session.exercises.count { ex -> ex.sets.isNotEmpty() && ex.sets.all { it.done } }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                if (allDone) Brush.verticalGradient(listOf(Color(0xFF1C2408), Hcx.Surface))
                else Brush.verticalGradient(listOf(Hcx.Surface, Hcx.Surface)),
            )
            .border(1.dp, if (allDone) Hcx.Primary.copy(alpha = 0.4f) else Hcx.BorderSoft, RoundedCornerShape(24.dp))
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.FlagCircle, null, tint = if (allDone) Hcx.Primary else Hcx.Muted, modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(6.dp))
        Text(
            if (allDone) "Every set logged" else "End of the session",
            color = Hcx.Foreground, fontSize = 18.sp, fontWeight = FontWeight.Bold,
        )
        Text(
            if (allDone) "Lock it in." else "${totalSets - doneSets} sets still open above",
            color = Hcx.Muted, fontSize = 12.sp,
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            EndStat("$doneSets/$totalSets", "sets")
            EndStat("$exercisesDone/${session.exercises.size}", "exercises")
            EndStat(if (volume > 0) groupThousands(volume.toInt()) else "-", "kg moved")
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            "End session",
            onClick = onEnd,
            modifier = Modifier.fillMaxWidth(),
            tall = true,
            color = if (allDone) Hcx.Primary else Hcx.PrimaryDeep,
            icon = Icons.Filled.Check,
        )
    }
}

@Composable
private fun EndStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Hcx.Foreground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Hcx.Muted, fontSize = 11.sp)
    }
}

// ─── The dock ─────────────────────────────────────────────────────────────

@Composable
private fun Dock(
    ex: SessionExercise,
    superset: String?,
    setIndex: Int,
    entry: SetEntry,
    last: PrevSet?,
    suggestion: Suggestion?,
    onChange: (SetEntry) -> Unit,
    onLog: (SetEntry) -> Unit,
    onUndo: () -> Unit,
    onMode: (LoadMode) -> Unit,
    onBand: (String?) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: () -> Unit,
    onName: () -> Unit,
    onLevel: (Int) -> Unit,
    onSwap: () -> Unit,
    onClose: () -> Unit,
) {
    val kind = kindOf(ex)
    var typing by remember { mutableStateOf<String?>(null) }
    var showGuide by remember { mutableStateOf(false) }
    val haptic = rememberHaptics()
    val context = LocalContext.current
    val stepKg by WeightStep.value.collectAsState()
    remember { WeightStep.load(context); 0 }
    var holdStart by remember { mutableStateOf<Long?>(null) }
    // v25: pressing Hold gives 10 seconds to get into position first; the
    // last three tick, a go tone starts the clock, and the target seconds ring a bell.
    var holdPrepEnd by remember { mutableStateOf<Long?>(null) }
    // The seconds this hold is aiming for: whatever the SECONDS box says when the clock starts.
    // The clock STOPS there. More time only comes from changing the number (before the hold,
    // or with + and - while it runs), never from the clock running on by itself.
    var holdTarget by remember { mutableStateOf(0) }
    val entryNow by rememberUpdatedState(entry)
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(holdStart, holdPrepEnd) {
        val tracker = CueTracker()
        while (holdStart != null || holdPrepEnd != null) {
            tick = System.currentTimeMillis()
            val prep = holdPrepEnd
            val start = holdStart
            if (prep != null) {
                val cue = tracker.update(secondsLeft(prep - tick), ::prepareCue)
                if (cue != Cue.NONE) { Cues.play(cue); haptic(TICK) }
                if (tick >= prep) {
                    holdPrepEnd = null
                    holdStart = tick
                    holdTarget = entryNow.reps
                    tracker.reset()
                }
            } else if (start != null && holdTarget > 0) {
                val remaining = holdTarget - ((tick - start) / 1000L).toInt()
                if (remaining >= 0) {
                    val cue = tracker.update(remaining) { blockCue(it, lastBlock = true) }
                    if (cue != Cue.NONE) { Cues.play(cue); haptic(if (cue == Cue.BELL) FINISHED else TICK) }
                }
                if (holdReachedTarget(((tick - start) / 1000L).toInt(), holdTarget)) {
                    // The target is reached: stop the clock on exactly that number. Log set takes it from here.
                    holdStart = null
                    onChange(entryNow.copy(reps = holdTarget, secs = holdTarget))
                }
            }
            delay(100)
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .background(Hcx.Surface)
            .border(1.dp, Hcx.BorderSoft, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
    ) {
        // Grabber: tap to fold the dock away and see the whole sheet.
        Box(Modifier.fillMaxWidth().clickable { onClose() }.padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(99.dp)).background(Hcx.SurfaceHigh))
        }
        Spacer(Modifier.height(6.dp))

        // ── Which set ───────────────────────────────────────────────────
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(
                    Modifier.clip(RoundedCornerShape(6.dp)).clickable { onName() },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        ex.name,
                        color = Hcx.Foreground,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Filled.Search, contentDescription = "Look it up", tint = Hcx.Faint, modifier = Modifier.size(15.dp))
                }
                Text(
                    if (kind == CellKind.CHECK) ex.reps
                    else "Set " + (setIndex + 1) + " of " + ex.sets.size + "  ·  " + ex.reps + (if (ex.timed) " s" else "") +
                        (ex.rir?.let { "  ·  RIR $it" } ?: ""),
                    color = Hcx.Muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
            if (ex.canSwitchMode) {
                ModeToggle(ex.mode, ex.canUseMachine, onMode)
                Spacer(Modifier.width(6.dp))
            }
            if (kind != CellKind.CHECK && ex.kind != ExerciseKind.WARMUP) {
                StepSquare(Icons.Filled.Remove, "Remove a set", onRemoveSet)
                Spacer(Modifier.width(4.dp))
                StepSquare(Icons.Filled.Add, "Add a set", onAddSet)
            }
        }

        // 2026-11-22: a mobility move's row opens the guide with its video (v34: a video, no figure).
        if (hasMoveGuide(ex.name)) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Hcx.SurfaceRaised).clickable { onName() }.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Hcx.Primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.OndemandVideo, contentDescription = null, tint = Hcx.Primary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("How to do it", color = Hcx.Foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(primerSteps(ex.name)?.let { "${it.size} moves, each with its video" } ?: "The video, the steps and where to feel it", color = Hcx.Muted, fontSize = 11.sp)
                }
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Hcx.Primary, modifier = Modifier.size(20.dp))
            }
        }

        // ── Superset, technique, level, notes ───────────────────────────
        if (superset != null) {
            val color = supersetColor(superset.removePrefix("Superset "))
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.10f)).padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Repeat, null, tint = color, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(superset, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 15.sp)
            }
        }
        techniqueLabel(ex.technique)?.let { t ->
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Hcx.Amber.copy(alpha = 0.10f)).padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Speed, null, tint = Hcx.Amber, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(t, color = Hcx.Amber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 15.sp)
            }
        }
        val level = ex.level
        val count = ex.levelCount
        if (level != null && count != null) {
            val locked = ex.sets.any { it.done }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Level " + (level + 1) + " of " + count + if (locked) "  ·  set after this exercise" else "",
                    color = Hcx.Cyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                if (hasSkillGuide(ex)) {
                    LevelButton("Guide", enabled = true) { showGuide = true }
                    Spacer(Modifier.width(6.dp))
                }
                if (!locked) {
                    LevelButton("Easier", enabled = level > 0) { onLevel(level - 1) }
                    Spacer(Modifier.width(6.dp))
                    LevelButton("Harder", enabled = level < count - 1) { onLevel(level + 1) }
                }
            }
        }
        if (showGuide) SkillGuideSheet(ex) { showGuide = false }
        // v24: cables or the machine taken? One tap swaps to the stand-in, and
        // back. Only before the first set: a logged set happened on that lift.
        val swapTo = swapTarget(ex.name, ex.planName)
        if (swapTo != null && ex.sets.none { it.done }) {
            val back = ex.planName != null && swapTo == ex.planName
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (back) "Cable free again?" else "Cable or machine taken?",
                    color = Hcx.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1,
                )
                LevelButton((if (back) "Back to " else "Replace: ") + swapTo, enabled = true) { onSwap() }
            }
        }
        ex.shared?.let {
            Spacer(Modifier.height(3.dp))
            Text(it, color = Hcx.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val how = listOfNotNull(ex.note, ex.myNote).joinToString("  ·  ")
        if (how.isNotEmpty()) {
            Spacer(Modifier.height(3.dp))
            Text(how, color = Hcx.Muted, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        // ── Last time and the why ───────────────────────────────────────
        if (kind != CellKind.CHECK && (last != null || (suggestion != null && !entry.done))) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (last != null) {
                    Text(
                        "Last " + cellText(kind, last.reps, last.weight).replace("×", " × ") +
                            (bandLabel(last.band)?.let { "  ·  " + it.lowercase() } ?: ""),
                        color = Hcx.Muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(Hcx.SurfaceRaised)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                if (suggestion != null && !entry.done) {
                    Text(
                        suggestion.reason,
                        color = when (suggestion.tone) {
                            Tone.UP -> Hcx.Primary
                            Tone.HOLD -> Hcx.Cyan
                            Tone.DOWN -> Hcx.Amber
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ── The numbers ─────────────────────────────────────────────────
        when (kind) {
            CellKind.WEIGHT -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stepper(
                    label = "KG",
                    value = if (entry.weight > 0) trimNumber(entry.weight) else "0",
                    onMinus = { onChange(entry.copy(weight = roundToPlate(entry.weight - stepKg))) },
                    onPlus = { onChange(entry.copy(weight = roundToPlate(entry.weight + stepKg))) },
                    onTap = { typing = "kg" },
                    modifier = Modifier.weight(1f),
                )
                Stepper(
                    label = "REPS",
                    value = entry.reps.toString(),
                    onMinus = { onChange(entry.copy(reps = max(0, entry.reps - 1))) },
                    onPlus = { onChange(entry.copy(reps = entry.reps + 1)) },
                    onTap = { typing = "reps" },
                    modifier = Modifier.weight(1f),
                )
            }
            // The number on the stack, one at a time. 0 is "not picked yet".
            CellKind.MACHINE -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stepper(
                    label = "MACHINE #",
                    value = if (entry.weight > 0) trimNumber(entry.weight) else "-",
                    onMinus = { onChange(entry.copy(weight = roundWhole(entry.weight - 1.0))) },
                    onPlus = { onChange(entry.copy(weight = roundWhole(entry.weight + 1.0))) },
                    onTap = { typing = "number" },
                    modifier = Modifier.weight(1f),
                )
                Stepper(
                    label = "REPS",
                    value = entry.reps.toString(),
                    onMinus = { onChange(entry.copy(reps = max(0, entry.reps - 1))) },
                    onPlus = { onChange(entry.copy(reps = entry.reps + 1)) },
                    onTap = { typing = "reps" },
                    modifier = Modifier.weight(1f),
                )
            }
            CellKind.REPS -> Stepper(
                label = "REPS",
                value = entry.reps.toString(),
                onMinus = { onChange(entry.copy(reps = max(0, entry.reps - 1))) },
                onPlus = { onChange(entry.copy(reps = entry.reps + 1)) },
                onTap = { typing = "reps" },
                modifier = Modifier.fillMaxWidth(),
            )
            CellKind.SECONDS -> Column {
                if (ex.mode == LoadMode.WEIGHTED) {
                    Stepper(
                        label = "KG",
                        value = if (entry.weight > 0) trimNumber(entry.weight) else "0",
                        onMinus = { onChange(entry.copy(weight = roundToPlate(entry.weight - stepKg))) },
                        onPlus = { onChange(entry.copy(weight = roundToPlate(entry.weight + stepKg))) },
                        onTap = { typing = "kg" },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val liveSecs = holdStart?.let { ((tick - it) / 1000L).toInt().coerceAtLeast(0) }
                    val prepLeft = holdPrepEnd?.let { secondsLeft(it - tick) }
                    Stepper(
                        label = if (prepLeft != null) "GET READY" else if (liveSecs != null && holdTarget > 0) "OF $holdTarget S" else "SECONDS",
                        value = (prepLeft ?: liveSecs ?: entry.reps).toString(),
                        onMinus = {
                            if (holdStart != null) holdTarget = holdTargetAfter(holdTarget, liveSecs ?: 0, -1)
                            else onChange(entry.copy(reps = max(0, entry.reps - 1), secs = max(0, entry.reps - 1)))
                        },
                        onPlus = {
                            if (holdStart != null) holdTarget = holdTargetAfter(holdTarget, liveSecs ?: 0, 1)
                            else onChange(entry.copy(reps = entry.reps + 1, secs = entry.reps + 1))
                        },
                        onTap = { typing = "secs" },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    val running = liveSecs != null
                    val preparing = prepLeft != null
                    Box(
                        Modifier
                            .size(width = 96.dp, height = 56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (running) Hcx.Cyan else if (preparing) Hcx.Amber.copy(alpha = 0.25f) else Hcx.SurfaceRaised)
                            .border(1.dp, (if (preparing) Hcx.Amber else Hcx.Cyan).copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .pressable {
                                val started = holdStart
                                if (holdPrepEnd != null) {
                                    // Cancel the get-ready.
                                    holdPrepEnd = null
                                } else if (started == null) {
                                    holdPrepEnd = System.currentTimeMillis() + PREPARE_SECS * 1000L
                                } else {
                                    val secs = ((System.currentTimeMillis() - started) / 1000L).toInt()
                                    holdStart = null
                                    onLog(entry.copy(reps = secs, secs = secs))
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Timer, null, tint = if (running) Hcx.OnPrimary else Hcx.Cyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (running) "Stop" else if (preparing) "Cancel" else "Hold",
                                color = if (running) Hcx.OnPrimary else if (preparing) Hcx.Amber else Hcx.Cyan,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
            CellKind.CHECK -> Unit
        }

        // ── Kg step: how far the kg buttons move (v25) ─────────────────
        if (kind == CellKind.WEIGHT || (kind == CellKind.SECONDS && ex.mode == LoadMode.WEIGHTED)) {
            Spacer(Modifier.height(8.dp))
            StepChips(stepKg) { WeightStep.set(context, it) }
        }

        // ── Band: the assistance band under the lift (v25) ──────────────
        if (ex.canUseBand && ex.mode == LoadMode.BODYWEIGHT && kind != CellKind.CHECK) {
            Spacer(Modifier.height(10.dp))
            val bandHistory = ex.byMode[LoadMode.BODYWEIGHT]
            BandPicker(
                band = ex.band,
                advice = bandAdvice(
                    ex.band,
                    bandHistory?.history?.firstOrNull() ?: bandHistory?.prevSets.orEmpty(),
                    parseRepTarget(ex.reps),
                ),
                onPick = onBand,
            )
        }

        // ── Reps in reserve ─────────────────────────────────────────────
        if (kind != CellKind.CHECK && ex.kind != ExerciseKind.WARMUP) {
            Spacer(Modifier.height(10.dp))
            RirChips(rpe = entry.rpe, onPick = { rpe -> onChange(entry.copy(rpe = rpe)) })
        }

        Spacer(Modifier.height(12.dp))

        // ── Log ─────────────────────────────────────────────────────────
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (entry.done) {
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Hcx.SurfaceRaised)
                        .pressable { onUndo() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Undo", color = Hcx.Muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            PrimaryButton(
                text = when {
                    entry.done -> "Save"
                    kind == CellKind.CHECK -> "Done"
                    else -> "Log set"
                },
                onClick = { onLog(entry) },
                modifier = Modifier.weight(1f),
                tall = true,
                icon = Icons.Filled.Check,
            )
        }
    }

    typing?.let { field ->
        NumberEntryDialog(
            initial = when (field) {
                "kg", "number" -> entry.weight
                else -> entry.reps.toDouble()
            },
            label = when (field) {
                "kg" -> "Weight (kg), decimals ok"
                "number" -> "Machine number"
                "secs" -> "Seconds"
                else -> "Reps"
            },
            accent = Hcx.Primary,
            allowDecimal = field == "kg",
            onDismiss = { typing = null },
            onConfirm = { v ->
                typing = null
                when (field) {
                    "kg" -> onChange(entry.copy(weight = roundToPlate(v)))
                    "number" -> onChange(entry.copy(weight = roundWhole(v)))
                    "secs" -> {
                        if (holdStart != null) {
                            holdTarget = max(((tick - (holdStart ?: tick)) / 1000L).toInt() + 1, v.toInt())
                        } else {
                            onChange(entry.copy(reps = max(0, v.toInt()), secs = max(0, v.toInt())))
                        }
                    }
                    else -> onChange(entry.copy(reps = max(0, v.toInt())))
                }
            },
        )
    }
}

/** The kg step chips: 0.5, 1, 2.5, 5. One choice for every lift, remembered. */
@Composable
private fun StepChips(selected: Double, onPick: (Double) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Eyebrow("Kg step", modifier = Modifier.width(66.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WeightStep.OPTIONS.forEach { step ->
                val on = step == selected
                val bg by animateColorAsState(if (on) Hcx.Primary else Hcx.SurfaceRaised, tween(160), label = "kgstep")
                Box(
                    Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .clickable { onPick(step) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        trimNumber(step),
                        color = if (on) Hcx.OnPrimary else Hcx.Muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/**
 * The assistance band (v25). No band, or thin / thick and a colour. The pick is
 * remembered for this lift, so next session opens on the same band and the reps
 * are compared on it. The line under it says what last time's band means now.
 */
@Composable
private fun BandPicker(band: String?, advice: String?, onPick: (String?) -> Unit) {
    val parsed = parseBand(band)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow("Band", modifier = Modifier.width(66.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("No band" to null, "Thin" to false, "Thick" to true).forEach { (label, thick) ->
                    val on = if (thick == null) parsed == null else parsed?.thick == thick
                    val bg by animateColorAsState(if (on) Hcx.Primary else Hcx.SurfaceRaised, tween(160), label = "band")
                    Box(
                        Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .clickable {
                                if (thick == null) onPick(null) else onPick(bandWire(thick, parsed?.color ?: "red"))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = if (on) Hcx.OnPrimary else Hcx.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (parsed != null) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BAND_COLORS.forEach { c ->
                    val on = parsed.color == c.key
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(c.argb))
                            .border(if (on) 3.dp else 1.dp, if (on) Hcx.Foreground else Hcx.BorderSoft, CircleShape)
                            .clickable { onPick(bandWire(parsed.thick, c.key)) },
                    )
                }
            }
        }
        if (advice != null) {
            Spacer(Modifier.height(6.dp))
            Text(advice, color = Hcx.Muted, fontSize = 11.sp, lineHeight = 14.sp)
        }
    }
}

/**
 * "How many more could you have done?" One tap, optional. It is what lets the
 * rule tell an easy set (jump twice) from a grind (repeat it). Tap the chosen
 * one again to clear it.
 */
@Composable
private fun RirChips(rpe: Int?, onPick: (Int?) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Eyebrow("Reps left", modifier = Modifier.width(66.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "0", 1 to "1", 2 to "2", 3 to "3", 4 to "4+").forEach { (rir, label) ->
                val value = 10 - rir
                val on = rpe == value
                val bg by animateColorAsState(if (on) (if (rir == 0) Hcx.Pink else Hcx.Primary) else Hcx.SurfaceRaised, tween(160), label = "rir")
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bg)
                        .clickable { onPick(if (on) null else value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (on) Hcx.OnPrimary else Hcx.Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun LevelButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, if (enabled) Hcx.Cyan.copy(alpha = 0.5f) else Hcx.BorderSoft, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) Hcx.Cyan else Hcx.Faint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * A label, then minus, the value (tap to type), plus. 1 kg / 1 rep / 1 s per
 * tap; hold to repeat, faster the longer it is held. The number slides.
 */
@Composable
private fun Stepper(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0C0D10))
            .border(1.dp, Hcx.BorderSoft, RoundedCornerShape(18.dp))
            .padding(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RepeatSquare(Icons.Filled.Remove, "Less", onMinus)
        Column(
            Modifier.weight(1f).heightIn(min = 52.dp).clickable { onTap() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(label, color = Hcx.Faint, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            AnimatedContent(
                targetState = value,
                transitionSpec = {
                    val up = (targetState.toDoubleOrNull() ?: 0.0) >= (initialState.toDoubleOrNull() ?: 0.0)
                    (slideInVertically(tween(140)) { if (up) it / 2 else -it / 2 } + fadeIn(tween(140))) togetherWith
                        (slideOutVertically(tween(120)) { if (up) -it / 2 else it / 2 } + fadeOut(tween(100)))
                },
                label = "stepper",
            ) { v ->
                Text(v, color = Hcx.Foreground, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, maxLines = 1)
            }
        }
        RepeatSquare(Icons.Filled.Add, "More", onPlus)
    }
}

@Composable
private fun RepeatSquare(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onStep: () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Hcx.SurfaceHigh)
            .repeatingClick(onStep = onStep),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = Hcx.Primary, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun StepSquare(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Hcx.SurfaceRaised)
            .pressable(scaleTo = 0.9f) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = Hcx.Foreground, modifier = Modifier.size(18.dp))
    }
}

/** BW, KG and, on a lift that can be done on one, MACH: a machine's own stack numbers. */
@Composable
private fun ModeToggle(mode: LoadMode, withMachine: Boolean, onMode: (LoadMode) -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Hcx.SurfaceRaised)
            .padding(3.dp),
    ) {
        val options = listOf(LoadMode.BODYWEIGHT to "BW", LoadMode.WEIGHTED to "KG") +
            if (withMachine || mode == LoadMode.MACHINE) listOf(LoadMode.MACHINE to "MACH") else emptyList()
        options.forEach { (m, text) ->
            val on = mode == m
            val bg by animateColorAsState(if (on) Hcx.Primary else Color.Transparent, tween(160), label = "mode")
            Box(
                Modifier
                    .heightIn(min = 34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .clickable { if (!on) onMode(m) }
                    .padding(horizontal = if (options.size > 2) 8.dp else 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text, color = if (on) Hcx.OnPrimary else Hcx.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirmText: String,
    confirmColor: Color,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Hcx.Surface,
        shape = RoundedCornerShape(26.dp),
        title = { Text(title, color = Hcx.Foreground, fontWeight = FontWeight.Bold) },
        text = { Text(body, color = Hcx.Muted) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmText, color = confirmColor, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep going", color = Hcx.Muted) } },
    )
}

/**
 * Long-press then drag, read on the INITIAL pass so it sees the touch before
 * the cells' own taps and the list's scroll. Until the long press fires
 * nothing is consumed, so a plain tap or a scroll behaves exactly as before.
 */
private fun Modifier.reorderGesture(
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onEnd: () -> Unit,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var gone = false
            while (!gone) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val c = ev.changes.firstOrNull { it.id == down.id }
                gone = c == null || !c.pressed || c.isConsumed ||
                    (c.position - down.position).getDistance() > viewConfiguration.touchSlop
            }
            true
        }
        if (released != null) return@awaitEachGesture
        onStart()
        while (true) {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
            if (!c.pressed) {
                c.consume()
                break
            }
            val d = c.positionChange()
            c.consume()
            if (d.y != 0f) onDrag(d.y)
        }
        onEnd()
    }
}

package com.hustlecorex.workout.ui.home

import com.hustlecorex.workout.platform.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsMma
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.hustlecorex.workout.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.data.AppScope
import com.hustlecorex.workout.data.BodyStore
import com.hustlecorex.workout.data.MeasureStore
import com.hustlecorex.workout.domain.dueThisMonth
import com.hustlecorex.workout.ui.progress.MeasureDialog
import com.hustlecorex.workout.ui.progress.ScaleDialog
import com.hustlecorex.workout.data.WorkoutRepository
import com.hustlecorex.workout.data.db.ActivityTemplateEntity
import com.hustlecorex.workout.data.sync.HubApi
import com.hustlecorex.workout.domain.ActiveSession
import com.hustlecorex.workout.domain.ActivePhaseInfo
import com.hustlecorex.workout.domain.ActivityKind
import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.CoreLift
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.DayPlan
import com.hustlecorex.workout.domain.GameState
import com.hustlecorex.workout.domain.PhaseKey
import com.hustlecorex.workout.domain.ROUTINE_TITLES
import com.hustlecorex.workout.domain.Standing
import com.hustlecorex.workout.domain.TrendDirection
import com.hustlecorex.workout.domain.WorkoutProgram
import com.hustlecorex.workout.domain.XpKind
import com.hustlecorex.workout.domain.addDaysIso
import com.hustlecorex.workout.domain.dayKeyOfIso
import com.hustlecorex.workout.domain.extrasOn
import com.hustlecorex.workout.domain.moveTargets
import com.hustlecorex.workout.data.MovePrefs
import com.hustlecorex.workout.data.TickBridge
import com.hustlecorex.workout.data.Today
import com.hustlecorex.workout.domain.coreLifts
import com.hustlecorex.workout.domain.MusicCall
import com.hustlecorex.workout.domain.musicForActivity
import com.hustlecorex.workout.domain.musicForDay
import com.hustlecorex.workout.music.MusicBlock
import com.hustlecorex.workout.ui.components.MusicIcon
import com.hustlecorex.workout.ui.components.MusicLine
import com.hustlecorex.workout.ui.components.MusicWhyDialog
import com.hustlecorex.workout.domain.dayFor
import com.hustlecorex.workout.domain.hasHomeTwin
import com.hustlecorex.workout.domain.Venue
import com.hustlecorex.workout.data.VenuePrefs
import com.hustlecorex.workout.domain.getActivePhase
import com.hustlecorex.workout.domain.groupThousands
import com.hustlecorex.workout.domain.isoOf
import com.hustlecorex.workout.domain.nextBadges
import com.hustlecorex.workout.domain.norm
import com.hustlecorex.workout.domain.routineForActivity
import com.hustlecorex.workout.domain.todayDayKey
import com.hustlecorex.workout.domain.todayISO
import com.hustlecorex.workout.domain.weekStart
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.components.BadgeMedal
import com.hustlecorex.workout.ui.components.DeltaPill
import com.hustlecorex.workout.ui.components.Eyebrow
import com.hustlecorex.workout.ui.components.IconDisc
import com.hustlecorex.workout.ui.components.IconTile
import com.hustlecorex.workout.ui.components.Meter
import com.hustlecorex.workout.ui.components.Panel
import com.hustlecorex.workout.ui.components.PrimaryButton
import com.hustlecorex.workout.ui.components.RankEmblem
import com.hustlecorex.workout.ui.components.Ring
import com.hustlecorex.workout.ui.components.Sparkline
import com.hustlecorex.workout.ui.components.TrendChip
import com.hustlecorex.workout.ui.components.pressable
import com.hustlecorex.workout.ui.components.rankColor
import com.hustlecorex.workout.ui.components.trimNumber
import com.hustlecorex.workout.ui.session.TICK
import com.hustlecorex.workout.ui.session.rememberHaptics
import kotlinx.coroutines.launch
import com.hustlecorex.workout.platform.Calendar
import com.hustlecorex.workout.platform.System
import com.hustlecorex.workout.platform.Math
import com.hustlecorex.workout.platform.format
import com.hustlecorex.workout.platform.rememberPhotoPicker

private const val DEFAULT_REST = 90
private const val SET_WORK_SEC = 40

private fun liftRef(key: DayKey) = "lift:" + key.wire

/** One thing to do on a day. */
private sealed interface Item {
    val done: Boolean

    data class Lift(val day: DayPlan, override val done: Boolean, val byLog: Boolean) : Item
    /** v33: `plannedOn` is the date the plan put it on; it differs from the row's date once moved. */
    data class Activity(
        val template: ActivityTemplateEntity,
        override val done: Boolean,
        val plannedOn: String = "",
        val moved: Boolean = false,
    ) : Item
    data class Weight(val kg: Double?) : Item {
        override val done: Boolean get() = kg != null
    }
    data class Photos(override val done: Boolean) : Item
    /** The monthly tape set, offered on the photo day until this month has one. */
    data class Tape(override val done: Boolean) : Item
    /** The monthly smart-scale reading (body fat %, muscle kg), same rule. */
    data class Scale(override val done: Boolean) : Item
}

/** v28: the music rule of an item that is a session. Weigh-ins and check-ins have none. */
private fun musicOf(item: Item): MusicCall? = when (item) {
    is Item.Lift -> musicForDay(item.day.key)
    is Item.Activity -> musicForActivity(item.template.kind, item.template.title)
    else -> null
}

private fun titleOf(item: Item): String = when (item) {
    is Item.Lift -> item.day.title
    is Item.Activity -> item.template.title
    else -> ""
}

private data class DayRow(
    val key: DayKey,
    val iso: String,
    val plan: DayPlan,
    val items: List<Item>,
    /** v21: where this date's session is trained, and whether it has a home twin to switch to. */
    val venue: Venue = Venue.GYM,
    val canSwitch: Boolean = false,
) {
    val doneCount: Int get() = items.count { it.done }
    val complete: Boolean get() = items.isNotEmpty() && items.all { it.done }
    val fraction: Float get() = if (items.isEmpty()) 0f else doneCount.toFloat() / items.size
}

/**
 * HOME: THE DAY, AND WHAT IS AT STAKE.
 *
 * Top to bottom, in the order the questions get asked:
 *   - who am I right now: rank, level, streak
 *   - how is today going: three rings (today, the week, the level)
 *   - the week strip: tap a day to see it below
 *   - the mission: that day's items, the workout first, one tap to start
 *   - core lifts: where the numbers that matter stand
 *   - body: the weight trend
 *   - next badges
 *
 * Missed yesterday? A red card says what it cost, first thing.
 */
@Composable
fun HomeScreen(
    repo: WorkoutRepository,
    onOpenSession: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTimer: (templateId: String, date: String) -> Unit,
    onOpenRope: () -> Unit,
    onOpenExercise: (key: String) -> Unit,
    onOpenRank: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    val context = LocalContext.current

    // Follows the calendar: the iPhone keeps the app in memory overnight.
    remember { Today.refresh(); 0 }
    val today by Today.iso.collectAsState()
    val todayKey = remember(today) { todayDayKey() }
    val dates = remember(today) { weekDates() }

    val program by remember { repo.program() }.collectAsState(initial = null)
    val live by remember { repo.liveSession() }.collectAsState(initial = null)
    val templates by remember { repo.activeTemplates() }.collectAsState(initial = emptyList())
    val ticks by remember(dates) { repo.completions(dates.first(), dates.last()) }.collectAsState(initial = emptyList())
    val allLogs by remember { repo.logs() }.collectAsState(initial = emptyList())
    val trends by remember { repo.trends() }.collectAsState(initial = emptyMap())
    val game by remember(today) { repo.game() }.collectAsState(initial = null)

    var selected by remember(today) { mutableStateOf(todayKey) }

    remember { BodyStore.load(context); 0 }
    val weights by BodyStore.weights.collectAsState()
    remember { VenuePrefs.load(context); 0 }
    val homeDates by VenuePrefs.homeDates.collectAsState()
    // v33: extras moved to another day for one week, and the one being moved now.
    remember { MovePrefs.load(context); 0 }
    val moves by MovePrefs.moves.collectAsState()
    var moving by remember { mutableStateOf<Pair<String, Item.Activity>?>(null) }
    val photoMonths by BodyStore.photoMonths.collectAsState()
    var weightFor by remember { mutableStateOf<String?>(null) }
    var upload by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var uploadError by remember { mutableStateOf<String?>(null) }
    // The monthly check-in: photos, then the tape, then the smart scale, one
    // after the other on the same morning. Each shows on Home until this month has it.
    remember { MeasureStore.load(context); 0 }
    val tapeSets by MeasureStore.sets.collectAsState()
    val scaleReadings by MeasureStore.scale.collectAsState()
    var tapeOpen by remember { mutableStateOf(false) }
    // v28: the reason behind a red or green music icon, while its dialog is open.
    var musicWhy by remember { mutableStateOf<Pair<String, MusicCall>?>(null) }
    var scaleOpen by remember { mutableStateOf(false) }
    fun nextCheckinStep() {
        when {
            dueThisMonth(MeasureStore.sets.value.keys.maxOrNull(), today) -> tapeOpen = true
            dueThisMonth(MeasureStore.scale.value.keys.maxOrNull(), today) -> scaleOpen = true
        }
    }

    // The system photo picker (PHPicker on iPhone), up to five, each already shrunk
    // to a 1600 px JPEG by the platform code.
    val pickPhotos = rememberPhotoPicker(5) { uris ->
        if (uris.isEmpty()) return@rememberPhotoPicker
        upload = 0 to uris.size
        uploadError = null
        val date = today
        val kg = BodyStore.weights.value[date] ?: BodyStore.latestWeight()
        AppScope.io.launch {
            val r = runCatching {
                HubApi.uploadPhotoSet(uris, date, kg) { d, t -> upload = d to t }
            }
            if (r.isSuccess) {
                BodyStore.markPhotosDone(context)
                upload = null
                nextCheckinStep()
            } else {
                upload = null
                uploadError = r.exceptionOrNull()?.message ?: "Upload failed"
            }
        }
    }

    val plan = program
    val phase = remember(plan) { plan?.let { getActivePhase(it, System.currentTimeMillis()) } }
    val logs = remember(allLogs, dates) { allLogs.filter { it.date >= dates.first() } }
    val cores = remember(allLogs, trends) { coreLifts(allLogs, trends) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Hcx.PageBrush)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding(),
    ) {
        Header(game = game, onOpenSettings = onOpenSettings, onOpenRank = onOpenRank)

        // No early return out of this Column: an inline layout lambda left early
        // skips the group end Compose expects and crashes.
        if (plan != null && phase != null) {
            val activeProgram: WorkoutProgram = plan
            val activePhase: PhaseKey = phase.phase

            val doneRefs = ticks.groupBy { it.doneOn }.mapValues { e -> e.value.map { it.refId }.toSet() }
            val rows = DayKey.ORDER.mapIndexed { i, key ->
                val iso = dates[i]
                // v21: the twin he picked for this date, gym unless he tapped Home.
                val canSwitch = hasHomeTwin(activeProgram, activePhase, key)
                val venue = if (canSwitch && iso in homeDates) Venue.HOME else Venue.GYM
                // Through dayFor: the last build week's Wednesday shows as the max test.
                val day = dayFor(activeProgram, activePhase, key, phase.weekInCycle, venue) ?: DayPlan(key = key, title = key.long, rest = true)
                val refs = doneRefs[iso].orEmpty()
                // v33: the weekday's extras minus the ones moved away, plus the ones moved in.
                val dayExtras = extrasOn(iso, templates, moves, { it.id }, { it.weekday })
                val items = ArrayList<Item>()
                items.add(Item.Weight(weights[iso]))
                if (!day.isRest) {
                    val byLog = liftedOn(logs, iso, key, day.title)
                    items.add(Item.Lift(day, done = byLog || liftRef(key) in refs, byLog = byLog))
                }
                // v22: everything else follows the lifting, the 1 km fast too, so the
                // all-out run never blunts the skills and the first press.
                dayExtras.forEach { x ->
                    items.add(Item.Activity(x.item, done = x.item.id in refs, plannedOn = x.plannedOn, moved = x.moved))
                }
                if (iso == today && BodyStore.monthKey() !in photoMonths) items.add(Item.Photos(done = false))
                if (iso == today && dueThisMonth(tapeSets.keys.maxOrNull(), today)) items.add(Item.Tape(done = false))
                if (iso == today && dueThisMonth(scaleReadings.keys.maxOrNull(), today)) items.add(Item.Scale(done = false))
                DayRow(key, iso, day, items, venue, canSwitch)
            }

            fun blocked(resumable: Boolean): Boolean {
                if (live == null) return false
                if (resumable) onOpenSession()
                else Toast.makeText(context, "Finish or discard the workout in progress first", Toast.LENGTH_SHORT).show()
                return true
            }

            fun startLift(row: DayRow) {
                val cur = live
                if (blocked(cur != null && cur.routineId == null && cur.dayKey == row.key)) return
                scope.launch {
                    repo.startDay(activeProgram, activePhase, row.key, if (row.iso < today) row.iso else null, row.venue)
                    onOpenSession()
                }
            }

            // v21: the one-tap Gym / Home switch. An open workout for that day
            // moves with it only while nothing is logged in it.
            fun pickVenue(row: DayRow, venue: Venue) {
                if (venue == row.venue) return
                haptic(TICK)
                val cur = live
                val open = cur != null && cur.routineId == null && cur.dayKey == row.key
                if (!open) {
                    VenuePrefs.set(context, row.iso, venue)
                    return
                }
                scope.launch {
                    if (repo.switchLiveVenue(venue)) VenuePrefs.set(context, row.iso, venue)
                    else Toast.makeText(context, "Sets are logged in the open workout. Finish or discard it first", Toast.LENGTH_SHORT).show()
                }
            }

            fun startActivity(row: DayRow, t: ActivityTemplateEntity) {
                val routine = routineForActivity(t.kind)
                when {
                    routine != null -> {
                        if (blocked(live?.activityRefId == t.id)) return
                        scope.launch {
                            repo.startRoutine(routine, t.id, forDate = row.iso)
                            onOpenSession()
                        }
                    }
                    t.kind == ActivityKind.ROPE.wire -> {
                        // v28: the rope has no timer to hold the block, so opening it from
                        // here is the start. Leaving the Rope tab ends it (MainActivity).
                        val call = musicForActivity(t.kind, t.title)
                        if (!call.allowed) MusicBlock.hold(context, "rope", t.title, t.durationMin + 20)
                        onOpenRope()
                    }
                    else -> onOpenTimer(t.id, row.iso)
                }
            }

            fun tick(row: DayRow, item: Item) {
                haptic(TICK)
                when (item) {
                    is Item.Weight -> weightFor = row.iso
                    is Item.Photos -> pickPhotos()
                    is Item.Tape -> tapeOpen = true
                    is Item.Scale -> scaleOpen = true
                    is Item.Lift -> if (item.byLog) {
                        Toast.makeText(context, "Ticked by the logged workout", Toast.LENGTH_SHORT).show()
                    } else scope.launch { repo.toggleCompletion(liftRef(row.key), "lift", item.day.title, doneOn = row.iso) }
                    is Item.Activity -> scope.launch { repo.toggleCompletion(item.template, row.iso) }
                }
            }

            fun start(row: DayRow, item: Item) {
                when (item) {
                    is Item.Lift -> startLift(row)
                    is Item.Activity -> startActivity(row, item.template)
                    is Item.Weight -> weightFor = row.iso
                    is Item.Photos -> pickPhotos()
                    is Item.Tape -> tapeOpen = true
                    is Item.Scale -> scaleOpen = true
                }
            }

            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                live?.let { LiveBanner(it, onOpenSession) }
                game?.let { g -> YesterdayCard(g, today) }
                HeroRings(rows = rows, todayKey = todayKey, game = game, phaseInfo = phase, program = activeProgram)
                WeekStrip(rows = rows, todayKey = todayKey, selected = selected, onSelect = { selected = it; haptic(TICK) })
                val row = rows.first { it.key == selected }
                MissionCard(
                    row = row,
                    isToday = row.key == todayKey,
                    isPast = row.iso < today,
                    live = live,
                    onTick = { tick(row, it) },
                    onStart = { start(row, it) },
                    onVenue = { pickVenue(row, it) },
                    onMusic = { item -> musicOf(item)?.let { musicWhy = titleOf(item) to it } },
                    onMove = { item -> haptic(TICK); moving = row.iso to item },
                )
                if (cores.isNotEmpty()) CoreLiftsCard(cores, onOpenExercise)
                BodyCard(weights = weights, today = today, onWeigh = { weightFor = today })
                game?.let { g -> NextBadgesCard(g, onOpenRank) }
                Spacer(Modifier.height(110.dp))
            }
        }
    }

    weightFor?.let { iso ->
        WeightDialog(
            date = iso,
            initial = weights[iso] ?: BodyStore.latestWeight(),
            onDismiss = { weightFor = null },
            onSave = { kg ->
                BodyStore.saveWeight(context, iso, kg)
                weightFor = null
                Toast.makeText(context, "Saved " + fmtKg(kg) + " kg", Toast.LENGTH_SHORT).show()
            },
        )
    }

    if (tapeOpen) {
        MeasureDialog(
            last = tapeSets.keys.maxOrNull()?.let { tapeSets[it] }.orEmpty(),
            onDismiss = { tapeOpen = false },
            onSave = { values ->
                MeasureStore.save(context, today, values)
                tapeOpen = false
                Toast.makeText(context, "Measurements saved", Toast.LENGTH_SHORT).show()
                if (dueThisMonth(MeasureStore.scale.value.keys.maxOrNull(), today)) scaleOpen = true
            },
        )
    }

    if (scaleOpen) {
        ScaleDialog(
            last = scaleReadings.keys.maxOrNull()?.let { scaleReadings[it] },
            onDismiss = { scaleOpen = false },
            onSave = { r ->
                MeasureStore.saveScale(context, today, r)
                scaleOpen = false
                Toast.makeText(context, "Scale reading saved", Toast.LENGTH_SHORT).show()
            },
        )
    }

    musicWhy?.let { (title, call) ->
        MusicWhyDialog(title = title, call = call, onDismiss = { musicWhy = null })
    }

    moving?.let { (on, item) ->
        MoveDialog(
            item = item,
            on = on,
            today = today,
            onDismiss = { moving = null },
            onPick = { to ->
                MovePrefs.move(context, item.template.id, item.plannedOn, to)
                moving = null
                // Tick's "Training" count reads the same moves.
                TickBridge.push(context, repo)
                // Follow it when it lands in this week, so the card shows where it went.
                if (to >= dates.first() && to <= dates.last()) selected = dayKeyOfIso(to)
                Toast.makeText(context, item.template.title + " moved to " + dayLabel(to, today), Toast.LENGTH_SHORT).show()
            },
        )
    }

    upload?.let { (done, total) ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = Hcx.Surface,
            title = { Text("Uploading photos", color = Hcx.Foreground) },
            text = {
                Column {
                    Text("$done of $total sent", color = Hcx.Muted)
                    Spacer(Modifier.height(10.dp))
                    Meter(fraction = if (total == 0) 0f else done.toFloat() / total)
                }
            },
            confirmButton = {},
        )
    }

    uploadError?.let { msg ->
        AlertDialog(
            onDismissRequest = { uploadError = null },
            containerColor = Hcx.Surface,
            title = { Text("Photos not saved", color = Hcx.Foreground) },
            text = { Text(msg + "\n\nCheck the signal and pick them again.", color = Hcx.Muted) },
            confirmButton = { TextButton(onClick = { uploadError = null }) { Text("OK", color = Hcx.Primary) } },
        )
    }
}

// ─── Header ───────────────────────────────────────────────────────────────

@Composable
private fun Header(game: GameState?, onOpenSettings: () -> Unit, onOpenRank: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 10.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.clip(CircleShape).pressable(onClick = onOpenRank)) {
            if (game != null) RankEmblem(game.rank, game.level, 50.dp)
            else Box(Modifier.size(50.dp).clip(CircleShape).background(Hcx.SurfaceRaised))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(longToday(), color = Hcx.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text("Hello, Mikolas", color = Hcx.Foreground, fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (game != null) {
            StreakPill(game.streak, game.freezes)
            Spacer(Modifier.width(8.dp))
        }
        IconTile(Icons.Filled.Settings, "Settings", onOpenSettings, tint = Hcx.Muted, size = 42.dp, shape = CircleShape)
    }
}

@Composable
private fun StreakPill(streak: Int, freezes: Int) {
    val hot = streak > 0
    Row(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (hot) Hcx.Amber.copy(alpha = 0.14f) else Hcx.SurfaceRaised)
            .border(1.dp, if (hot) Hcx.Amber.copy(alpha = 0.35f) else Hcx.BorderSoft, RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.LocalFireDepartment, null, tint = if (hot) Hcx.Amber else Hcx.Faint, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(4.dp))
        Text(streak.toString(), color = if (hot) Hcx.Amber else Hcx.Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (freezes > 0) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Filled.AcUnit, null, tint = Hcx.Cyan, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(2.dp))
            Text(freezes.toString(), color = Hcx.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ─── Yesterday ────────────────────────────────────────────────────────────

/** What yesterday cost, if anything. The one card on Home that is red. */
@Composable
private fun YesterdayCard(game: GameState, today: String) {
    val yesterday = addDaysIso(today, -1)
    val day = game.days[yesterday] ?: return
    if (day.complete || day.missed.isEmpty()) return
    val lost = game.events.filter { it.date == yesterday && it.kind == XpKind.LOSS }.sumOf { it.amount }
    val streakLost = game.events.any { it.date == yesterday && it.label.startsWith("Streak of") }
    Panel(accent = Hcx.Danger.copy(alpha = 0.45f), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconDisc(Icons.Filled.TrendingDown, Hcx.Danger, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Yesterday cost you ${groupThousands(-lost)} XP",
                    color = Hcx.Foreground, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
                Text(
                    "Missed: " + day.missed.joinToString(", ") + when {
                        day.frozen -> ". A freeze saved the streak."
                        streakLost -> ". Streak lost."
                        else -> "."
                    },
                    color = Hcx.Muted, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Log it against yesterday from the week strip to win it back.",
                    color = Hcx.Danger, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

// ─── Rings ────────────────────────────────────────────────────────────────

@Composable
private fun HeroRings(rows: List<DayRow>, todayKey: DayKey, game: GameState?, phaseInfo: ActivePhaseInfo, program: WorkoutProgram) {
    val todayRow = rows.first { it.key == todayKey }
    val weekTotal = rows.sumOf { it.items.size }
    val weekDone = rows.sumOf { it.doneCount }
    Panel(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("This week")
                Text(phaseLine(program, phaseInfo), color = Hcx.Foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            game?.let { g ->
                val c = Color(g.standing.hex)
                Row(
                    Modifier.clip(RoundedCornerShape(999.dp)).background(c.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(c))
                    Spacer(Modifier.width(6.dp))
                    Text(g.standing.label, color = c, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RingStat(
                fraction = todayRow.fraction,
                color = Hcx.Pink,
                icon = Icons.Filled.Check,
                value = "${todayRow.doneCount}/${todayRow.items.size}",
                label = "Today",
            )
            RingStat(
                fraction = if (weekTotal == 0) 0f else weekDone.toFloat() / weekTotal,
                color = Hcx.Primary,
                icon = Icons.Filled.Bolt,
                value = if (weekTotal == 0) "-" else "${(weekDone * 100 / weekTotal)}%",
                label = "Week",
            )
            RingStat(
                fraction = game?.let { if (it.levelSpan == 0) 0f else it.levelXp.toFloat() / it.levelSpan } ?: 0f,
                color = Hcx.Cyan,
                icon = Icons.Filled.Star,
                value = game?.let { "Lv ${it.level}" } ?: "-",
                label = game?.let { "${groupThousands(it.xpToNext)} XP to go" } ?: "Level",
            )
        }
        game?.let { g ->
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hcx.BorderSoft))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Today", color = Hcx.Muted, fontSize = 12.sp)
                Spacer(Modifier.width(6.dp))
                Text("+${g.todayEarned} XP", color = Hcx.Primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (g.todayAtStake > 0) {
                    Spacer(Modifier.width(12.dp))
                    Icon(Icons.Filled.Warning, null, tint = Hcx.Amber, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${g.todayAtStake} XP at stake", color = Hcx.Amber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.weight(1f))
                if (g.multiplier > 1.0) {
                    Text("x" + trimNumber(Math.round(g.multiplier * 100) / 100.0), color = Hcx.Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun RingStat(fraction: Float, color: Color, icon: ImageVector, value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
        Ring(fraction = fraction, color = color, stroke = 9.dp, modifier = Modifier.size(84.dp)) {
            Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(value, color = Hcx.Foreground, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
        Text(label, color = Hcx.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

// ─── Week strip ───────────────────────────────────────────────────────────

@Composable
private fun WeekStrip(rows: List<DayRow>, todayKey: DayKey, selected: DayKey, onSelect: (DayKey) -> Unit) {
    Panel(padding = 12.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            rows.forEach { row ->
                val isToday = row.key == todayKey
                val on = row.key == selected
                val bg by animateColorAsState(if (on) Hcx.SurfaceHigh else Color.Transparent, tween(200), label = "day")
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(bg)
                        .clickable { onSelect(row.key) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        row.key.short.take(2).uppercase(),
                        color = if (isToday) Hcx.Primary else Hcx.Muted,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (row.complete) {
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(Hcx.Primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Check, null, tint = Hcx.OnPrimary, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Ring(
                            fraction = row.fraction,
                            color = if (row.plan.isRest) Hcx.Cyan else Hcx.Primary,
                            stroke = 3.5.dp,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Text(
                                row.iso.takeLast(2).trimStart('0'),
                                color = if (on || isToday) Hcx.Foreground else Hcx.Muted,
                                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Box(Modifier.size(4.dp).clip(CircleShape).background(if (isToday) Hcx.Primary else Color.Transparent))
                }
            }
        }
    }
}

// ─── Mission ──────────────────────────────────────────────────────────────

@Composable
private fun MissionCard(
    row: DayRow,
    isToday: Boolean,
    isPast: Boolean,
    live: ActiveSession?,
    onTick: (Item) -> Unit,
    onStart: (Item) -> Unit,
    onVenue: (Venue) -> Unit,
    onMusic: (Item) -> Unit,
    onMove: (Item.Activity) -> Unit,
) {
    AnimatedContent(
        targetState = row,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
        contentKey = { it.key },
        label = "mission",
    ) { r ->
        Panel(padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Eyebrow(
                        when {
                            isToday -> "Today's mission"
                            isPast -> r.key.long + " · catch up"
                            else -> r.key.long
                        },
                        color = if (isToday) Hcx.Primary else Hcx.Muted,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (r.plan.isRest && norm(r.plan.title) == "rest") "Rest day" else r.plan.title,
                        color = Hcx.Foreground, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp,
                    )
                    r.plan.focus?.let { Text(it, color = Hcx.Muted, fontSize = 13.sp) }
                }
                Ring(fraction = r.fraction, color = if (r.complete) Hcx.Primary else Hcx.Pink, stroke = 5.dp, modifier = Modifier.size(52.dp)) {
                    Text("${r.doneCount}/${r.items.size}", color = Hcx.Foreground, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            val lift = r.items.filterIsInstance<Item.Lift>().firstOrNull()
            if (lift != null && !lift.done && r.canSwitch) {
                Spacer(Modifier.height(14.dp))
                VenueSwitch(selected = r.venue, onPick = onVenue)
            }
            if (lift != null && !lift.done) {
                Spacer(Modifier.height(14.dp))
                val resuming = live != null && live.routineId == null && live.dayKey == r.key
                val minutes = estimateMinutes(lift.day)
                PrimaryButton(
                    text = when {
                        resuming -> "Resume workout"
                        isPast -> "Log ${lift.day.title} for ${r.key.short}"
                        else -> "Start ${lift.day.title}"
                    },
                    onClick = { onStart(lift) },
                    modifier = Modifier.fillMaxWidth(),
                    tall = true,
                    icon = Icons.Filled.PlayArrow,
                )
                if (lift.day.exercises.size > 1) {
                    Text(
                        "${lift.day.exercises.size} exercises · about $minutes min",
                        color = Hcx.Muted, fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        textAlign = TextAlign.Center,
                    )
                }
                musicOf(lift)?.let { call ->
                    Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                        MusicLine(call, onClick = { onMusic(lift) })
                    }
                }
            }

            if (r.items.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    r.items.forEach { item ->
                        ItemRow(
                            item,
                            onTick = { onTick(item) },
                            onStart = { onStart(item) },
                            onMusic = { onMusic(item) },
                            // v33: only an extra not done yet can move. The lifting never does.
                            onMove = if (item is Item.Activity && !item.done) ({ onMove(item) }) else null,
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Text("Nothing planned. Recover.", color = Hcx.Muted, fontSize = 13.sp)
            }
        }
    }
}

/**
 * GYM | HOME, two halves of one pill. The gym is the plan, home is its twin
 * for a day he cannot get there. One tap switches the day card, its list and
 * the workout the Start button builds.
 */
@Composable
private fun VenueSwitch(selected: Venue, onPick: (Venue) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Hcx.SurfaceRaised.copy(alpha = 0.55f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Venue.entries.forEach { v ->
            val on = v == selected
            val bg by animateColorAsState(if (on) Hcx.Primary else Color.Transparent, tween(200), label = "venue")
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .clickable { onPick(v) },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (v == Venue.GYM) Icons.Filled.FitnessCenter else Icons.Filled.Home,
                        contentDescription = null,
                        tint = if (on) Hcx.OnPrimary else Hcx.Muted,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (v == Venue.GYM) "Gym" else "Home · dumbbells",
                        color = if (on) Hcx.OnPrimary else Hcx.Muted,
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ItemRow(item: Item, onTick: () -> Unit, onStart: () -> Unit, onMusic: () -> Unit, onMove: (() -> Unit)? = null) {
    val color: Color
    val icon: ImageVector
    val title: String
    val sub: String
    when (item) {
        is Item.Lift -> {
            color = Hcx.Primary
            icon = Icons.Filled.FitnessCenter
            title = item.day.title
            sub = if (item.day.exercises.size <= 1) item.day.focus ?: "Full routine"
            else "${item.day.exercises.size} exercises · about ${estimateMinutes(item.day)} min"
        }
        is Item.Weight -> {
            color = Hcx.Blue
            icon = Icons.Filled.MonitorWeight
            title = if (item.kg != null) "Weight · " + fmtKg(item.kg) + " kg" else "Weigh in"
            sub = if (item.kg != null) "Tap to fix it" else "Morning, before food"
        }
        is Item.Photos -> {
            color = Hcx.Violet
            icon = Icons.Filled.PhotoCamera
            title = "Progress photos"
            sub = "Monthly check-in · up to 5 photos"
        }
        is Item.Tape -> {
            color = Hcx.Cyan
            icon = Icons.Filled.Straighten
            title = "Tape measurements"
            sub = "Monthly check-in · 8 sites, with the guide"
        }
        is Item.Scale -> {
            color = Hcx.Amber
            icon = Icons.Filled.MonitorWeight
            title = "Smart scale"
            sub = "Monthly check-in · body fat % and muscle kg"
        }
        is Item.Activity -> {
            val kind = ActivityKind.from(item.template.kind)
            color = activityColor(kind)
            icon = activityIcon(kind)
            title = item.template.title
            sub = buildString {
                if (item.moved && item.plannedOn.isNotEmpty()) append("Moved from ").append(dayKeyOfIso(item.plannedOn).short)
                if (item.template.durationMin > 0) {
                    if (isNotEmpty()) append(" · ")
                    append(item.template.durationMin).append(" min")
                }
                if (item.template.note.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(item.template.note)
                }
            }
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (item.done) Hcx.Surface.copy(alpha = 0.5f) else Hcx.SurfaceRaised.copy(alpha = 0.55f))
            .pressable(scaleTo = 0.985f, onClick = onStart)
            .padding(start = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconDisc(icon, color, size = 38.dp, faded = item.done)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (item.done) Hcx.Muted else Hcx.Foreground,
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (sub.isNotEmpty()) Text(sub, color = Hcx.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // v28: green note = music allowed, red crossed note = no music and Spotify
        // blocked. Its own target, so a tap shows the reason and never starts the item.
        musicOf(item)?.let { call -> MusicIcon(call, onClick = onMusic) }
        // v33: move this extra to another day. Its own target, like the music icon.
        if (onMove != null) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable { onMove() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.EditCalendar, contentDescription = "Move to another day", tint = Hcx.Muted, modifier = Modifier.size(20.dp))
            }
        }
        // The tick is its own 48dp target, so a tap on it never starts the item.
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable { onTick() },
            contentAlignment = Alignment.Center,
        ) {
            val bg by animateColorAsState(if (item.done) color else Color.Transparent, tween(220), label = "tick")
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .border(1.8.dp, if (item.done) color else Hcx.Faint, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (item.done) Icon(Icons.Filled.Check, contentDescription = "Done", tint = Hcx.OnPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

// ─── Moving an extra (v33) ────────────────────────────────────────────────

/** "today", "tomorrow", else the weekday, with "next" once it is past this Sunday. */
private fun dayLabel(iso: String, today: String): String {
    if (iso == today) return "today"
    if (iso == addDaysIso(today, 1)) return "tomorrow"
    val sunday = addDaysIso(today, 6 - DayKey.ORDER.indexOf(dayKeyOfIso(today)))
    val name = dayKeyOfIso(iso).long
    return if (iso > sunday) "next $name" else name
}

/**
 * Where should this extra go? Only for when it really has to: the lifting
 * stays on its day, and next week the extra is back on its own day.
 */
@Composable
private fun MoveDialog(item: Item.Activity, on: String, today: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val targets = remember(item, on, today) { moveTargets(item.template.weekday, item.plannedOn, on, today) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Hcx.Surface,
        title = { Text("Move " + item.template.title, color = Hcx.Foreground) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Only when you have to. This week only: next week it is back on " +
                        dayKeyOfIso(item.plannedOn).long + ". The lifting stays where it is.",
                    color = Hcx.Muted, fontSize = 13.sp,
                )
                Spacer(Modifier.height(4.dp))
                targets.forEach { iso ->
                    val back = item.moved && iso == item.plannedOn
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Hcx.SurfaceRaised.copy(alpha = 0.55f))
                            .clickable { onPick(iso) }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            if (back) "Back to " + dayKeyOfIso(iso).long + " (planned)"
                            else dayLabel(iso, today).replaceFirstChar { it.uppercase() },
                            color = if (back) Hcx.Primary else Hcx.Foreground,
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Hcx.Muted) } },
    )
}

// ─── Core lifts ───────────────────────────────────────────────────────────

@Composable
private fun CoreLiftsCard(cores: List<CoreLift>, onOpen: (String) -> Unit) {
    Panel(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Core lifts")
                Text("Where the numbers stand", color = Hcx.Foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
        cores.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { c -> CoreTile(c, Modifier.weight(1f)) { onOpen(c.key) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun CoreTile(c: CoreLift, modifier: Modifier, onOpen: () -> Unit) {
    val t = c.trend
    val color = when (t?.direction) {
        TrendDirection.UP -> Hcx.Primary
        TrendDirection.DOWN -> Hcx.Pink
        else -> Hcx.Cyan
    }
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Hcx.SurfaceRaised.copy(alpha = 0.6f))
            .border(1.dp, Hcx.BorderSoft, RoundedCornerShape(18.dp))
            .pressable(onClick = onOpen)
            .padding(12.dp),
    ) {
        Text(c.label, color = Hcx.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(c.headline, color = Hcx.Foreground, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, maxLines = 1)
        if (c.name != c.label) Text(c.name, color = Hcx.Faint, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (t != null && t.points.size >= 2) {
                Sparkline(t.points, Modifier.weight(1f).height(26.dp), color = color)
                Spacer(Modifier.width(8.dp))
            } else Spacer(Modifier.weight(1f))
            if (t != null) TrendChip(t.direction, t.deltaPct)
        }
    }
}

// ─── Body ─────────────────────────────────────────────────────────────────

@Composable
private fun BodyCard(weights: Map<String, Double>, today: String, onWeigh: () -> Unit) {
    val sorted = weights.toList().sortedBy { it.first }
    val recent = sorted.filter { it.first >= addDaysIso(today, -42) }
    val latest = sorted.lastOrNull()
    val weekAgo = sorted.lastOrNull { it.first <= addDaysIso(today, -7) }
    Panel(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Body")
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        latest?.let { fmtKg(it.second) } ?: "-",
                        color = Hcx.Foreground, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp,
                    )
                    Text(" kg", color = Hcx.Muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 5.dp))
                    Spacer(Modifier.width(10.dp))
                    if (latest != null && weekAgo != null) {
                        val d = Math.round((latest.second - weekAgo.second) * 10) / 10.0
                        if (d != 0.0) {
                            DeltaPill(
                                (if (d > 0) "+" else "") + trimNumber(d) + " kg / wk",
                                color = Hcx.Cyan,
                                modifier = Modifier.padding(bottom = 7.dp),
                            )
                        }
                    }
                }
                Text(
                    when {
                        latest == null -> "Weigh in every morning to see the trend"
                        latest.first == today -> "Weighed today"
                        else -> "Last weighed " + latest.first.drop(5)
                    },
                    color = Hcx.Muted, fontSize = 12.sp,
                )
            }
            if (latest?.first != today) {
                PrimaryButton("Weigh in", onClick = onWeigh, icon = Icons.Filled.MonitorWeight)
            }
        }
        if (recent.size >= 2) {
            Spacer(Modifier.height(12.dp))
            Sparkline(recent.map { it.second }, Modifier.fillMaxWidth().height(56.dp), color = Hcx.Cyan)
        }
    }
}

// ─── Badges ───────────────────────────────────────────────────────────────

@Composable
private fun NextBadgesCard(game: GameState, onOpenRank: () -> Unit) {
    val next = nextBadges(game, 3)
    if (next.isEmpty()) return
    val unlocked = game.badges.count { it.unlocked }
    Panel(padding = 16.dp, onClick = onOpenRank) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Next up")
                Text("$unlocked of ${game.badges.size} badges", color = Hcx.Foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Hcx.Muted)
        }
        Spacer(Modifier.height(12.dp))
        next.forEach { b ->
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BadgeMedal(b.def.group, b.def.tier, unlocked = false, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(b.def.title, color = Hcx.Foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(b.def.description, color = Hcx.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(5.dp))
                    Meter(b.fraction, color = Hcx.Primary, height = 4.dp)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    trimNumber(Math.floor(b.value)) + "/" + trimNumber(b.def.target),
                    color = Hcx.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// ─── Live ─────────────────────────────────────────────────────────────────

@Composable
private fun LiveBanner(live: ActiveSession, onResume: () -> Unit) {
    val total = live.exercises.sumOf { it.sets.size }
    val done = live.exercises.sumOf { ex -> ex.sets.count { it.done } }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.horizontalGradient(listOf(Hcx.Primary, Hcx.PrimaryBright)))
            .pressable(onClick = onResume)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("IN PROGRESS", color = Hcx.OnPrimary.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text(live.title, color = Hcx.OnPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$done of $total sets", color = Hcx.OnPrimary.copy(alpha = 0.75f), fontSize = 12.sp)
        }
        Box(Modifier.size(46.dp).clip(CircleShape).background(Hcx.OnPrimary), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.PlayArrow, "Resume", tint = Hcx.Primary, modifier = Modifier.size(26.dp))
        }
    }
}

// ─── Bits ─────────────────────────────────────────────────────────────────

private fun fmtKg(kg: Double): String =
    if (kg % 1.0 == 0.0) kg.toInt().toString() else "%.1f".format(kg)

@Composable
private fun WeightDialog(date: String, initial: Double?, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var text by remember { mutableStateOf(initial?.let { fmtKg(it) } ?: "") }
    val kg = text.replace(',', '.').toDoubleOrNull()?.takeIf { it in 30.0..250.0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Hcx.Surface,
        shape = RoundedCornerShape(26.dp),
        title = { Text("Morning weight", color = Hcx.Foreground) },
        text = {
            Column {
                Text(if (date == todayISO()) "Today, after the toilet, before food." else date, color = Hcx.Muted, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() || it == '.' || it == ',' }.take(6) },
                    singleLine = true,
                    suffix = { Text("kg", color = Hcx.Muted) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Hcx.Foreground,
                        unfocusedTextColor = Hcx.Foreground,
                        focusedBorderColor = Hcx.Primary,
                        unfocusedBorderColor = Hcx.Border,
                        cursorColor = Hcx.Primary,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = kg != null, onClick = { kg?.let(onSave) }) {
                Text("Save", color = if (kg != null) Hcx.Primary else Hcx.Muted, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Hcx.Muted) } },
    )
}

/** Lifted on this date: a workout log dated then whose title or dayKey is this day's. Routines never count. */
private fun liftedOn(logs: List<ActivityLog>, iso: String, key: DayKey, title: String): Boolean =
    logs.any { l ->
        l.activityType == "Workout" && l.date == iso && norm(l.workoutName) !in ROUTINE_TITLES &&
            (norm(l.workoutName) == norm(title) || l.dayKey == key.wire)
    }

private fun weekDates(): List<String> {
    val c = Calendar.getInstance()
    c.timeInMillis = weekStart(System.currentTimeMillis())
    return List(7) { i ->
        if (i > 0) c.add(Calendar.DAY_OF_MONTH, 1)
        isoOf(c.timeInMillis)
    }
}

private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

private fun longToday(): String {
    val c = Calendar.getInstance()
    return todayDayKey().long + ", " + c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[c.get(Calendar.MONTH)]
}

private fun phaseLine(program: WorkoutProgram, info: ActivePhaseInfo): String {
    val label = program.phases[info.phase]?.label ?: info.phase.wire.replaceFirstChar { it.uppercase() }
    val base = label + " week " + info.weekInPhase + " of " + info.totalInPhase + " · cycle " + info.cycleNumber
    return if (info.isOverride) "$base · pinned" else base
}

// v26: a superset lift rests only its short superset rest, so the time it saves shows here.
private fun estimateMinutes(day: DayPlan): Int =
    maxOf(5, day.exercises.sumOf { it.sets * ((it.ssRest ?: it.rest ?: DEFAULT_REST) + SET_WORK_SEC) } / 60)

private fun activityColor(kind: ActivityKind): Color = when (kind) {
    ActivityKind.RUN -> Hcx.Primary
    ActivityKind.ROPE -> Hcx.Amber
    ActivityKind.BOXING -> Hcx.Pink
    ActivityKind.NECK -> Hcx.Violet
    ActivityKind.SAUNA -> Color(0xFFFF7A59)
    ActivityKind.MOBILITY -> Hcx.Cyan
    ActivityKind.POSTURE -> Color(0xFF5EEAD4)
    ActivityKind.SKILL -> Hcx.Blue
    ActivityKind.REST -> Hcx.Muted
    ActivityKind.OTHER -> Hcx.Muted
}

private fun activityIcon(kind: ActivityKind): ImageVector = when (kind) {
    ActivityKind.RUN -> Icons.Filled.DirectionsRun
    ActivityKind.ROPE -> Icons.Filled.Bolt
    ActivityKind.BOXING -> Icons.Filled.SportsMma
    ActivityKind.NECK -> Icons.Filled.AccessibilityNew
    ActivityKind.SAUNA -> Icons.Filled.LocalFireDepartment
    ActivityKind.MOBILITY -> Icons.Filled.SelfImprovement
    ActivityKind.POSTURE -> Icons.Filled.Accessibility
    ActivityKind.SKILL -> Icons.Filled.Star
    ActivityKind.REST -> Icons.Filled.Bedtime
    ActivityKind.OTHER -> Icons.Filled.MoreHoriz
}

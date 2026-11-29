package com.hustlecorex.workout.ui.week

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.data.WorkoutRepository
import com.hustlecorex.workout.data.db.ActivityTemplateEntity
import com.hustlecorex.workout.domain.ActivityKind
import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.DayPlan
import com.hustlecorex.workout.domain.ExerciseKind
import com.hustlecorex.workout.domain.getActivePhase
import com.hustlecorex.workout.domain.isoOf
import com.hustlecorex.workout.domain.todayDayKey
import com.hustlecorex.workout.domain.todayISO
import com.hustlecorex.workout.domain.weekStart
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.ScreenHeader
import com.hustlecorex.workout.ui.components.Chip
import com.hustlecorex.workout.ui.components.EmptyState
import com.hustlecorex.workout.ui.components.GhostButton
import com.hustlecorex.workout.ui.components.Meter
import com.hustlecorex.workout.ui.components.NumberField
import com.hustlecorex.workout.ui.components.Panel
import com.hustlecorex.workout.ui.components.PrimaryButton
import com.hustlecorex.workout.ui.components.StatTile
import com.hustlecorex.workout.ui.components.Well
import kotlinx.coroutines.launch
import com.hustlecorex.workout.platform.Calendar
import com.hustlecorex.workout.platform.System

/**
 * THE BODY TO-DO LIST: everything that is training and is not the lifting plan.
 *
 * TWO THINGS LIVE HERE AND THEY ARE NOT THE SAME THING. Conflating them is the
 * one mistake that breaks this whole feature, so it is worth being explicit:
 *
 *   A TEMPLATE is "a sauna every Wednesday". It repeats. It is a row in
 *   activity_templates and it has no date on it at all, only a weekday.
 *
 *   A COMPLETION is "the sauna on Wednesday the 3rd". It is history. It is a
 *   row in completions carrying a real date, plus its own copy of the title,
 *   kind and duration so the record still reads correctly after the template
 *   is renamed or deleted.
 *
 * Ticking a box writes or deletes a COMPLETION. It never touches the template.
 * That is why browsing back three weeks shows what was actually done then
 * rather than today's plan painted over the past, and why editing "Sauna" to
 * "Sauna and plunge" does not rewrite last month.
 *
 * LIFTING IS NEVER TICKED BY HAND. A day counts as lifted if and only if a
 * workout log exists for that date, so there is no checkbox for it anywhere on
 * this screen. A hand tick would let the week say a session happened with no
 * sets behind it, and every trend, PR and suggestion downstream reads the log,
 * not the tick.
 */
@Composable
fun WeekScreen(repo: WorkoutRepository, onOpenSession: () -> Unit) {
    val scope = rememberCoroutineScope()
    val todayIso = todayISO()
    val todayKey = todayDayKey()

    // 0 = the week containing today. Negative is back, positive is forward.
    var weekOffset by remember { mutableStateOf(0) }

    val anchorMs = remember(weekOffset, todayIso) { weekAnchorMs(weekOffset) }
    val dates = remember(anchorMs) { weekDates(anchorMs) }
    val from = dates.first()
    val to = dates.last()

    val program by remember { repo.program() }.collectAsState(initial = null)
    val templates by remember { repo.templates() }.collectAsState(initial = emptyList())
    val completions by remember(from, to) { repo.completions(from, to) }
        .collectAsState(initial = emptyList())

    // There is no logsBetween() on the repository, only logsSince(). Everything
    // after this week's Monday comes back and the tail is dropped in memory.
    // At four sessions a week that is a handful of rows even a year out.
    val logsSince by remember(from) { repo.logsSince(from) }.collectAsState(initial = emptyList())

    // ONE DAY OPEN AT A TIME, and today is the one. Seven expanded cards is a
    // scroll job on a phone, and the day you are standing in is the only one
    // you act on. Keyed on weekOffset so paging collapses everything, and a
    // week that does not contain today opens nothing rather than guessing.
    var expanded by remember(weekOffset) {
        mutableStateOf(if (weekOffset == 0) todayKey else null)
    }

    // Optimistic tick overrides, keyed "date|templateId". The Room flow is the
    // truth. This only covers the frames between the thumb and the disk write.
    var pending by remember { mutableStateOf(mapOf<String, Boolean>()) }

    var editor by remember { mutableStateOf<Draft?>(null) }

    val doneKeys = remember(completions) {
        completions.map { it.doneOn + "|" + it.refId }.toSet()
    }

    // An override the database has caught up with is redundant, and dropping it
    // is what hands control back to the flow once a write lands. Without this
    // the override would outlive its own truth and a later delete from anywhere
    // else would be invisible.
    LaunchedEffect(doneKeys) {
        if (pending.isNotEmpty()) {
            pending = pending.filterNot { (k, v) -> doneKeys.contains(k) == v }
        }
    }

    val prog = program
    if (prog == null) {
        // program() falls back to the seeded default rather than emitting null,
        // so this is one frame off a cold Room read and never a real state.
        ScreenHeader("Week")
        return
    }

    // THE PHASE IS READ FROM THE VIEWED WEEK'S MONDAY, not from now. Browsing
    // back has to show the plan that was really programmed then, otherwise a
    // deload week three weeks ago renders as this week's build day and the
    // catch-up button would start the wrong session against that date.
    //
    // Noon rather than midnight: cycleStartDate is a local Monday midnight too,
    // and across a DST change the gap between two Mondays is an hour off a
    // whole week, which floors back into the previous week. Noon absorbs it.
    val info = remember(prog, anchorMs) { getActivePhase(prog, anchorMs + HALF_DAY_MS) }
    val phase = info.phase
    val plan = prog.phases[phase]

    val active = remember(templates) { templates.filter { it.active } }
    val byWeekday = remember(active) { active.groupBy { it.weekday } }
    val logsByDate = remember(logsSince, dates) {
        val want = dates.toSet()
        logsSince.filter { it.date in want }.groupBy { it.date }
    }

    fun isDone(date: String, refId: String): Boolean {
        val k = "$date|$refId"
        return pending[k] ?: doneKeys.contains(k)
    }

    fun tick(t: ActivityTemplateEntity, date: String) {
        val k = date + "|" + t.id
        val next = !isDone(date, t.id)
        // Flip first, write second. A checkbox that waits on a disk round trip
        // reads as a dropped tap on a cold phone, and this is a single row.
        pending = pending + (k to next)
        scope.launch {
            val wrote = runCatching { repo.toggleCompletion(t, date) }.getOrNull()
            // Roll back both on failure and on a toggle that raced something
            // else into the opposite state. The box must never claim a write
            // that did not happen.
            if (wrote != next) pending = pending - k
        }
    }

    fun start(dayKey: DayKey, date: String) {
        scope.launch {
            // A past day logs against ITS date, which is the entire point of
            // catching one up. Today and a day run early both log against
            // today, because that is when the work is actually being done.
            val forDate = if (date < todayIso) date else todayIso
            repo.startDay(prog, phase, dayKey, forDate = forDate)
            onOpenSession()
        }
    }

    // ── Week totals ──────────────────────────────────────────────────────
    var weekDone = 0
    var weekTotal = 0
    var liftDays = 0
    var loggedMin = 0
    dates.forEachIndexed { i, date ->
        val key = DayKey.ORDER[i]
        val dayPlan = plan?.days?.get(key)
        val rows = byWeekday[key.sundayFirstIndex].orEmpty()
        val lifted = logsByDate[date].orEmpty().isNotEmpty()
        val liftCounts = (dayPlan?.isRest != true) || lifted
        weekTotal += rows.size + if (liftCounts) 1 else 0
        weekDone += rows.count { isDone(date, it.id) } + if (lifted) 1 else 0
        if (lifted) liftDays++
        loggedMin += logsByDate[date].orEmpty().sumOf { it.duration }
    }
    loggedMin += completions.filter { it.doneOn in dates }.sumOf { it.durationMin }

    val pct = if (weekTotal == 0) 0 else weekDone * 100 / weekTotal
    // 80 percent is the line because a week is seven days of small jobs and
    // holding every one of them is not the target. Four fifths is.
    val barColor = if (pct >= 80) Hcx.Success else Hcx.Primary
    val phaseAccent = parseHex(plan?.accent, Hcx.Primary)

    // Today first, the rest wrapping around it. A phone shows one card at a
    // time, so Monday-first buries the day you opened the app for under four
    // days you have already been through.
    val order = remember(weekOffset, todayKey) {
        if (weekOffset != 0) DayKey.ORDER
        else {
            val start = DayKey.ORDER.indexOf(todayKey)
            List(7) { DayKey.ORDER[(start + it) % 7] }
        }
    }

    Column(Modifier.fillMaxSize().background(Hcx.Background)) {
        ScreenHeader(
            "Week",
            plan?.let { "${it.label} week ${info.weekInPhase}/${info.totalInPhase} · cycle ${info.cycleNumber}" },
        )

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                WeekNav(
                    offset = weekOffset,
                    from = from,
                    to = to,
                    onBack = { weekOffset-- },
                    onForward = { weekOffset++ },
                    onToday = { weekOffset = 0 },
                )
            }

            item {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "$weekDone of $weekTotal done",
                            color = Hcx.Foreground,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "$pct%",
                            color = barColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(9.dp))
                    Meter(
                        fraction = if (weekTotal == 0) 0f else weekDone.toFloat() / weekTotal,
                        color = barColor,
                        height = 8.dp,
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(
                            "Done",
                            "$weekDone/$weekTotal",
                            sub = "this week",
                            accent = barColor,
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            "Lifting",
                            liftDays.toString(),
                            sub = if (liftDays == 1) "session" else "sessions",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(
                            "Logged",
                            formatMinutes(loggedMin),
                            sub = "lifting plus ticks",
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            "Phase",
                            plan?.short ?: "-",
                            sub = "week ${info.weekInPhase}/${info.totalInPhase}",
                            accent = phaseAccent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Shown above the days rather than instead of them: with no
            // templates the lifting half of the week still works, and hiding it
            // behind an empty state would read as a broken screen.
            if (templates.isEmpty()) {
                item {
                    Panel {
                        EmptyState(
                            "Only lifting is in here so far",
                            "The sauna, the mobility work, the runs, the rope, the boxing and the " +
                                "neck work are all missing. Laying the standard week down gives you " +
                                "something to tick and something to edit.",
                        )
                        PrimaryButton(
                            "Set the week up",
                            onClick = { scope.launch { repo.seedWeek() } },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            items(order.size) { i ->
                val key = order[i]
                val date = dates[DayKey.ORDER.indexOf(key)]
                val dayPlan = plan?.days?.get(key)
                    ?: DayPlan(key = key, title = key.long, rest = true)
                val rows = byWeekday[key.sundayFirstIndex].orEmpty()
                val dayLogs = logsByDate[date].orEmpty()
                val lifted = dayLogs.isNotEmpty()
                val liftCounts = !dayPlan.isRest || lifted

                DayCard(
                    dayKey = key,
                    date = date,
                    isToday = date == todayIso,
                    plan = dayPlan,
                    rows = rows,
                    logs = dayLogs,
                    done = rows.count { isDone(date, it.id) } + if (lifted) 1 else 0,
                    total = rows.size + if (liftCounts) 1 else 0,
                    expanded = expanded == key,
                    isDone = { t -> isDone(date, t.id) },
                    onToggleExpand = { expanded = if (expanded == key) null else key },
                    onTick = { t -> tick(t, date) },
                    onEdit = { t -> editor = Draft.of(t) },
                    onAdd = { editor = Draft.blank(key) },
                    onStart = { start(key, date) },
                    startLabel = when {
                        date < todayIso -> "Catch this one up"
                        date == todayIso -> "Start"
                        else -> "Run it early"
                    },
                )
            }
        }
    }

    editor?.let { draft ->
        ActivityEditor(
            draft = draft,
            onChange = { editor = it },
            onDismiss = { editor = null },
            onSave = {
                val d = draft
                scope.launch {
                    val original = d.original
                    if (original == null) {
                        repo.addTemplate(
                            weekday = d.day.sundayFirstIndex,
                            kind = d.kind.wire,
                            title = d.title.trim(),
                            durationMin = d.minutes,
                            note = d.note.trim(),
                            timeOfDay = d.whenText.trim(),
                        )
                    } else {
                        // A whole-row write, so sortOrder and active survive an
                        // edit. Only the fields the sheet owns are replaced.
                        repo.updateTemplate(
                            original.copy(
                                weekday = d.day.sundayFirstIndex,
                                kind = d.kind.wire,
                                title = d.title.trim(),
                                durationMin = d.minutes,
                                note = d.note.trim(),
                                timeOfDay = d.whenText.trim(),
                            ),
                        )
                    }
                }
                editor = null
            },
            onRemove = {
                val id = draft.original?.id
                if (id != null) scope.launch { repo.deleteTemplate(id) }
                editor = null
            },
        )
    }
}

// ─── Week navigation ──────────────────────────────────────────────────────

@Composable
private fun WeekNav(
    offset: Int,
    from: String,
    to: String,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToday: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ArrowButton(Icons.Filled.ChevronLeft, "Previous week", onBack)
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                when (offset) {
                    0 -> "This week"
                    -1 -> "Last week"
                    1 -> "Next week"
                    else -> shortDate(from) + " - " + shortDate(to)
                },
                color = Hcx.Foreground,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            if (offset != 0) {
                Text(
                    shortDate(from) + " - " + shortDate(to),
                    color = Hcx.Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }
        ArrowButton(Icons.Filled.ChevronRight, "Next week", onForward)
        // Only offered once you are actually lost. A permanent Today button on
        // the week you are already looking at is a control that does nothing.
        if (offset != 0) {
            Spacer(Modifier.width(8.dp))
            GhostButton("Today", onClick = onToday, color = Hcx.Primary)
        }
    }
}

@Composable
private fun ArrowButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Hcx.Surface)
            .border(1.dp, Hcx.Border, RoundedCornerShape(12.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = Hcx.Foreground, modifier = Modifier.size(21.dp))
    }
}

// ─── One day ──────────────────────────────────────────────────────────────

@Composable
private fun DayCard(
    dayKey: DayKey,
    date: String,
    isToday: Boolean,
    plan: DayPlan,
    rows: List<ActivityTemplateEntity>,
    logs: List<ActivityLog>,
    done: Int,
    total: Int,
    expanded: Boolean,
    isDone: (ActivityTemplateEntity) -> Boolean,
    onToggleExpand: () -> Unit,
    onTick: (ActivityTemplateEntity) -> Unit,
    onEdit: (ActivityTemplateEntity) -> Unit,
    onAdd: () -> Unit,
    onStart: () -> Unit,
    startLabel: String,
) {
    val complete = total > 0 && done == total
    Panel(accent = if (isToday) Hcx.Primary.copy(alpha = 0.45f) else null) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onToggleExpand() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DateBadge(dayKey, date, isToday)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        plan.title,
                        color = Hcx.Foreground,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isToday) {
                        Spacer(Modifier.width(7.dp))
                        Chip("Today", Hcx.Primary, filled = true)
                    }
                }
                val focus = plan.focus
                if (focus != null) {
                    Text(
                        focus,
                        color = Hcx.Muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "$done/$total",
                color = if (complete) Hcx.Success else Hcx.Muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = Hcx.Muted,
                modifier = Modifier.size(22.dp),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                LiftingBlock(plan, logs, onStart, startLabel)

                if (rows.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    rows.forEach { t ->
                        TickRow(
                            template = t,
                            done = isDone(t),
                            onTick = { onTick(t) },
                            onEdit = { onEdit(t) },
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                GhostButton(
                    "Add to " + dayKey.long,
                    onClick = onAdd,
                    color = Hcx.Muted,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DateBadge(dayKey: DayKey, date: String, isToday: Boolean) {
    Column(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isToday) Hcx.Primary.copy(alpha = 0.14f) else Hcx.SurfaceRaised)
            .border(
                1.dp,
                if (isToday) Hcx.Primary.copy(alpha = 0.40f) else Hcx.Border,
                RoundedCornerShape(12.dp),
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            dayKey.short.uppercase(),
            color = if (isToday) Hcx.Primary else Hcx.Muted,
            fontSize = 9.sp,
            letterSpacing = 0.7.sp,
        )
        Text(
            dayOfMonth(date),
            color = if (isToday) Hcx.Primary else Hcx.Foreground,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * THE ONE BLOCK WITH NO CHECKBOX ON IT.
 *
 * A day is lifted because a log exists for that date, full stop. So this either
 * reports the log or offers the button that creates one, and there is nothing
 * in between for a thumb to fake.
 */
@Composable
private fun LiftingBlock(
    plan: DayPlan,
    logs: List<ActivityLog>,
    onStart: () -> Unit,
    startLabel: String,
) {
    val minutes = logs.sumOf { it.duration }

    if (logs.isNotEmpty()) {
        Well {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Hcx.Success),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color(0xFF0A0A0A),
                        modifier = Modifier.size(15.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Logged · " + formatMinutes(minutes),
                        color = Hcx.Success,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        logs.joinToString(", ") { it.workoutName },
                        color = Hcx.Muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        return
    }

    if (plan.isRest) {
        // Quiet on purpose. A rest day with a button on it invites you to
        // undo the rest, which is the one thing the plan is asking for.
        Well {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Chip("Rest", Hcx.Muted)
                Spacer(Modifier.width(9.dp))
                Text(
                    plan.focus ?: "Nothing to lift today",
                    color = Hcx.Muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        return
    }

    // MAIN first, because that is what the day is for. The fallback keeps a
    // day that is all accessory work from rendering an empty lift list.
    val lifts = plan.exercises
        .filter { it.kind == ExerciseKind.MAIN }
        .ifEmpty { plan.exercises.filter { it.kind != ExerciseKind.WARMUP } }
        .take(5)

    Well {
        Text(
            plan.title,
            color = Hcx.Foreground,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (lifts.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            lifts.forEach { ex ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(
                        ex.name,
                        color = Hcx.Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${ex.sets} x ${ex.reps}",
                        color = Hcx.Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        PrimaryButton(startLabel, onClick = onStart, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * THE TICK TARGET AND THE EDIT CONTROL ARE SIBLINGS IN A ROW, NEVER STACKED.
 *
 * The web version floated the edit control on top of the tick row, and it ate
 * the middle of the thumb's landing zone: taps aimed at the checkbox opened the
 * editor instead, which is maddening precisely because it looks like nothing
 * is overlapping. Two boxes laid out side by side cannot do that to each other.
 * Both clear 44dp, so neither has to be aimed at.
 */
@Composable
private fun TickRow(
    template: ActivityTemplateEntity,
    done: Boolean,
    onTick: () -> Unit,
    onEdit: () -> Unit,
) {
    val kind = ActivityKind.from(template.kind)
    val color = kindColor(kind)

    Row(
        Modifier.fillMaxWidth().padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onTick() }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (done) color else Color.Transparent)
                    .border(
                        1.dp,
                        if (done) color else color.copy(alpha = 0.45f),
                        RoundedCornerShape(8.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (done) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color(0xFF0A0A0A),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    template.title,
                    color = if (done) Hcx.Muted else Hcx.Foreground,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Chip(kind.label, color)
                    if (template.durationMin > 0) {
                        Spacer(Modifier.width(7.dp))
                        Text("${template.durationMin}m", color = Hcx.Muted, fontSize = 11.sp)
                    }
                    if (template.timeOfDay.isNotBlank()) {
                        Spacer(Modifier.width(7.dp))
                        Text(
                            template.timeOfDay,
                            color = Hcx.Muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onEdit() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Edit,
                contentDescription = "Edit " + template.title,
                tint = Hcx.Muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

// ─── The editor ───────────────────────────────────────────────────────────

/**
 * What the sheet is holding. `original` is null for a new template and is the
 * untouched row otherwise, which is what lets a save preserve sortOrder and
 * the active flag instead of quietly resetting them.
 */
private data class Draft(
    val original: ActivityTemplateEntity?,
    val kind: ActivityKind,
    val title: String,
    val day: DayKey,
    val minutes: Int,
    val whenText: String,
    val note: String,
) {
    companion object {
        fun blank(day: DayKey) = Draft(
            original = null,
            kind = ActivityKind.MOBILITY,
            title = "",
            day = day,
            minutes = 15,
            whenText = "",
            note = "",
        )

        fun of(t: ActivityTemplateEntity) = Draft(
            original = t,
            kind = ActivityKind.from(t.kind),
            title = t.title,
            day = DayKey.fromSundayFirst(t.weekday) ?: DayKey.MONDAY,
            minutes = t.durationMin,
            whenText = t.timeOfDay,
            note = t.note,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActivityEditor(
    draft: Draft,
    onChange: (Draft) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var dayMenu by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = Hcx.Surface,
        contentColor = Hcx.Foreground,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                // imePadding OUTSIDE the scroll, so the keyboard shrinks the
                // viewport rather than sliding the content out from under it.
                // The note field sits at the bottom of a tall sheet and is the
                // one that stops being reachable when this is the other way up.
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                // This edits the repeating template, not one day's tick. Saying
                // so out loud is the only cheap guard against someone opening
                // this to "uncheck Tuesday" and deleting every Tuesday.
                if (draft.original == null) "New weekly activity" else "Edit weekly activity",
                color = Hcx.Foreground,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "This repeats every " + draft.day.long + ". Ticking a box is separate and only " +
                    "ever affects that one date.",
                color = Hcx.Muted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )

            KindGrid(draft.kind) { onChange(draft.copy(kind = it)) }

            EditorField(
                label = "Title",
                value = draft.title,
                placeholder = "Sauna",
                onChange = { onChange(draft.copy(title = it)) },
            )

            Column {
                Text("DAY", color = Hcx.Muted, fontSize = 10.sp, letterSpacing = 0.8.sp)
                Spacer(Modifier.height(5.dp))
                Box {
                    GhostButton(
                        draft.day.long,
                        onClick = { dayMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DropdownMenu(
                        expanded = dayMenu,
                        onDismissRequest = { dayMenu = false },
                        modifier = Modifier.background(Hcx.SurfaceRaised),
                    ) {
                        DayKey.ORDER.forEach { d ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        d.long,
                                        color = if (d == draft.day) Hcx.Primary else Hcx.Foreground,
                                        fontSize = 15.sp,
                                    )
                                },
                                onClick = {
                                    onChange(draft.copy(day = d))
                                    dayMenu = false
                                },
                            )
                        }
                    }
                }
            }

            NumberField(
                value = draft.minutes.toDouble(),
                onChange = { onChange(draft.copy(minutes = it.toInt())) },
                step = 5.0,
                label = "Minutes",
                min = 0.0,
                max = 240.0,
                modifier = Modifier.fillMaxWidth(),
            )

            EditorField(
                label = "When",
                value = draft.whenText,
                placeholder = "Optional. After the lift, before bed",
                onChange = { onChange(draft.copy(whenText = it)) },
            )

            EditorField(
                label = "Note",
                value = draft.note,
                placeholder = "Optional",
                onChange = { onChange(draft.copy(note = it)) },
                singleLine = false,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(
                    "Save",
                    onClick = onSave,
                    enabled = draft.title.isNotBlank(),
                    modifier = Modifier.weight(1f),
                )
                GhostButton("Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
            }

            if (draft.original != null) {
                GhostButton(
                    "Remove",
                    onClick = { confirmRemove = true },
                    color = Hcx.Danger,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            containerColor = Hcx.Surface,
            title = { Text("Remove " + draft.title + "?", color = Hcx.Foreground) },
            text = {
                Text(
                    "It stops appearing every " + draft.day.long + " from now on. Days you have " +
                        "already ticked keep their history.",
                    color = Hcx.Muted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    onRemove()
                }) { Text("Remove", color = Hcx.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) {
                    Text("Keep it", color = Hcx.Muted)
                }
            },
        )
    }
}

/**
 * Hand-chunked rather than a FlowRow: FlowRow is still opt-in experimental on
 * this Compose line, and nine fixed cells do not need the layout pass.
 */
@Composable
private fun KindGrid(selected: ActivityKind, onPick: (ActivityKind) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("KIND", color = Hcx.Muted, fontSize = 10.sp, letterSpacing = 0.8.sp)
        ActivityKind.entries.toList().chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    val color = kindColor(k)
                    val on = k == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) color.copy(alpha = 0.18f) else Hcx.Background)
                            .border(
                                1.dp,
                                if (on) color else Hcx.Border,
                                RoundedCornerShape(12.dp),
                            )
                            .clickable { onPick(k) }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            k.label,
                            color = if (on) color else Hcx.Muted,
                            fontSize = 13.sp,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * Hand-rolled rather than OutlinedTextField, for the same reason Kit.kt hand
 * rolls everything: the M3 field carries its own container, label and state
 * colours, and bending all of them to this palette is more code than the field.
 */
@Composable
private fun EditorField(
    label: String,
    value: String,
    placeholder: String,
    onChange: (String) -> Unit,
    singleLine: Boolean = true,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label.uppercase(), color = Hcx.Muted, fontSize = 10.sp, letterSpacing = 0.8.sp)
        Spacer(Modifier.height(5.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            textStyle = TextStyle(color = Hcx.Foreground, fontSize = 15.sp),
            cursorBrush = SolidColor(Hcx.Primary),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Hcx.Background)
                .border(1.dp, Hcx.Border, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(placeholder, color = Hcx.Muted.copy(alpha = 0.55f), fontSize = 15.sp)
                    }
                    inner()
                }
            },
        )
    }
}

// ─── Small helpers ────────────────────────────────────────────────────────

private const val HALF_DAY_MS = 43_200_000L

/**
 * The colour is the kind's own, never invented here. Wrapped because the kind
 * column is stored as a free string so a value from a newer build survives a
 * round trip, and a hex this build cannot parse must not take the screen down.
 */
private fun kindColor(kind: ActivityKind): Color = parseHex(kind.hex, Hcx.Muted)

private fun parseHex(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    // android.graphics.Color.parseColor's #RRGGBB and #AARRGGBB.
    return runCatching {
        val h = hex.trim().removePrefix("#")
        val v = h.toLong(16)
        when (h.length) {
            6 -> Color(0xFF000000 or v)
            8 -> Color(v)
            else -> error("bad colour")
        }
    }.getOrDefault(fallback)
}

/**
 * Monday 00:00 local for the week `offset` weeks from the one containing now.
 *
 * add() on DAY_OF_MONTH rather than a raw 7 * 86_400_000 shift, then snapped
 * again: a week spanning a DST change is 23 or 25 hours, and raw arithmetic
 * lands on Sunday 23:00, which belongs to the week before.
 */
private fun weekAnchorMs(offset: Int): Long {
    val c = Calendar.getInstance()
    c.timeInMillis = weekStart(System.currentTimeMillis())
    c.add(Calendar.DAY_OF_MONTH, offset * 7)
    return weekStart(c.timeInMillis)
}

/** Seven ISO dates, index 0 = Monday, matching DayKey.ORDER. */
private fun weekDates(anchorMs: Long): List<String> {
    val c = Calendar.getInstance()
    return List(7) { i ->
        c.timeInMillis = anchorMs
        c.add(Calendar.DAY_OF_MONTH, i)
        isoOf(c.timeInMillis)
    }
}

/** "2026-09-03" reads as "3". Sliced rather than parsed: isoOf already built it from local parts. */
private fun dayOfMonth(iso: String): String =
    iso.substring(8, 10).trimStart('0').ifEmpty { "1" }

/** "2026-09-03" reads as "3/9". */
private fun shortDate(iso: String): String {
    val d = iso.substring(8, 10).trimStart('0').ifEmpty { "1" }
    val m = iso.substring(5, 7).trimStart('0').ifEmpty { "1" }
    return "$d/$m"
}

private fun formatMinutes(total: Int): String {
    if (total <= 0) return "0m"
    val h = total / 60
    val m = total % 60
    return when {
        h == 0 -> "${m}m"
        m == 0 -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

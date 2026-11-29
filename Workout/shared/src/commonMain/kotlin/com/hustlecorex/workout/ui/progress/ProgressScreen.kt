package com.hustlecorex.workout.ui.progress

import androidx.compose.ui.backhandler.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.data.WorkoutRepository
import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.CORE_STATS
import com.hustlecorex.workout.domain.ExerciseTrend
import com.hustlecorex.workout.domain.LoadMode
import com.hustlecorex.workout.domain.LoggedExercise
import com.hustlecorex.workout.domain.LoggedSet
import com.hustlecorex.workout.domain.PRKind
import com.hustlecorex.workout.domain.PRRecord
import com.hustlecorex.workout.domain.bandLabel
import com.hustlecorex.workout.domain.currentBests
import com.hustlecorex.workout.domain.fmtPRValue
import com.hustlecorex.workout.domain.isoOf
import com.hustlecorex.workout.domain.logExercises
import com.hustlecorex.workout.domain.loggedMode
import com.hustlecorex.workout.domain.norm
import com.hustlecorex.workout.domain.prContext
import com.hustlecorex.workout.domain.prsForSession
import com.hustlecorex.workout.domain.todayISO
import com.hustlecorex.workout.domain.trendKey
import com.hustlecorex.workout.domain.trustedE1rm
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.ScreenHeader
import com.hustlecorex.workout.ui.components.ChartPoint
import com.hustlecorex.workout.ui.components.Chip
import com.hustlecorex.workout.ui.components.EmptyState
import com.hustlecorex.workout.ui.components.InteractiveLineChart
import com.hustlecorex.workout.ui.components.Panel
import com.hustlecorex.workout.ui.components.SectionHeader
import com.hustlecorex.workout.ui.components.Sparkline
import com.hustlecorex.workout.ui.components.StatTile
import com.hustlecorex.workout.ui.components.TrendChip
import com.hustlecorex.workout.ui.components.trimNumber
import com.hustlecorex.workout.ui.run.RunsTab
import kotlinx.coroutines.launch
import com.hustlecorex.workout.platform.Calendar
import com.hustlecorex.workout.platform.Math

/**
 * PROGRESS: what was done, and whether it is working.
 *
 * TWO TABS, ONE SEARCH BOX that never scrolls away.
 *   Sessions   every workout, grouped by the last 7 days, 8-28 days and
 *              earlier. Tap one and it opens with every set, the weights and
 *              the records it set.
 *   Exercises  every lift. Tap one for a chart you can touch: drag across it
 *              and each session's sets show underneath.
 *
 * Detail screens are a small stack owned here, so back always goes one level
 * up: exercise to the session it was opened from, session to the list.
 *
 * Everything is derived from the log on the fly. A trend and a record are pure
 * functions of the history, so a stored copy would only ever disagree with it
 * after a session is deleted.
 *
 * A NUMBER THAT CANNOT BE COMPUTED IS NOT SHOWN. No record, no card. No
 * trustworthy 1RM (every set over 12 reps), no 1RM chart. A zero would read as
 * "you did nothing", which is a different claim to "there is nothing to measure".
 */

private val C_1RM = Color(0xFFA855F7)
private val C_WEIGHT = Color(0xFFFF7A00)
private val C_VOLUME = Color(0xFF06B6D4)
private val C_REPS = Color(0xFF10B981)

private fun modeColor(mode: LoadMode): Color = when (mode) {
    LoadMode.WEIGHTED -> Hcx.Primary
    LoadMode.MACHINE -> C_WEIGHT
    LoadMode.BODYWEIGHT -> C_VOLUME
}

private fun modeLabel(mode: LoadMode): String = when (mode) {
    LoadMode.WEIGHTED -> "Weighted"
    LoadMode.MACHINE -> "Machine"
    LoadMode.BODYWEIGHT -> "Bodyweight"
}

// ─── Dates, built from LOCAL parts only ───────────────────────────────────

private val MONTHS = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)
private val WEEKDAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

/**
 * A local Calendar parked on an ISO date's midnight. Parsed by hand, because
 * every instant-based route into this goes via UTC somewhere and shifts the day
 * back east of Greenwich.
 */
private fun calOf(iso: String): Calendar? {
    if (iso.length < 10 || iso[4] != '-' || iso[7] != '-') return null
    val y = iso.substring(0, 4).toIntOrNull() ?: return null
    val m = iso.substring(5, 7).toIntOrNull() ?: return null
    val d = iso.substring(8, 10).toIntOrNull() ?: return null
    val cal = Calendar.getInstance()
    cal.clear()
    cal.set(y, m - 1, d)
    return cal
}

/** "Sep 11". */
private fun shortDate(iso: String): String {
    val cal = calOf(iso) ?: return iso
    return MONTHS[cal.get(Calendar.MONTH)] + " " + cal.get(Calendar.DAY_OF_MONTH)
}

/** "Thu, Sep 11". */
private fun longDate(iso: String): String {
    val cal = calOf(iso) ?: return iso
    return WEEKDAYS[cal.get(Calendar.DAY_OF_WEEK) - 1] + ", " +
        MONTHS[cal.get(Calendar.MONTH)] + " " + cal.get(Calendar.DAY_OF_MONTH)
}

/** The last n local dates, OLDEST FIRST, today last. */
private fun lastNDates(n: Int): List<String> {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -(n - 1))
    return List(n) {
        val iso = isoOf(cal.timeInMillis)
        cal.add(Calendar.DAY_OF_YEAR, 1)
        iso
    }
}

/**
 * The run of consecutive trained days, WITH YESTERDAY COUNTING AS ALIVE.
 * Anchoring on today alone reads zero every morning before training, which is
 * exactly when this screen gets looked at.
 */
private fun streakDays(trained: Set<String>): Int {
    val cal = Calendar.getInstance()
    if (isoOf(cal.timeInMillis) !in trained) cal.add(Calendar.DAY_OF_YEAR, -1)
    var n = 0
    while (isoOf(cal.timeInMillis) in trained) {
        n++
        cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    return n
}

// ─── Derived rows ─────────────────────────────────────────────────────────

private data class ExerciseRow(
    /** trendKey(name, mode). The identity of an exercise everywhere on this screen. */
    val key: String,
    /** norm(name). */
    val exercise: String,
    val displayName: String,
    val mode: LoadMode,
    val timed: Boolean,
    /** Distinct DATES, not logs. Two logs on one day are one session. */
    val sessions: Int,
    val lastDate: String,
    /** The formatted standing best, or null when the history holds no record. */
    val best: String?,
    val trend: ExerciseTrend?,
)

private class RowAgg(var displayName: String, val mode: LoadMode) {
    var timed = false
    val dates = LinkedHashSet<String>()
}

private fun buildRows(
    workouts: List<ActivityLog>,
    prs: List<PRRecord>,
    trends: Map<String, ExerciseTrend>,
): List<ExerciseRow> {
    val bests = currentBests(prs).associateBy { it.key }
    val agg = LinkedHashMap<String, RowAgg>()
    // Oldest first so the LAST spelling seen wins the display name.
    workouts
        .sortedWith(compareBy<ActivityLog>({ it.date }, { it.createdAt }))
        .forEach { log ->
            logExercises(log).forEach exercise@{ ex ->
                if (norm(ex.name).isEmpty()) return@exercise
                val mode = loggedMode(ex)
                val row = agg.getOrPut(trendKey(ex.name, mode)) { RowAgg(ex.name, mode) }
                row.displayName = ex.name
                if (ex.timed) row.timed = true
                row.dates.add(log.date)
            }
        }
    return agg.map { (key, a) ->
        val exercise = key.substringBefore('|')
        val headline = if (a.mode == LoadMode.BODYWEIGHT) PRKind.MAX_REPS else PRKind.MAX_WEIGHT
        ExerciseRow(
            key = key,
            exercise = exercise,
            displayName = a.displayName,
            mode = a.mode,
            timed = a.timed,
            sessions = a.dates.size,
            lastDate = a.dates.lastOrNull().orEmpty(),
            best = bests["$exercise|${a.mode.wire}|${headline.wire}"]?.let { fmtPRValue(it) },
            trend = trends[key],
        )
    }.sortedWith(compareByDescending<ExerciseRow> { it.lastDate }.thenBy { it.displayName })
}

/** Everything a session row needs, worked out once per log rather than per frame. */
private data class SessionSummary(
    val log: ActivityLog,
    val exercises: Int,
    val sets: Int,
    /** Lower-cased exercise names, for search. */
    val names: String,
    /** Same date, same workout, same sets as another row: the finish race saved it twice. */
    val duplicate: Boolean,
)

private fun summarise(workouts: List<ActivityLog>): List<SessionSummary> {
    val sig = HashMap<String, Int>()
    val prepared = workouts.map { log ->
        val ex = logExercises(log)
        val signature = log.date + "|" + log.workoutName + "|" + ex.joinToString(";") { e ->
            e.name + ":" + e.sets.joinToString(",") { "${it.reps}x${it.weight}" }
        }
        sig[signature] = (sig[signature] ?: 0) + 1
        Triple(log, ex, signature)
    }
    return prepared.map { (log, ex, signature) ->
        SessionSummary(
            log = log,
            exercises = ex.size,
            sets = ex.sumOf { e -> e.sets.count { it.completed } },
            names = ex.joinToString(" ") { it.name.lowercase() },
            duplicate = (sig[signature] ?: 0) > 1,
        )
    }
}

private sealed interface Route {
    data class Session(val id: String) : Route
    data class Exercise(val key: String, val date: String?) : Route
}

// ─── The screen ───────────────────────────────────────────────────────────

@Composable
fun ProgressScreen(
    repo: WorkoutRepository,
    /** A trendKey to open straight away, from a core-lift tile on Home. */
    openExercise: String? = null,
    onOpened: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val logs by remember { repo.logs() }.collectAsState(initial = emptyList())
    val prs by remember { repo.prs() }.collectAsState(initial = emptyList())
    val trends by remember { repo.trends() }.collectAsState(initial = emptyMap())

    val workouts = remember(logs) {
        logs.filter { it.activityType == "Workout" && it.date.isNotEmpty() }
            .sortedWith(compareByDescending<ActivityLog> { it.date }.thenByDescending { it.createdAt })
    }
    val summaries = remember(workouts) { summarise(workouts) }
    val rows = remember(workouts, prs, trends) { buildRows(workouts, prs, trends) }

    var stack by remember { mutableStateOf(listOf<Route>()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<ActivityLog?>(null) }

    fun push(r: Route) {
        stack = stack + r
    }
    fun pop() {
        stack = stack.dropLast(1)
    }

    LaunchedEffect(openExercise) {
        if (openExercise != null) {
            stack = listOf(Route.Exercise(openExercise, null))
            onOpened()
        }
    }

    val context = com.hustlecorex.workout.platform.LocalContext.current
    remember { com.hustlecorex.workout.data.BodyStore.load(context); 0 }
    val weights by com.hustlecorex.workout.data.BodyStore.weights.collectAsState()
    val program by remember { repo.program() }.collectAsState(initial = null)

    Box(Modifier.fillMaxSize().background(Hcx.PageBrush).statusBarsPadding()) {
    when (val top = stack.lastOrNull()) {
        is Route.Session -> {
            BackHandler { pop() }
            val log = workouts.firstOrNull { it.id == top.id }
            if (log == null) {
                // Deleted from under the screen. Step back rather than show a ghost,
                // but only once the history has loaded.
                LaunchedEffect(top, workouts.isNotEmpty()) { if (workouts.isNotEmpty()) pop() }
            } else {
                SessionDetail(
                    log = log,
                    prs = prs,
                    duplicate = summaries.firstOrNull { it.log.id == log.id }?.duplicate == true,
                    onBack = { pop() },
                    onDelete = { confirmDelete = log },
                    onOpenExercise = { key -> push(Route.Exercise(key, log.date)) },
                )
            }
        }
        is Route.Exercise -> {
            BackHandler { pop() }
            val row = rows.firstOrNull { it.key == top.key }
            if (row == null) {
                // Rows are empty for a frame while the history loads; a deep link
                // from Home must not be popped in that frame.
                LaunchedEffect(top, rows.isNotEmpty()) { if (rows.isNotEmpty()) pop() }
            } else {
                ExerciseDetail(
                    row = row,
                    workouts = workouts,
                    prs = prs,
                    focusDate = top.date,
                    onBack = { pop() },
                    onOpenSession = { id -> push(Route.Session(id)) },
                )
            }
        }
        null -> Column(Modifier.fillMaxSize()) {
            ScreenHeader(
                "Progress",
                subtitle = if (workouts.isEmpty()) null else workouts.size.toString() + " sessions",
            )
            Column(Modifier.padding(horizontal = 12.dp)) {
                TabSwitch(listOf("Sessions", "Exercises", "Body", "Runs"), tab) { tab = it }
                Spacer(Modifier.height(8.dp))
                if (tab == 0 || tab == 1) {
                    SearchField(
                        value = query,
                        placeholder = if (tab == 0) "Search sessions or exercises" else "Search exercises",
                    ) { query = it }
                    Spacer(Modifier.height(6.dp))
                }
            }
            if (tab == 2) {
                BodyTab(workouts = workouts, weights = weights, program = program)
            } else if (tab == 3) {
                RunsTab(repo = repo)
            } else if (workouts.isEmpty()) {
                Panel(Modifier.padding(12.dp)) {
                    EmptyState(
                        "No history yet",
                        "Finish one workout and this fills in.",
                    )
                }
            } else if (tab == 0) {
                SessionsTab(
                    summaries = summaries,
                    query = query,
                    onOpen = { push(Route.Session(it)) },
                )
            } else {
                ExercisesTab(
                    rows = rows,
                    query = query,
                    onOpen = { push(Route.Exercise(it, null)) },
                )
            }
        }
    }

    }

    // Deleting a session rewrites every record and trend, so never on one tap.
    confirmDelete?.let { log ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Hcx.Surface,
            title = { Text("Delete this session?", color = Hcx.Foreground) },
            text = {
                Text(
                    log.workoutName + ", " + longDate(log.date) + ". It comes out of your records, " +
                        "your trends and the dashboard.",
                    color = Hcx.Muted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = log.id
                    confirmDelete = null
                    scope.launch { repo.deleteLog(id) }
                }) { Text("Delete", color = Hcx.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Keep", color = Hcx.Muted) }
            },
        )
    }
}

// ─── Sessions tab ─────────────────────────────────────────────────────────

@Composable
private fun SessionsTab(
    summaries: List<SessionSummary>,
    query: String,
    onOpen: (String) -> Unit,
) {
    val q = query.trim().lowercase()
    val today = todayISO()
    val shown = remember(summaries, q) {
        if (q.isEmpty()) summaries
        else summaries.filter {
            it.log.workoutName.lowercase().contains(q) ||
                it.names.contains(q) ||
                longDate(it.log.date).lowercase().contains(q)
        }
    }
    val trainedDays = remember(summaries) { summaries.map { it.log.date }.toSet() }
    // Newest log per date, for the calendar: a tap on a trained day opens it.
    val byDate = remember(summaries) {
        summaries.groupBy { it.log.date }.mapValues { (_, v) -> v.first().log.id }
    }
    val last7 = remember(today) { lastNDates(7).toSet() }
    val last28 = remember(today) { lastNDates(28) }
    val last28Set = remember(last28) { last28.toSet() }
    val groups = remember(shown, last7, last28Set) {
        listOf(
            "Last 7 days" to shown.filter { it.log.date in last7 },
            "8-28 days ago" to shown.filter { it.log.date in last28Set && it.log.date !in last7 },
            "Earlier" to shown.filter { it.log.date !in last28Set },
        ).filter { it.second.isNotEmpty() }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (q.isEmpty()) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val streak = streakDays(trainedDays)
                    StatTile(
                        "Streak",
                        if (streak == 1) "1 day" else "$streak days",
                        sub = if (streak == 0) "start one today" else "in a row",
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        "Last 7 days",
                        last7.count { it in trainedDays }.toString() + " / 7",
                        sub = "days trained",
                        accent = Hcx.Foreground,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        "Last 28",
                        last28.count { it in trainedDays }.toString() + " / 28",
                        sub = "days trained",
                        accent = Hcx.Foreground,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                Panel {
                    SectionHeader("Last 28 days", "Tap a day to open it")
                    Heatmap(dates = last28, trained = trainedDays) { date ->
                        byDate[date]?.let(onOpen)
                    }
                }
            }
        }

        if (groups.isEmpty()) {
            item { EmptyState("Nothing matches", "Try a shorter word.") }
        }
        groups.forEach { (title, list) ->
            item(key = "h-$title") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, color = Hcx.Foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        list.size.toString() + if (list.size == 1) " workout" else " workouts",
                        color = Hcx.Muted,
                        fontSize = 12.sp,
                    )
                }
            }
            items(list, key = { it.log.id }) { s -> SessionRow(s) { onOpen(s.log.id) } }
        }
    }
}

@Composable
private fun SessionRow(s: SessionSummary, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Hcx.Surface)
            .border(1.dp, Hcx.Border, RoundedCornerShape(14.dp))
            .clickable { onOpen() }
            .padding(start = 12.dp, top = 11.dp, bottom = 11.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Day block: the date is how a session is found, so it leads.
        Column(
            Modifier.width(44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val cal = calOf(s.log.date)
            Text(
                cal?.let { WEEKDAYS[it.get(Calendar.DAY_OF_WEEK) - 1].uppercase() } ?: "",
                color = Hcx.Muted,
                fontSize = 10.sp,
                letterSpacing = 0.6.sp,
            )
            Text(
                cal?.get(Calendar.DAY_OF_MONTH)?.toString() ?: "",
                color = Hcx.Foreground,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    s.log.workoutName,
                    color = Hcx.Foreground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (s.duplicate) {
                    Spacer(Modifier.width(6.dp))
                    Chip("saved twice", Hcx.Warning)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                shortDate(s.log.date) + "  ·  " + s.exercises + " exercises  ·  " + s.sets + " sets  ·  " +
                    s.log.duration + " min",
                color = Hcx.Muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Hcx.Muted,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun Heatmap(dates: List<String>, trained: Set<String>, onDay: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        dates.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { iso ->
                    val on = iso in trained
                    val day = calOf(iso)?.get(Calendar.DAY_OF_MONTH)?.toString() ?: ""
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (on) Hcx.Primary else Hcx.Background)
                            .border(1.dp, if (on) Color.Transparent else Hcx.Border, RoundedCornerShape(9.dp))
                            .clickable(enabled = on) { onDay(iso) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            day,
                            color = if (on) Color(0xFF0A0A0A) else Hcx.Muted.copy(alpha = 0.55f),
                            fontSize = 11.sp,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ─── Exercises tab ────────────────────────────────────────────────────────

@Composable
private fun ExercisesTab(rows: List<ExerciseRow>, query: String, onOpen: (String) -> Unit) {
    val q = query.trim()
    val filtered = remember(rows, q) {
        if (q.isEmpty()) rows
        else rows.filter { it.displayName.contains(q, ignoreCase = true) || it.exercise.contains(norm(q)) }
    }
    val picks = remember(rows) {
        CORE_STATS.mapNotNull { stat ->
            rows.filter { stat.match(it.displayName) }.maxByOrNull { it.lastDate }?.let { stat.label to it }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (q.isEmpty() && picks.isNotEmpty()) {
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    picks.forEach { (label, row) -> QuickPick(label, row) { onOpen(row.key) } }
                }
            }
        }
        item {
            Text(
                if (q.isEmpty()) "All exercises (" + rows.size + ")" else filtered.size.toString() + " found",
                color = Hcx.Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp, start = 2.dp),
            )
        }
        if (filtered.isEmpty()) {
            item { EmptyState("Nothing matches that", "Try a shorter word.") }
        }
        items(filtered, key = { it.key }) { row -> ExerciseListRow(row) { onOpen(row.key) } }
    }
}

@Composable
private fun QuickPick(label: String, row: ExerciseRow, onOpen: () -> Unit) {
    Column(
        Modifier
            .width(128.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Hcx.Surface)
            .border(1.dp, Hcx.Border, RoundedCornerShape(13.dp))
            .clickable { onOpen() }
            .padding(11.dp),
    ) {
        Text(label, color = Hcx.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(
            row.best ?: "-",
            color = modeColor(row.mode),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            row.sessions.toString() + if (row.sessions == 1) " session" else " sessions",
            color = Hcx.Muted,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun ExerciseListRow(row: ExerciseRow, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Hcx.Surface)
            .border(1.dp, Hcx.Border, RoundedCornerShape(14.dp))
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 3.dp, height = 34.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(modeColor(row.mode)),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                row.displayName,
                color = Hcx.Foreground,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                modeLabel(row.mode) + "  ·  " + row.sessions +
                    (if (row.sessions == 1) " session" else " sessions") + "  ·  " + shortDate(row.lastDate),
                color = Hcx.Muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val t = row.trend
        if (t != null && t.points.size >= 2) {
            Sparkline(
                points = t.points,
                modifier = Modifier.width(46.dp).height(22.dp),
                color = modeColor(row.mode),
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(horizontalAlignment = Alignment.End) {
            if (row.best != null) {
                Text(row.best, color = modeColor(row.mode), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            if (t != null) TrendChip(t.direction, t.deltaPct)
        }
    }
}

// ─── Session detail ───────────────────────────────────────────────────────

@Composable
private fun SessionDetail(
    log: ActivityLog,
    prs: List<PRRecord>,
    duplicate: Boolean,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    onOpenExercise: (String) -> Unit,
) {
    val exercises = remember(log) { logExercises(log) }
    val sets = remember(exercises) { exercises.sumOf { ex -> ex.sets.count { it.completed } } }
    val volume = remember(exercises) {
        exercises.filter { !it.timed && it.machine != true }.sumOf { ex -> ex.sets.filter { it.completed }.sumOf { it.weight * it.reps } }
    }
    val records = remember(prs, log.id) { prsForSession(prs, log.id) }

    Column(Modifier.fillMaxSize().background(Hcx.Background)) {
        DetailBar(
            title = log.workoutName,
            subtitle = longDate(log.date),
            onBack = onBack,
            trailing = {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).clickable { onDelete() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete session", tint = Hcx.Muted)
                }
            },
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (duplicate) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Hcx.Warning.copy(alpha = 0.10f))
                            .padding(12.dp),
                    ) {
                        Text(
                            "This workout is saved more than once. Delete the copies with the bin above.",
                            color = Hcx.Warning,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("Sets", sets.toString(), accent = Hcx.Foreground, modifier = Modifier.weight(1f))
                    StatTile("Time", log.duration.toString() + " min", accent = Hcx.Foreground, modifier = Modifier.weight(1f))
                    StatTile(
                        "Volume",
                        if (volume > 0) trimNumber(Math.round(volume).toDouble()) + " kg" else "-",
                        accent = Hcx.Primary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (records.isNotEmpty()) {
                item {
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = Hcx.Warning, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Records", color = Hcx.Foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(6.dp))
                        records.forEach { r ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    r.displayName + "  " + r.kind.label.lowercase(),
                                    color = Hcx.Muted,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(fmtPRValue(r), color = Hcx.Warning, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            items(exercises.size) { i ->
                val ex = exercises[i]
                ExerciseLogCard(ex) { onOpenExercise(trendKey(ex.name, loggedMode(ex))) }
            }
        }
    }
}

/**
 * Blocks logged as a single tick. Their `reps` is whatever the target's first
 * number was ("10-15 min" stored as 10), so printing it as reps is a lie.
 */
private val BLOCKS = setOf("skillwork", "quickwarmup", "warmup", "ringsevo", "flexibility")

private fun isBlock(name: String): Boolean = norm(name) in BLOCKS

@Composable
private fun ExerciseLogCard(ex: LoggedExercise, onOpen: () -> Unit) {
    val mode = loggedMode(ex)
    val done = ex.sets.filter { it.completed }
    if (isBlock(ex.name)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Hcx.Surface)
                .border(1.dp, Hcx.Border, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(ex.name, color = Hcx.Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(if (done.isNotEmpty()) "Done" else "-", color = Hcx.Success, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Hcx.Surface)
            .border(1.dp, Hcx.Border, RoundedCornerShape(14.dp))
            .clickable { onOpen() }
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(width = 3.dp, height = 16.dp).clip(RoundedCornerShape(99.dp)).background(modeColor(mode)),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                ex.name,
                color = Hcx.Foreground,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open exercise", tint = Hcx.Muted)
        }
        Spacer(Modifier.height(6.dp))
        done.forEachIndexed { i, s ->
            SetLine(i, s, ex.timed, ex.machine == true)
        }
    }
}

@Composable
private fun SetLine(index: Int, s: LoggedSet, timed: Boolean, machine: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            (index + 1).toString(),
            color = Hcx.Muted,
            fontSize = 12.sp,
            modifier = Modifier.width(22.dp),
        )
        Text(setText(s, timed, machine), color = Hcx.Foreground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        s.rpe?.let {
            Spacer(Modifier.width(8.dp))
            Text("RPE $it", color = Hcx.Muted, fontSize = 11.sp)
        }
        // v25: the band the set was done on.
        bandLabel(s.band)?.let {
            Spacer(Modifier.width(8.dp))
            Text(it.lowercase(), color = Hcx.Cyan, fontSize = 11.sp)
        }
    }
}

private fun setText(s: LoggedSet, timed: Boolean, machine: Boolean = false): String {
    if (timed) return ((s.secs?.takeIf { it > 0 } ?: s.reps).toString()) + " s"
    if (machine) return "#" + trimNumber(s.weight) + "  ×  " + s.reps
    return if (s.weight > 0) trimNumber(s.weight) + " kg  ×  " + s.reps else s.reps.toString() + " reps"
}

// ─── Exercise detail ──────────────────────────────────────────────────────

/** One day of one exercise in one mode. */
private data class DaySets(
    val date: String,
    val sessionId: String,
    val sessionName: String,
    val sets: List<LoggedSet>,
)

private fun daysFor(workouts: List<ActivityLog>, exercise: String, mode: LoadMode): List<DaySets> {
    val out = LinkedHashMap<String, DaySets>()
    // workouts arrive newest first. The first log seen for a date wins, so a
    // session saved twice on one day is read once, not with its sets doubled.
    workouts.forEach { log ->
        if (out.containsKey(log.date)) return@forEach
        val sets = logExercises(log)
            .filter { norm(it.name) == exercise && loggedMode(it) == mode }
            .flatMap { e -> e.sets.filter { it.completed } }
        if (sets.isNotEmpty()) out[log.date] = DaySets(log.date, log.id, log.workoutName, sets)
    }
    return out.values.sortedBy { it.date }
}

private enum class Metric(val label: String, val color: Color, val unit: String) {
    TOP("Top set", C_WEIGHT, "kg"),
    TOP_NUMBER("Top number", C_WEIGHT, "#"),
    E1RM("Est. 1RM", C_1RM, "kg"),
    VOLUME("Volume", C_VOLUME, "kg"),
    TOTAL_REPS("Total reps", C_REPS, ""),
    BEST_REPS("Best set", C_REPS, ""),
    LONGEST("Longest", C_REPS, "s"),
    TOTAL_TIME("Total", C_VOLUME, "s"),
}

private fun secsOf(s: LoggedSet): Int = s.secs?.takeIf { it > 0 } ?: s.reps

/** Null when the day has nothing this metric can honestly be read from. */
private fun metricValue(m: Metric, d: DaySets): Double? = when (m) {
    Metric.TOP, Metric.TOP_NUMBER -> d.sets.maxOf { it.weight }.takeIf { it > 0 }
    Metric.E1RM -> d.sets.mapNotNull { trustedE1rm(it.weight, it.reps) }.maxOrNull()
    Metric.VOLUME -> d.sets.sumOf { it.weight * it.reps }.takeIf { it > 0 }
    Metric.TOTAL_REPS -> d.sets.sumOf { it.reps }.toDouble()
    Metric.BEST_REPS -> d.sets.maxOf { it.reps }.toDouble()
    Metric.LONGEST -> d.sets.maxOf { secsOf(it) }.toDouble()
    Metric.TOTAL_TIME -> d.sets.sumOf { secsOf(it) }.toDouble()
}

private fun fmtMetric(m: Metric, v: Double): String {
    val n = if (v >= 100) Math.round(v).toString() else trimNumber(Math.round(v * 10) / 10.0)
    return when (m.unit) {
        "kg" -> "$n kg"
        "#" -> "#$n"
        "s" -> "$n s"
        else -> n
    }
}

@Composable
private fun ExerciseDetail(
    row: ExerciseRow,
    workouts: List<ActivityLog>,
    prs: List<PRRecord>,
    focusDate: String?,
    onBack: () -> Unit,
    onOpenSession: (String) -> Unit,
) {
    val days = remember(workouts, row.key) { daysFor(workouts, row.exercise, row.mode) }
    val bests = remember(prs, row.key) {
        currentBests(prs).filter { it.exercise == row.exercise && it.mode == row.mode }.associateBy { it.kind }
    }

    val metrics = remember(days, row.key) {
        when {
            row.timed -> listOf(Metric.LONGEST, Metric.TOTAL_TIME)
            // Stack numbers: the number and the reps on it. No kilos, so no 1RM or volume.
            row.mode == LoadMode.MACHINE -> listOf(Metric.TOP_NUMBER, Metric.BEST_REPS, Metric.TOTAL_REPS)
            row.mode == LoadMode.WEIGHTED -> buildList {
                add(Metric.TOP)
                // Only offered when at least two days have a set it can be read from.
                if (days.count { metricValue(Metric.E1RM, it) != null } >= 2) add(Metric.E1RM)
                add(Metric.VOLUME)
                add(Metric.TOTAL_REPS)
            }
            else -> listOf(Metric.BEST_REPS, Metric.TOTAL_REPS)
        }
    }
    var metricIndex by remember(row.key) { mutableIntStateOf(0) }
    val metric = metrics.getOrElse(metricIndex) { metrics.first() }

    // The plotted days for this metric, oldest first, with their index back
    // into `days` so a selection maps to the right sets.
    val plotted = remember(days, metric) {
        days.mapIndexedNotNull { i, d -> metricValue(metric, d)?.let { v -> i to v } }
    }
    var selectedDay by remember(row.key) {
        mutableIntStateOf(
            focusDate?.let { f -> days.indexOfFirst { it.date == f }.takeIf { it >= 0 } } ?: days.lastIndex,
        )
    }
    val selectedPoint = plotted.indexOfFirst { it.first == selectedDay }.takeIf { it >= 0 }
    val listState = rememberLazyListState()

    Column(Modifier.fillMaxSize().background(Hcx.Background)) {
        DetailBar(
            title = row.displayName,
            subtitle = modeLabel(row.mode) + "  ·  " + row.sessions + if (row.sessions == 1) " session" else " sessions",
            onBack = onBack,
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ── Headline records ─────────────────────────────────────────
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val loaded = row.mode != LoadMode.BODYWEIGHT
                    val headline = if (loaded) bests[PRKind.MAX_WEIGHT] else bests[PRKind.MAX_REPS]
                    StatTile(
                        when (row.mode) {
                            LoadMode.WEIGHTED -> "Heaviest"
                            LoadMode.MACHINE -> "Top number"
                            LoadMode.BODYWEIGHT -> "Most reps"
                        },
                        headline?.let { fmtPRValue(it) } ?: "-",
                        sub = headline?.let { prContext(it) },
                        accent = modeColor(row.mode),
                        modifier = Modifier.weight(1f),
                    )
                    val second = if (loaded) bests[PRKind.MAX_REPS] else bests[PRKind.SESSION_VOLUME]
                    StatTile(
                        if (loaded) "Most reps" else "Best session",
                        second?.let { fmtPRValue(it) } ?: "-",
                        sub = second?.let { prContext(it) },
                        accent = Hcx.Foreground,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // ── The chart ───────────────────────────────────────────────
            item {
                Panel {
                    if (metrics.size > 1) {
                        TabSwitch(metrics.map { it.label }, metrics.indexOf(metric)) { metricIndex = it }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (plotted.isEmpty()) {
                        EmptyState("Nothing to plot", "No session has a number this chart can read.")
                    } else {
                        InteractiveLineChart(
                            points = plotted.map { (i, v) -> ChartPoint(shortDate(days[i].date), v) },
                            selected = selectedPoint,
                            onSelect = { p -> selectedDay = plotted[p].first },
                            color = metric.color,
                            format = { fmtMetric(metric, it) },
                        )
                        if (plotted.size < 2) {
                            Text(
                                "One session so far. The line starts at two.",
                                color = Hcx.Muted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }

            // ── The selected day ────────────────────────────────────────
            days.getOrNull(selectedDay)?.let { d ->
                item(key = "day") {
                    Panel(accent = metric.color.copy(alpha = 0.45f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(longDate(d.date), color = Hcx.Foreground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(d.sessionName, color = Hcx.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Box(
                                Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, Hcx.Border, RoundedCornerShape(10.dp))
                                    .clickable { onOpenSession(d.sessionId) }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Session", color = Hcx.Foreground, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        d.sets.forEachIndexed { i, s -> SetLine(i, s, row.timed) }
                        metricValue(metric, d)?.let { v ->
                            Spacer(Modifier.height(6.dp))
                            Text(
                                metric.label + ": " + fmtMetric(metric, v),
                                color = metric.color,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // ── Every session, newest first ─────────────────────────────
            item {
                Text(
                    "History",
                    color = Hcx.Foreground,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                )
            }
            val newestFirst = days.indices.reversed().toList()
            items(newestFirst, key = { "d-" + days[it].date }) { i ->
                val d = days[i]
                val on = i == selectedDay
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) metric.color.copy(alpha = 0.10f) else Hcx.Surface)
                        .border(1.dp, if (on) metric.color.copy(alpha = 0.5f) else Hcx.Border, RoundedCornerShape(12.dp))
                        .clickable { selectedDay = i }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        shortDate(d.date),
                        color = Hcx.Foreground,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(58.dp),
                    )
                    Text(
                        d.sets.joinToString("   ") { s ->
                            if (row.timed) secsOf(s).toString() + "s"
                            else if (s.weight > 0) trimNumber(s.weight) + "×" + s.reps
                            else s.reps.toString()
                        },
                        color = if (on) Hcx.Foreground else Hcx.Muted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

// ─── Shared pieces ────────────────────────────────────────────────────────

@Composable
private fun DetailBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Hcx.Surface)
            .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).clickable { onBack() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = Hcx.Foreground,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = Hcx.Foreground,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(subtitle, color = Hcx.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) trailing()
    }
}

/** Equal-width tabs across the whole row. */
@Composable
private fun TabSwitch(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Hcx.Surface)
            .border(1.dp, Hcx.Border, RoundedCornerShape(12.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) Hcx.Primary else Color.Transparent)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (on) Color(0xFF0A0A0A) else Hcx.Muted,
                    fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SearchField(value: String, placeholder: String, onChange: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Hcx.Surface)
            .border(1.dp, if (value.isEmpty()) Hcx.Border else Hcx.Primary.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = Hcx.Muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(9.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, color = Hcx.Muted, fontSize = 14.sp)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = Hcx.Foreground, fontSize = 14.sp),
                cursorBrush = SolidColor(Hcx.Primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(Modifier.size(44.dp).clickable { onChange("") }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = Hcx.Muted, modifier = Modifier.size(17.dp))
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

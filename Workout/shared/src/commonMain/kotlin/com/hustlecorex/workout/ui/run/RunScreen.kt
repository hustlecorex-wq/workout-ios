package com.hustlecorex.workout.ui.run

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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.data.WorkoutRepository
import com.hustlecorex.workout.data.db.RunEntity
import com.hustlecorex.workout.domain.cleanKmText
import com.hustlecorex.workout.domain.cleanWholeText
import com.hustlecorex.workout.domain.eid
import com.hustlecorex.workout.domain.formatLongClock
import com.hustlecorex.workout.domain.isoOf
import com.hustlecorex.workout.domain.parseKm
import com.hustlecorex.workout.domain.parseWhole
import com.hustlecorex.workout.domain.runDurationSec
import com.hustlecorex.workout.domain.runInputValid
import com.hustlecorex.workout.domain.todayISO
import com.hustlecorex.workout.domain.weekStart
import com.hustlecorex.workout.domain.wholeToText
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.NumberMedium
import com.hustlecorex.workout.ui.components.ChartPoint
import com.hustlecorex.workout.ui.components.Chip
import com.hustlecorex.workout.ui.components.EmptyState
import com.hustlecorex.workout.ui.components.GhostButton
import com.hustlecorex.workout.ui.components.InteractiveLineChart
import com.hustlecorex.workout.ui.components.Panel
import com.hustlecorex.workout.ui.components.PrimaryButton
import com.hustlecorex.workout.ui.components.SectionHeader
import com.hustlecorex.workout.ui.components.Segmented
import com.hustlecorex.workout.ui.components.StatTile
import com.hustlecorex.workout.ui.components.Well
import com.hustlecorex.workout.ui.components.trimNumber
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.hustlecorex.workout.platform.Calendar
import kotlin.math.max
import kotlin.math.roundToInt
import com.hustlecorex.workout.platform.System
import com.hustlecorex.workout.platform.Math

/**
 * RUNNING.
 *
 * ONE RULE RUNS THROUGH THE WHOLE FILE: PACE IS NEVER TYPED AND NEVER STORED.
 * It is durationSec / distanceKm, computed at render time, everywhere, every
 * time. RunEntity has no pace column and must never grow one. A stored pace
 * has exactly one job - to disagree with the two numbers it came from the
 * moment either of them is edited, at which point nothing can say which of the
 * three is the lie.
 *
 * The distance records fall out of the same rule. There is no "5k PB" row
 * anywhere. A 5k record is the best pace held over 5km by any run that went at
 * least that far, so a 7km run at 4:30/km beats a 5.1km run at 4:50/km on that
 * line, which is the honest answer and the one a stored PB table gets wrong.
 */

private val TAP = 44.dp
private const val HALF_KM = 21.0975

private val LINE_BLUE = Color(0xFF3B9EFF)

private enum class RunKind(val wire: String, val label: String, val color: Color) {
    EASY("easy", "Easy", Color(0xFF34D399)),
    FAST("fast", "1 km fast", Hcx.Amber),
    TEMPO("tempo", "Tempo", Hcx.Primary),
    INTERVALS("intervals", "Intervals", Color(0xFFF43F5E)),
    LONG("long", "Long", LINE_BLUE),
    RACE("race", "Race", Color(0xFFA855F7));

    companion object {
        val ALL: List<RunKind> = entries.toList()
        fun from(s: String?): RunKind = ALL.firstOrNull { it.wire == s } ?: EASY
    }
}

// ─── Derived numbers ──────────────────────────────────────────────────────

/** Seconds per kilometre, or null when either half is missing. Never stored. */
private fun paceSecPerKm(distanceKm: Double, durationSec: Int): Double? =
    if (distanceKm <= 0.0 || durationSec <= 0) null else durationSec / distanceKm

private fun formatPace(secPerKm: Double?): String {
    if (secPerKm == null || secPerKm <= 0.0 || secPerKm.isNaN() || secPerKm.isInfinite()) return "-"
    val t = secPerKm.roundToInt()
    return "" + (t / 60) + ":" + (t % 60).toString().padStart(2, '0')
}

private fun round1(v: Double): Double = (v * 10).roundToInt() / 10.0

private val MONTHS = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)
private val WEEKDAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

/**
 * ISO date to epoch ms at LOCAL MIDDAY, not local midnight.
 *
 * Local midnight does not exist on a spring-forward day in some zones and
 * Calendar silently rolls it to 01:00, which can drop a run into the wrong
 * week bucket with nothing to show for it. Midday is never ambiguous.
 */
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
    // add() rather than arithmetic on ms, so a DST boundary does not land the
    // result on the previous day at 23:00.
    c.add(Calendar.DAY_OF_MONTH, days)
    return isoOf(c.timeInMillis)
}

private fun dateLabel(iso: String, weekday: Boolean = false): String {
    val ms = isoToMillis(iso) ?: return iso
    val c = Calendar.getInstance()
    c.timeInMillis = ms
    val day = c.get(Calendar.DAY_OF_MONTH)
    val mon = MONTHS[c.get(Calendar.MONTH)]
    val head = if (weekday) WEEKDAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + " " else ""
    return head + day + " " + mon
}

private data class WeekBucket(val startIso: String, val km: Double)

/**
 * The last `weeks` Monday-starting buckets, oldest first, with the week you
 * are standing in last. Keyed on the week-start ISO STRING rather than raw
 * millis: two Mondays either side of a DST change are not the same number of
 * milliseconds apart, and a millis key would silently open a second bucket for
 * the same week.
 */
private fun weeklyBuckets(runs: List<RunEntity>, weeks: Int, nowMs: Long): List<WeekBucket> {
    val c = Calendar.getInstance()
    c.timeInMillis = weekStart(nowMs)
    val starts = ArrayList<String>(weeks)
    repeat(weeks) {
        starts.add(isoOf(c.timeInMillis))
        c.add(Calendar.DAY_OF_MONTH, -7)
    }
    starts.reverse()

    val totals = HashMap<String, Double>()
    runs.forEach { r ->
        val ms = isoToMillis(r.date) ?: return@forEach
        val key = isoOf(weekStart(ms))
        totals[key] = (totals[key] ?: 0.0) + r.distanceKm
    }
    return starts.map { WeekBucket(it, totals[it] ?: 0.0) }
}

private data class DistanceRecord(
    val timeSec: Int,
    val paceSecPerKm: Double,
    val fromKm: Double,
    val date: String,
)

/**
 * The best pace held over `km` by any run that went at least that far,
 * projected back onto exactly `km`.
 *
 * Derived on every read, never stored. Deleting or editing a run therefore
 * moves the record on the next frame, which is the behaviour the delete
 * confirmation warns about.
 */
private fun bestOver(runs: List<RunEntity>, km: Double): DistanceRecord? {
    val best = runs
        .filter { it.distanceKm >= km - 0.0001 && it.durationSec > 0 && it.distanceKm > 0.0 }
        .minByOrNull { it.durationSec / it.distanceKm }
        ?: return null
    val pace = best.durationSec / best.distanceKm
    return DistanceRecord(
        timeSec = (pace * km).roundToInt(),
        paceSecPerKm = pace,
        fromKm = best.distanceKm,
        date = best.date,
    )
}

/** The longest run is its own record: the real time it took, not a projection. */
private fun longestRecord(runs: List<RunEntity>): DistanceRecord? {
    val r = runs.filter { it.distanceKm > 0.0 && it.durationSec > 0 }
        .maxByOrNull { it.distanceKm } ?: return null
    return DistanceRecord(
        timeSec = r.durationSec,
        paceSecPerKm = r.durationSec / r.distanceKm,
        fromKm = r.distanceKm,
        date = r.date,
    )
}

// ─── The screen ───────────────────────────────────────────────────────────

private val RANGES = listOf(8, 12, 26, 52)

/** The Runs tab on Progress. Its own header is Progress's. */
@Composable
fun RunsTab(repo: WorkoutRepository) {
    val scope = rememberCoroutineScope()
    val runs by repo.runs().collectAsState(initial = emptyList())

    var rangeIndex by remember { mutableIntStateOf(0) }
    var filterIndex by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<RunEntity?>(null) }
    var sheetOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<RunEntity?>(null) }

    val totalKm = runs.sumOf { it.distanceKm }
    val totalSec = runs.sumOf { it.durationSec }

    val nowMs = System.currentTimeMillis()
    val thisWeekIso = isoOf(weekStart(nowMs))
    val thisWeekRuns = runs.filter { r ->
        isoToMillis(r.date)?.let { isoOf(weekStart(it)) } == thisWeekIso
    }

    val rolling = weeklyBuckets(runs, 4, nowMs)
    val rollingKm = rolling.sumOf { it.km }

    val longest = runs.maxByOrNull { it.distanceKm }

    val filterKind = if (filterIndex == 0) null else RunKind.ALL[filterIndex - 1]
    val filtered = if (filterKind == null) runs else runs.filter { RunKind.from(it.kind) == filterKind }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            // weight, not fillMaxSize: an unweighted child in a Column is
            // handed the FULL parent height, not what is left after the
            // header, and the last rows then sit below the bottom bar.
            modifier = Modifier.weight(1f).fillMaxWidth(),
            // Bottom padding clears the floating tab bar.
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                PrimaryButton(
                    "Log a run",
                    onClick = { editing = null; sheetOpen = true },
                    tall = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    trimNumber(round1(totalKm)) + " km over " + runs.size + " runs",
                    color = Hcx.Muted,
                    fontSize = 12.sp,
                )
            }

            // ── The four figures ─────────────────────────────────────────
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(
                            label = "This week",
                            value = trimNumber(round1(thisWeekRuns.sumOf { it.distanceKm })) + " km",
                            sub = thisWeekRuns.size.toString() + " runs so far",
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = "4 week rolling",
                            value = trimNumber(round1(rollingKm)) + " km",
                            sub = trimNumber(round1(rollingKm / 4.0)) + " km a week",
                            accent = LINE_BLUE,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(
                            label = "Longest run",
                            value = if (longest == null) "-" else trimNumber(longest.distanceKm) + " km",
                            sub = if (longest == null) "Nothing logged" else dateLabel(longest.date),
                            accent = Hcx.Success,
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = "Average pace",
                            value = formatPace(paceSecPerKm(totalKm, totalSec)),
                            sub = "min /km, all time",
                            accent = Hcx.Warning,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // ── Weekly mileage ───────────────────────────────────────────
            item {
                Panel {
                    SectionHeader("Weekly mileage", "Kilometres per week, oldest on the left")
                    Segmented(
                        options = RANGES.map { it.toString() + "w" },
                        selectedIndex = rangeIndex,
                        onSelect = { rangeIndex = it },
                    )
                    Spacer(Modifier.height(12.dp))
                    WeeklyBars(weeklyBuckets(runs, RANGES[rangeIndex], nowMs))
                }
            }

            // ── Distance records ─────────────────────────────────────────
            item {
                Panel {
                    SectionHeader(
                        "Distance records",
                        "The best pace you have held over each distance, derived from the log",
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RecordCard("1 km", bestOver(runs, 1.0), "No run has reached 1 km yet")
                        RecordCard("5 km", bestOver(runs, 5.0), "No run has reached 5 km yet")
                        RecordCard("10 km", bestOver(runs, 10.0), "No run has reached 10 km yet")
                        RecordCard("Half", bestOver(runs, HALF_KM), "No run has reached 21.1 km yet")
                        RecordCard("Longest", longestRecord(runs), "Nothing logged yet", isLongest = true)
                    }
                }
            }

            // ── The log ──────────────────────────────────────────────────
            item {
                SectionHeader("The log", filtered.size.toString() + " runs shown")
            }
            item {
                val counts = RunKind.ALL.map { k -> runs.count { RunKind.from(it.kind) == k } }
                Segmented(
                    options = listOf("All " + runs.size) +
                        RunKind.ALL.mapIndexed { i, k -> k.label + " " + counts[i] },
                    selectedIndex = filterIndex,
                    onSelect = { filterIndex = it },
                )
            }

            item { TrendPanel(filtered, filterKind?.label ?: "") }

            if (filtered.isEmpty()) {
                item {
                    EmptyState(
                        title = if (runs.isEmpty()) "No runs logged" else "Nothing of that type",
                        body = if (runs.isEmpty()) {
                            "Log one and the records and the weekly chart fill themselves in."
                        } else {
                            "Switch the filter back to All to see the rest."
                        },
                    )
                }
            } else {
                items(filtered, key = { it.id }) { run ->
                    RunRow(
                        run = run,
                        onEdit = { editing = run; sheetOpen = true },
                        onDelete = { confirmDelete = run },
                    )
                }
            }
        }
    }

    if (sheetOpen) {
        RunSheet(
            initial = editing,
            presetKind = null,
            presetKm = 0.0,
            presetDurationSec = 0,
            presetDate = null,
            onDismiss = { sheetOpen = false; editing = null },
            onSave = { row ->
                scope.launch { repo.saveRun(row) }
                sheetOpen = false
                editing = null
            },
        )
    }

    confirmDelete?.let { run ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Hcx.Surface,
            title = { Text("Delete this run?", color = Hcx.Foreground) },
            text = {
                Text(
                    trimNumber(run.distanceKm) + " km on " + dateLabel(run.date) +
                        ". Your distance records are worked out from the log, so deleting " +
                        "this can change them.",
                    color = Hcx.Muted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = run.id
                    confirmDelete = null
                    scope.launch { repo.deleteRun(id) }
                }) { Text("Delete", color = Hcx.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Keep it", color = Hcx.Muted) }
            },
        )
    }
}

// ─── Weekly bar chart ─────────────────────────────────────────────────────

/**
 * Drawn by hand. There is no chart library in this project and adding one for
 * a stack of rectangles is not worth the method count.
 *
 * THE LAST BAR IS FADED because the week it represents has not finished. A
 * full-strength final bar reads as a collapse in mileage every Monday morning,
 * and the caption says so in words because colour alone is not an explanation.
 */
@Composable
private fun WeeklyBars(buckets: List<WeekBucket>) {
    val maxKm = buckets.maxOfOrNull { it.km } ?: 0.0
    val scale = if (maxKm <= 0.0) 1.0 else maxKm

    Row(Modifier.fillMaxWidth()) {
        Column(
            Modifier.width(36.dp).height(132.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            Text(trimNumber(round1(scale)), color = Hcx.Muted, fontSize = 9.sp)
            Text(trimNumber(round1(scale / 2)), color = Hcx.Muted, fontSize = 9.sp)
            Text("0", color = Hcx.Muted, fontSize = 9.sp)
        }
        Spacer(Modifier.width(6.dp))
        Canvas(Modifier.weight(1f).height(132.dp)) {
            val n = buckets.size
            if (n == 0) return@Canvas

            drawLine(
                color = Hcx.Border,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1f,
            )
            drawLine(
                color = Hcx.Border,
                start = Offset(0f, size.height - 1f),
                end = Offset(size.width, size.height - 1f),
                strokeWidth = 1f,
            )

            val slot = size.width / n
            val gap = if (n > 26) 1.5f else 3f
            val barW = max(1.5f, slot - gap)
            buckets.forEachIndexed { i, b ->
                if (b.km <= 0.0) return@forEachIndexed
                val h = max(2f, (b.km / scale).toFloat() * size.height)
                val last = i == n - 1
                drawRect(
                    // The week in progress is the only faded bar on the chart.
                    color = if (last) Hcx.Primary.copy(alpha = 0.34f) else Hcx.Primary,
                    topLeft = Offset(i * slot, size.height - h),
                    size = Size(barW, h),
                )
            }
        }
    }

    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            buckets.firstOrNull()?.let { "wk of " + dateLabel(it.startIso) } ?: "",
            color = Hcx.Muted,
            fontSize = 10.sp,
            modifier = Modifier.weight(1f),
        )
        Text(
            buckets.lastOrNull()?.let { "wk of " + dateLabel(it.startIso) } ?: "",
            color = Hcx.Muted,
            fontSize = 10.sp,
        )
    }
    Spacer(Modifier.height(6.dp))
    Text(
        "The last bar is the week you are in. It is faded because it is still filling.",
        color = Hcx.Muted,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    )
}

// ─── A record card ────────────────────────────────────────────────────────

@Composable
private fun RecordCard(
    label: String,
    record: DistanceRecord?,
    emptyText: String,
    isLongest: Boolean = false,
) {
    Well {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = Hcx.Foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                if (record == null) {
                    Text(emptyText, color = Hcx.Muted, fontSize = 12.sp, lineHeight = 16.sp)
                } else {
                    Text(
                        formatPace(record.paceSecPerKm) + " /km  ·  " +
                            (if (isLongest) "on " else "from a " + trimNumber(record.fromKm) + " km run, ") +
                            dateLabel(record.date),
                        color = Hcx.Muted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
            }
            if (record != null) {
                Spacer(Modifier.width(10.dp))
                Text(formatLongClock(record.timeSec), color = Hcx.Primary, style = NumberMedium)
            }
        }
    }
}

// ─── A log row ────────────────────────────────────────────────────────────

@Composable
private fun RunRow(run: RunEntity, onEdit: () -> Unit, onDelete: () -> Unit) {
    val kind = RunKind.from(run.kind)
    val pace = paceSecPerKm(run.distanceKm, run.durationSec)

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Chip(kind.label, kind.color, filled = true)
                    Spacer(Modifier.width(8.dp))
                    Text(dateLabel(run.date, weekday = true), color = Hcx.Muted, fontSize = 12.sp)
                }
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        trimNumber(run.distanceKm),
                        color = Hcx.Foreground,
                        style = NumberMedium,
                    )
                    Spacer(Modifier.width(3.dp))
                    Text("km", color = Hcx.Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 3.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        formatLongClock(run.durationSec),
                        color = Hcx.Muted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(formatPace(pace), color = Hcx.Primary, style = NumberMedium)
                Text("min /km", color = Hcx.Muted, fontSize = 10.sp)
            }
        }

        val meta = buildList {
            run.rpe?.let { add("RPE " + it) }
            run.avgHr?.let { add(it.toString() + " bpm") }
            run.elevationM?.let { if (it != 0) add(it.toString() + " m up") }
            run.route?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        if (meta.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                meta.forEach { Chip(it, Hcx.Muted) }
            }
        }

        run.notes?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(7.dp))
            Text(it, color = Hcx.Muted, fontSize = 12.sp, lineHeight = 16.sp)
        }

        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconAction(Icons.Filled.Edit, "Edit this run", Hcx.Foreground, onEdit)
            IconAction(Icons.Filled.Delete, "Delete this run", Hcx.Danger, onDelete)
        }
    }
}

/** 44dp square, because everything tappable in this app is at least 44dp. */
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

// ─── The trend ────────────────────────────────────────────────────────────

/**
 * Whether the runs are getting better, on one line. Pace is the honest
 * yardstick across runs of different lengths, and distance is the one for
 * building up. It follows the type filter above it, so "1 km fast" can be read
 * on its own instead of being averaged into the easy runs.
 *
 * A pace line that goes DOWN is progress: the numbers are seconds per km.
 */
@Composable
private fun TrendPanel(runs: List<RunEntity>, scopeLabel: String) {
    var metric by remember { mutableIntStateOf(0) }
    var sel by remember { mutableStateOf<Int?>(null) }
    val ordered = remember(runs) {
        runs.filter { it.distanceKm > 0.0 && it.durationSec > 0 }
            .sortedWith(compareBy({ it.date }, { it.createdAt }))
    }
    LaunchedEffect(ordered.size, metric) { sel = null }

    Panel {
        SectionHeader(
            "Progress",
            if (metric == 0) "Pace per run. Lower is faster." else "Distance per run. Higher is further.",
        )
        Segmented(
            options = listOf("Pace", "Distance"),
            selectedIndex = metric,
            onSelect = { metric = it },
        )
        Spacer(Modifier.height(10.dp))
        if (ordered.size < 2) {
            Text(
                "Log two" + (if (scopeLabel.isEmpty()) "" else " " + scopeLabel.lowercase()) +
                    " runs and the line draws itself.",
                color = Hcx.Muted,
                fontSize = 12.sp,
            )
        } else {
            val points = ordered.map { r ->
                ChartPoint(
                    dateLabel(r.date),
                    if (metric == 0) r.durationSec / r.distanceKm else r.distanceKm,
                )
            }
            InteractiveLineChart(
                points = points,
                selected = sel,
                onSelect = { sel = it },
                color = if (metric == 0) Hcx.Primary else LINE_BLUE,
                format = { if (metric == 0) formatPace(it) else trimNumber(round1(it)) },
                height = 190.dp,
            )
            Spacer(Modifier.height(8.dp))
            val r = ordered[sel ?: ordered.lastIndex]
            Text(
                dateLabel(r.date, weekday = true) + ": " + trimNumber(r.distanceKm) + " km in " +
                    formatLongClock(r.durationSec) + ", " +
                    formatPace(paceSecPerKm(r.distanceKm, r.durationSec)) + " /km",
                color = Hcx.Foreground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            val first = ordered.first()
            val last = ordered.last()
            val change = if (metric == 0) {
                val a = first.durationSec / first.distanceKm
                val b = last.durationSec / last.distanceKm
                val d = (b - a).roundToInt()
                if (d == 0) "Same pace as your first run"
                else Math.abs(d).toString() + " s /km " + (if (d < 0) "faster" else "slower") +
                    " than your first run (" + formatPace(a) + " to " + formatPace(b) + ")"
            } else {
                val d = Math.round((last.distanceKm - first.distanceKm) * 100.0) / 100.0
                if (d == 0.0) "Same distance as your first run"
                else trimNumber(Math.abs(d)) + " km " + (if (d > 0) "further" else "shorter") +
                    " than your first run"
            }
            Spacer(Modifier.height(3.dp))
            Text(change, color = Hcx.Muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

// ─── The log and edit sheet ───────────────────────────────────────────────

/**
 * EVERY NUMBER IS TYPED STRAIGHT INTO ITS OWN BOX.
 *
 * Distance goes in as read off the display, 1.78 or 1,78. Time goes in as
 * minutes and seconds, with an hours box for the long ones. No stepper, no
 * dialog on top of the sheet: tap, the box is selected, type. The keyboard
 * opens on the distance box by itself for a new run.
 *
 * The pace readout under them is the whole reason the sheet is worth reading
 * while you fill it in, and it shows a dash until both halves are real. A pace
 * computed off half an input is a number nobody ran.
 *
 * `preset*` are for a NEW run started from somewhere that already knows
 * something (the timer knows the time and the kind, the 1 km fast knows the
 * distance). All of it is editable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RunSheet(
    initial: RunEntity?,
    presetKind: String?,
    presetKm: Double,
    presetDurationSec: Int,
    presetDate: String?,
    onDismiss: () -> Unit,
    onSave: (RunEntity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val startSec = initial?.durationSec ?: presetDurationSec
    var date by remember { mutableStateOf(initial?.date ?: presetDate ?: todayISO()) }
    var kmText by remember {
        mutableStateOf(
            initial?.distanceKm?.let { trimNumber(it) } ?: if (presetKm > 0.0) trimNumber(presetKm) else "",
        )
    }
    var hText by remember { mutableStateOf(wholeToText(startSec / 3600)) }
    var mText by remember { mutableStateOf(wholeToText((startSec % 3600) / 60)) }
    var sText by remember { mutableStateOf(wholeToText(startSec % 60)) }
    var kindIndex by remember {
        mutableIntStateOf(RunKind.ALL.indexOf(RunKind.from(initial?.kind ?: presetKind)).coerceAtLeast(0))
    }
    var rpe by remember { mutableIntStateOf(initial?.rpe ?: 0) }
    var hrText by remember { mutableStateOf(wholeToText(initial?.avgHr ?: 0)) }
    var elevText by remember { mutableStateOf(wholeToText(initial?.elevationM ?: 0)) }
    var route by remember { mutableStateOf(initial?.route ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var more by remember {
        mutableStateOf(
            initial != null && (
                initial.rpe != null || initial.avgHr != null || initial.elevationM != null ||
                    !initial.route.isNullOrBlank() || !initial.notes.isNullOrBlank()
                ),
        )
    }

    val km = parseKm(kmText)
    val durationSec = runDurationSec(parseWhole(hText), parseWhole(mText), parseWhole(sText))
    val valid = runInputValid(km, durationSec)

    val kmFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (initial == null) {
            delay(350)
            runCatching { kmFocus.requestFocus() }
        }
    }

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
                if (initial == null) "Log a run" else "Edit this run",
                color = Hcx.Foreground,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(14.dp))

            FieldLabel("Distance")
            RunBox(
                text = kmText,
                onText = { kmText = it },
                hint = "0.00",
                suffix = "km",
                clean = ::cleanKmText,
                keyboardType = KeyboardType.Decimal,
                focusRequester = kmFocus,
                big = true,
            )
            Text("As the display says it: 1.78", color = Hcx.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(14.dp))

            FieldLabel("Time it took")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RunBox(
                    text = mText,
                    onText = { mText = it },
                    hint = "0",
                    suffix = "min",
                    clean = { cleanWholeText(it, 3) },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1.2f),
                )
                RunBox(
                    text = sText,
                    onText = { sText = it },
                    hint = "0",
                    suffix = "s",
                    clean = { cleanWholeText(it, 2) },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                    imeAction = ImeAction.Done,
                )
                RunBox(
                    text = hText,
                    onText = { hText = it },
                    hint = "0",
                    suffix = "h",
                    clean = { cleanWholeText(it, 2) },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(0.9f),
                )
            }
            Text("Over an hour? Use the h box.", color = Hcx.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))

            Well {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PACE", color = Hcx.Muted, fontSize = 10.sp, letterSpacing = 0.8.sp)
                        Text(
                            if (valid) "Worked out from what you typed" else "Needs a distance and a time",
                            color = Hcx.Muted,
                            fontSize = 11.sp,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            formatPace(if (valid) paceSecPerKm(km, durationSec) else null),
                            color = if (valid) Hcx.Primary else Hcx.Muted,
                            style = NumberMedium,
                        )
                        Text("min /km", color = Hcx.Muted, fontSize = 10.sp)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            FieldLabel("Type")
            Segmented(
                options = RunKind.ALL.map { it.label },
                selectedIndex = kindIndex,
                onSelect = { kindIndex = it },
            )
            Spacer(Modifier.height(14.dp))

            FieldLabel("Date")
            DateRow(date) { date = it }
            Spacer(Modifier.height(14.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = TAP)
                    .clickable { more = !more },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "More details (effort, heart rate, route, notes)",
                    color = Hcx.Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(if (more) "Hide" else "Show", color = Hcx.Primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }

            if (more) {
                Spacer(Modifier.height(8.dp))
                FieldLabel("RPE")
                Segmented(
                    options = listOf("-") + (1..10).map { it.toString() },
                    selectedIndex = rpe,
                    onSelect = { rpe = it },
                )
                Text("Leave it on the dash if you did not rate it.", color = Hcx.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        FieldLabel("Average HR")
                        RunBox(
                            text = hrText,
                            onText = { hrText = it },
                            hint = "-",
                            suffix = "bpm",
                            clean = { cleanWholeText(it, 3) },
                            keyboardType = KeyboardType.Number,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        FieldLabel("Elevation")
                        RunBox(
                            text = elevText,
                            onText = { elevText = it },
                            hint = "-",
                            suffix = "m up",
                            clean = { cleanWholeText(it, 4) },
                            keyboardType = KeyboardType.Number,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))

                FieldLabel("Route")
                TextInput(route, { route = it }, "Where you went")
                Spacer(Modifier.height(14.dp))

                FieldLabel("Notes")
                TextInput(notes, { notes = it }, "How it felt, what the weather did", singleLine = false)
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Cancel", onClick = onDismiss, color = Hcx.Muted, modifier = Modifier.weight(1f))
                PrimaryButton(
                    text = if (initial == null) "Save run" else "Save changes",
                    enabled = valid,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onSave(
                            RunEntity(
                                id = initial?.id ?: eid(),
                                date = date,
                                distanceKm = km,
                                durationSec = durationSec,
                                kind = RunKind.ALL[kindIndex].wire,
                                rpe = rpe.takeIf { it > 0 },
                                avgHr = parseWhole(hrText).takeIf { it in 1..250 },
                                elevationM = parseWhole(elevText).takeIf { it > 0 },
                                route = route.trim().takeIf { it.isNotBlank() },
                                notes = notes.trim().takeIf { it.isNotBlank() },
                                createdAt = initial?.createdAt ?: System.currentTimeMillis(),
                            ),
                        )
                    },
                )
            }
        }
    }
}

/**
 * A boxed number you type into. The text is cleaned on the way in, so the box
 * can never hold something that needs an error, and the whole value is selected
 * when it gets focus so a new number replaces the old one instead of joining it.
 */
@Composable
private fun RunBox(
    text: String,
    onText: (String) -> Unit,
    hint: String,
    suffix: String,
    clean: (String) -> String,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Next,
    focusRequester: FocusRequester? = null,
    big: Boolean = false,
) {
    var field by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    BasicTextField(
        value = field,
        onValueChange = { next ->
            val cleaned = clean(next.text)
            field = TextFieldValue(cleaned, TextRange(next.selection.end.coerceAtMost(cleaned.length)))
            onText(cleaned)
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        textStyle = TextStyle(
            color = Hcx.Foreground,
            fontSize = if (big) 28.sp else 20.sp,
            fontWeight = FontWeight.Bold,
        ),
        cursorBrush = SolidColor(Hcx.Primary),
        modifier = modifier
            .let { if (focusRequester != null) it.focusRequester(focusRequester) else it }
            .onFocusChanged { state ->
                if (state.isFocused && field.text.isNotEmpty()) {
                    field = field.copy(selection = TextRange(0, field.text.length))
                }
            },
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (big) 62.dp else TAP)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Hcx.SurfaceRaised)
                    .border(1.dp, Hcx.Border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (field.text.isEmpty()) {
                        Text(
                            hint,
                            color = Hcx.Muted.copy(alpha = 0.55f),
                            fontSize = if (big) 28.sp else 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
                Spacer(Modifier.width(6.dp))
                Text(suffix, color = Hcx.Muted, fontSize = 13.sp, maxLines = 1)
            }
        },
    )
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

/**
 * A day back, a day forward, and the date itself as a tap back to today.
 *
 * Forward stops at today on purpose. A run logged into the future is always a
 * mistake, and it would sit at the top of the log looking like the most recent
 * thing you did until the calendar caught up with it.
 */
@Composable
private fun DateRow(date: String, onChange: (String) -> Unit) {
    val today = todayISO()
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.Filled.ChevronLeft, "A day earlier", Hcx.Foreground) {
            onChange(shiftIso(date, -1))
        }
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = TAP)
                .clickable { onChange(today) },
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
                    Text(hint, color = Hcx.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                inner()
            }
        },
    )
}

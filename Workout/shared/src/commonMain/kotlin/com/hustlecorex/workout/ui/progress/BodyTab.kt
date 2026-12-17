package com.hustlecorex.workout.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.hustlecorex.workout.data.Today
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.domain.ActivityLog
import com.hustlecorex.workout.domain.Muscle
import com.hustlecorex.workout.domain.WorkoutProgram
import com.hustlecorex.workout.domain.addDaysIso
import com.hustlecorex.workout.domain.mondayOfIso
import com.hustlecorex.workout.domain.plannedMuscleSets
import com.hustlecorex.workout.domain.weeklyMuscleSets
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.components.ChartPoint
import com.hustlecorex.workout.ui.components.DeltaPill
import com.hustlecorex.workout.ui.components.EmptyState
import com.hustlecorex.workout.ui.components.Eyebrow
import com.hustlecorex.workout.ui.components.InteractiveLineChart
import com.hustlecorex.workout.ui.components.Panel
import com.hustlecorex.workout.ui.components.Segmented
import com.hustlecorex.workout.ui.components.trimNumber
import com.hustlecorex.workout.platform.Math

/**
 * BODY: the weight trend and the work each muscle is getting.
 *
 * The muscle bars answer the question the plan was built around: is every
 * muscle that matters for the look getting enough sets? Each bar shows this
 * week's sets (or last week's), with the research target band marked behind
 * it and the plan's own number as a tick.
 */
@Composable
internal fun BodyTab(workouts: List<ActivityLog>, weights: Map<String, Double>, program: WorkoutProgram?) {
    val today by Today.iso.collectAsState()
    var range by remember { mutableStateOf(1) }
    var week by remember { mutableStateOf(0) }
    var sel by remember { mutableStateOf<Int?>(null) }

    val days = when (range) { 0 -> 30; 1 -> 90; else -> 365 }
    val from = addDaysIso(today, -days)
    val series = weights.toList().filter { it.first >= from }.sortedBy { it.first }
    val points = series.map { ChartPoint(it.first.drop(5), it.second) }

    val monday = mondayOfIso(today)
    val wkFrom = if (week == 0) monday else addDaysIso(monday, -7)
    val wkTo = if (week == 0) today else addDaysIso(monday, -1)
    val done = remember(workouts, wkFrom, wkTo) { weeklyMuscleSets(workouts, wkFrom, wkTo) }
    val planned = remember(program) { program?.let { plannedMuscleSets(it) } ?: emptyMap() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Panel(padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Eyebrow("Bodyweight")
                        val last = series.lastOrNull()
                        val first = series.firstOrNull()
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(last?.let { trimNumber(it.second) } ?: "-", color = Hcx.Foreground, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                            Text(" kg", color = Hcx.Muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 5.dp))
                            if (last != null && first != null && series.size > 1) {
                                val d = Math.round((last.second - first.second) * 10) / 10.0
                                Spacer(Modifier.width(10.dp))
                                DeltaPill(
                                    (if (d > 0) "+" else "") + trimNumber(d) + " kg",
                                    color = Hcx.Cyan,
                                    modifier = Modifier.padding(bottom = 7.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Segmented(listOf("30 d", "90 d", "1 y"), range, { range = it; sel = null })
                Spacer(Modifier.height(8.dp))
                if (points.size >= 2) {
                    InteractiveLineChart(
                        points = points,
                        selected = sel,
                        onSelect = { sel = it },
                        color = Hcx.Cyan,
                        format = { trimNumber(Math.round(it * 10) / 10.0) },
                        height = 200.dp,
                    )
                } else {
                    EmptyState("Not enough weigh-ins yet", "Weigh in each morning from Home and the line fills in.")
                }
            }
        }
        item { MeasureCard() }
        item { ScaleCard() }
        item {
            Panel(padding = 16.dp) {
                Eyebrow("Sets per muscle")
                Text(
                    if (week == 0) "This week so far" else "Last week",
                    color = Hcx.Foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                )
                Text(
                    "Bar: sets done (a helper muscle counts half). Shaded: the research target. Tick: what the plan asks for.",
                    color = Hcx.Muted, fontSize = 11.sp, lineHeight = 15.sp,
                )
                Spacer(Modifier.height(10.dp))
                Segmented(listOf("This week", "Last week"), week, { week = it })
                Spacer(Modifier.height(12.dp))
                Muscle.entries.forEach { m ->
                    MuscleBar(m, done[m] ?: 0.0, planned[m] ?: 0.0)
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun MuscleBar(m: Muscle, done: Double, planned: Double) {
    val color = Color(m.hex)
    val scaleMax = maxOf(m.targetHi * 1.25, planned * 1.1, done * 1.05, 1.0)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.label, color = Hcx.Foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                trimNumber(Math.round(done * 10) / 10.0) + " / " + trimNumber(Math.round(planned * 10) / 10.0),
                color = if (done >= m.targetLo) color else Hcx.Muted,
                fontSize = 12.sp, fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(5.dp))
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(Hcx.SurfaceHigh),
        ) {
            val w = maxWidth
            val lo = (m.targetLo / scaleMax).toFloat()
            val hi = (m.targetHi / scaleMax).toFloat()
            Box(
                Modifier
                    .offset(x = w * lo)
                    .width(w * (hi - lo))
                    .fillMaxHeight()
                    .background(color.copy(alpha = 0.16f)),
            )
            Box(
                Modifier
                    .width(w * (done / scaleMax).toFloat().coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(99.dp))
                    .background(color),
            )
            if (planned > 0) {
                Box(
                    Modifier
                        .offset(x = w * (planned / scaleMax).toFloat().coerceIn(0f, 1f) - 1.dp)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(Hcx.Foreground.copy(alpha = 0.8f)),
                )
            }
        }
    }
}

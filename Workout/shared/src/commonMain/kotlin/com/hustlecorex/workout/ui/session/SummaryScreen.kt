package com.hustlecorex.workout.ui.session

import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.data.WorkoutRepository
import com.hustlecorex.workout.domain.GameState
import com.hustlecorex.workout.domain.PRRecord
import com.hustlecorex.workout.domain.XP_PER_SET
import com.hustlecorex.workout.domain.XP_WORKOUT_BASE
import com.hustlecorex.workout.domain.describePR
import com.hustlecorex.workout.domain.fmtPRValue
import com.hustlecorex.workout.domain.groupThousands
import com.hustlecorex.workout.domain.logExercises
import com.hustlecorex.workout.domain.prsForSession
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.components.Eyebrow
import com.hustlecorex.workout.ui.components.Meter
import com.hustlecorex.workout.ui.components.Panel
import com.hustlecorex.workout.ui.components.PrimaryButton
import com.hustlecorex.workout.ui.components.RankEmblem
import com.hustlecorex.workout.ui.components.rankColor
import com.hustlecorex.workout.platform.Math

/**
 * THE MOMENT AFTER THE LAST SET. What was done, what it earned, what records
 * fell, where the level stands. Then home.
 */
@Composable
fun SummaryScreen(repo: WorkoutRepository, logId: String, onDone: () -> Unit) {
    BackHandler { onDone() }
    val logs by remember { repo.logs() }.collectAsState(initial = emptyList())
    val prs by remember { repo.prs() }.collectAsState(initial = emptyList())
    val game by remember { repo.game() }.collectAsState(initial = null)
    val log = logs.firstOrNull { it.id == logId }

    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1A2207), Hcx.Background, Hcx.Background)))
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(28.dp))
        Box(
            Modifier
                .scale(pop.value)
                .size(92.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(Hcx.Primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Check, null, tint = Hcx.OnPrimary, modifier = Modifier.size(52.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("Session complete", color = Hcx.Foreground, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
        Text(log?.workoutName ?: "", color = Hcx.Muted, fontSize = 14.sp)
        Spacer(Modifier.height(20.dp))

        if (log != null) {
            val sets = logExercises(log).sumOf { e -> e.sets.count { it.completed } }
            val volume = logExercises(log).filter { !it.timed && it.machine != true }.sumOf { e -> e.sets.filter { it.completed }.sumOf { it.weight * it.reps } }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("${log.duration}", "minutes", Modifier.weight(1f))
                Stat("$sets", "sets", Modifier.weight(1f))
                Stat(if (volume > 0) groupThousands(volume.toInt()) else "-", "kg moved", Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp))
            game?.let { XpCard(it, sets) }
            val records = prsForSession(prs, log.id).filter { it.previousValue != null }
            if (records.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                RecordsCard(records)
            }
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Done", onClick = onDone, modifier = Modifier.fillMaxWidth(), tall = true)
        Spacer(Modifier.height(18.dp))
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Hcx.CardBrush)
            .border(1.dp, Hcx.BorderSoft, RoundedCornerShape(18.dp))
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = Hcx.Foreground, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
        Text(label, color = Hcx.Muted, fontSize = 11.sp)
    }
}

@Composable
private fun XpCard(g: GameState, sets: Int) {
    val earned = Math.round((XP_WORKOUT_BASE + XP_PER_SET * minOf(sets, 40)) * g.multiplier).toInt()
    Panel(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RankEmblem(g.rank, g.level, 58.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("+$earned XP", color = Hcx.Primary, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
                Text("${g.rank.title} · level ${g.level}", color = rankColor(g.rank), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.LocalFireDepartment, null, tint = Hcx.Amber, modifier = Modifier.size(18.dp))
                Text("${g.streak}", color = Hcx.Amber, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
        Meter(if (g.levelSpan == 0) 0f else g.levelXp.toFloat() / g.levelSpan, color = rankColor(g.rank), height = 8.dp)
        Spacer(Modifier.height(4.dp))
        Text("${groupThousands(g.xpToNext)} XP to level ${g.level + 1}", color = Hcx.Muted, fontSize = 11.sp)
        if (g.todayAtStake > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Still open today: ${g.todayAtStake} XP at stake. Finish the day to keep the streak.",
                color = Hcx.Amber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun RecordsCard(records: List<PRRecord>) {
    Panel(padding = 16.dp, accent = Hcx.Amber.copy(alpha = 0.35f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.EmojiEvents, null, tint = Hcx.Amber, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Eyebrow("New records", color = Hcx.Amber)
                Text("${records.size} beaten today", color = Hcx.Foreground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))
        records.take(8).forEach { r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.displayName + " · " + r.kind.label, color = Hcx.Foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(describePR(r), color = Hcx.Muted, fontSize = 11.sp)
                }
                Text(fmtPRValue(r), color = Hcx.Amber, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
            }
        }
    }
}

package com.hustlecorex.workout.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.domain.SessionExercise
import com.hustlecorex.workout.domain.guideFor
import com.hustlecorex.workout.domain.holdLadderById
import com.hustlecorex.workout.domain.holdPassText
import com.hustlecorex.workout.domain.introFor
import com.hustlecorex.workout.domain.ladderById
import com.hustlecorex.workout.ui.Hcx

/** One row of the ladder map: a level, what it asks, and whether it is the one in the session. */
private data class MapRow(val name: String, val detail: String)

/** True when there is anything to show for this exercise. */
fun hasSkillGuide(ex: SessionExercise): Boolean =
    ex.ladderId != null && (guideFor(ex.name) != null || introFor(ex.ladderId) != null)

/**
 * The skill guide for the level in the session: how to do it, what to check,
 * the gate before trying it, what passes it, the whole ladder with the current
 * level marked, and how the skill is trained. Opened from the Guide button in
 * the dock, so nobody has to leave the app to learn what a level means.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillGuideSheet(ex: SessionExercise, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val guide = guideFor(ex.name)
    val intro = introFor(ex.ladderId)
    val hold = holdLadderById(ex.ladderId)
    val rep = ladderById(ex.ladderId)
    val current = ex.level ?: -1

    val passText: String? = hold?.levels?.getOrNull(current)?.let { holdPassText(it) }
    val rows: List<MapRow> = when {
        hold != null -> hold.levels.map { MapRow(it.name, holdPassText(it)) }
        rep != null -> rep.levels.map { MapRow(it.name, it.cue) }
        else -> emptyList()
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
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
        ) {
            Text(ex.name, color = Hcx.Foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (ex.level != null && ex.levelCount != null) {
                Text(
                    "Level " + (ex.level + 1) + " of " + ex.levelCount + (passText?.let { "  ·  $it" } ?: ""),
                    color = Hcx.Cyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }

            if (guide != null) {
                Section("How to do it", Hcx.Primary)
                guide.how.forEachIndexed { i, step ->
                    Row(Modifier.padding(bottom = 7.dp)) {
                        Text("${i + 1}", color = Hcx.Primary, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(20.dp))
                        Text(step, color = Hcx.Foreground, fontSize = 14.sp, lineHeight = 19.sp)
                    }
                }

                Section("Check", Hcx.Amber)
                guide.faults.forEach { fault ->
                    Row(Modifier.padding(bottom = 6.dp)) {
                        Box(Modifier.padding(top = 7.dp, end = 10.dp, start = 4.dp).size(5.dp).clip(CircleShape).background(Hcx.Amber))
                        Text(fault, color = Hcx.Muted, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }

                Section("Ready when", Hcx.Cyan)
                Text(guide.ready, color = Hcx.Foreground, fontSize = 14.sp, lineHeight = 19.sp)
            }

            if (rows.isNotEmpty()) {
                Section("The ladder", Hcx.Primary)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rows.forEachIndexed { i, row ->
                        val here = i == current
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (here) Hcx.Primary.copy(alpha = 0.10f) else Hcx.SurfaceRaised)
                                .border(1.dp, if (here) Hcx.Primary.copy(alpha = 0.45f) else Hcx.BorderSoft, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${i + 1}",
                                color = if (here) Hcx.Primary else Hcx.Faint,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(22.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    row.name,
                                    color = if (here) Hcx.Foreground else if (i < current) Hcx.Muted else Hcx.Foreground,
                                    fontSize = 14.sp,
                                    fontWeight = if (here) FontWeight.Bold else FontWeight.Medium,
                                )
                                Text(row.detail, color = Hcx.Muted, fontSize = 11.sp, lineHeight = 15.sp)
                            }
                            if (here) Text("you are here", color = Hcx.Primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (intro != null) {
                Section("How this skill is trained", Hcx.Violet)
                Text(intro.rhythm, color = Hcx.Foreground, fontSize = 14.sp, lineHeight = 19.sp)
                Spacer(Modifier.height(6.dp))
                Text(intro.why, color = Hcx.Muted, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(6.dp))
                Text(intro.stop, color = Hcx.Amber, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun Section(title: String, tint: androidx.compose.ui.graphics.Color) {
    Spacer(Modifier.height(18.dp))
    Text(title.uppercase(), color = tint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    Spacer(Modifier.height(8.dp))
}

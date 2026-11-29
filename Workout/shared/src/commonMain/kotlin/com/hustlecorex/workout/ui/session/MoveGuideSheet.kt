package com.hustlecorex.workout.ui.session

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.hustlecorex.workout.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.domain.MoveGuide
import com.hustlecorex.workout.domain.PrimerStep
import com.hustlecorex.workout.domain.moveGuideFor
import com.hustlecorex.workout.domain.moveVideoUrl
import com.hustlecorex.workout.domain.primerSteps
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.components.MoveVideo
import com.hustlecorex.workout.ui.components.PrimaryButton
import com.hustlecorex.workout.ui.encodeQuery
import com.hustlecorex.workout.ui.openLink

/**
 * THE MOBILITY GUIDE (2026-11-22, v34 2026-11-23): the video playing right here,
 * how to do the move, where it should be felt, the active part at the end, the
 * mistakes and why it is in his plan. The stick figure that used to sit on top
 * is gone, the real video replaced it. For a primer it lists the moves, each
 * opening to the same guide. Opened by tapping the move's name in the runner.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveGuideSheet(name: String, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val steps = primerSteps(name)
    val guide = moveGuideFor(name)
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
            if (steps != null) {
                Text(name, color = Hcx.Foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${steps.size} moves, about 6 minutes, right after the warm-up. Tap a move for its video and how to do it.",
                    color = Hcx.Muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 3.dp, bottom = 12.dp),
                )
                var open by remember(name) { mutableStateOf<String?>(steps.first().name) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    steps.forEach { st ->
                        PrimerRow(st, expanded = open == st.name) { open = if (open == st.name) null else st.name }
                    }
                }
            } else if (guide != null) {
                Text(guide.name, color = Hcx.Foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                MoveDetail(guide)
            }
        }
    }
}

@Composable
private fun PrimerRow(step: PrimerStep, expanded: Boolean, onToggle: () -> Unit) {
    val guide = moveGuideFor(step.name)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (expanded) Hcx.Primary.copy(alpha = 0.06f) else Hcx.SurfaceRaised)
            .border(1.dp, if (expanded) Hcx.Primary.copy(alpha = 0.35f) else Hcx.BorderSoft, RoundedCornerShape(16.dp)),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { onToggle() }.padding(horizontal = 12.dp, vertical = 8.dp),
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
                Text(step.name, color = Hcx.Foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(step.dose, color = Hcx.Primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(if (expanded) "Close" else "How", color = Hcx.Muted, fontSize = 12.sp)
        }
        AnimatedVisibility(visible = expanded && guide != null) {
            if (guide != null) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                    MoveDetail(guide)
                }
            }
        }
    }
}

/** Everything about one move, under its video. */
@Composable
fun MoveDetail(guide: MoveGuide) {
    val context = LocalContext.current
    guide.videoId?.let { id ->
        MoveVideo(
            id,
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black),
        )
        Text(
            "Tap to play. It stays in the app.",
            color = Hcx.Faint, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp),
        )
    }
    guide.why?.let {
        GuideSection("Why it is in your plan", Hcx.Cyan)
        Text(it, color = Hcx.Foreground, fontSize = 14.sp, lineHeight = 19.sp)
    }
    GuideSection("How to do it", Hcx.Primary)
    guide.steps.forEachIndexed { i, step ->
        Row(Modifier.padding(bottom = 7.dp)) {
            Text("${i + 1}", color = Hcx.Primary, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(20.dp))
            Text(step, color = Hcx.Foreground, fontSize = 14.sp, lineHeight = 19.sp)
        }
    }
    GuideSection("Feel it", Hcx.Pink)
    Text(guide.feel, color = Hcx.Foreground, fontSize = 14.sp, lineHeight = 19.sp)
    guide.activeEnd?.let {
        GuideSection("The active end", Hcx.Violet)
        Text(it, color = Hcx.Foreground, fontSize = 14.sp, lineHeight = 19.sp)
    }
    GuideSection("Check", Hcx.Amber)
    guide.mistakes.forEach { m ->
        Row(Modifier.padding(bottom = 6.dp)) {
            Box(Modifier.padding(top = 7.dp, end = 10.dp, start = 4.dp).size(5.dp).clip(CircleShape).background(Hcx.Amber))
            Text(m, color = Hcx.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
    Spacer(Modifier.height(14.dp))
    PrimaryButton(
        text = if (guide.videoId != null) "Open in YouTube" else "Find a video",
        onClick = { openLink(context, moveVideoUrl(guide, ::encodeQuery)) },
        icon = Icons.Filled.PlayArrow,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun GuideSection(title: String, tint: Color) {
    Spacer(Modifier.height(16.dp))
    Text(title.uppercase(), color = tint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    Spacer(Modifier.height(7.dp))
}

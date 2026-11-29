package com.hustlecorex.workout.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.SportsGymnastics
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.domain.BadgeGroup
import com.hustlecorex.workout.domain.Rank
import com.hustlecorex.workout.ui.Hcx
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun rankColor(rank: Rank): Color = Color(rank.hex)
fun rankColor2(rank: Rank): Color = Color(rank.hex2)

/** A tier's colour pair: 1 common .. 4 legendary. */
fun tierColors(tier: Int): Pair<Color, Color> = when (tier) {
    1 -> Hcx.Cyan to Color(0xFF1E8C84)
    2 -> Hcx.Primary to Hcx.PrimaryDeep
    3 -> Hcx.Violet to Color(0xFF5B3FD0)
    else -> Color(0xFFFFD45A) to Hcx.Pink
}

fun groupIcon(group: BadgeGroup): ImageVector = when (group) {
    BadgeGroup.CONSISTENCY -> Icons.Filled.LocalFireDepartment
    BadgeGroup.STRENGTH -> Icons.Filled.FitnessCenter
    BadgeGroup.SKILL -> Icons.Filled.SportsGymnastics
    BadgeGroup.ENGINE -> Icons.Filled.DirectionsRun
    BadgeGroup.BODY -> Icons.Filled.MonitorWeight
}

/** A pointy-top hexagon filling the given square. */
private fun hexPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    for (i in 0 until 6) {
        val a = (PI / 180.0 * (60 * i - 90)).toFloat()
        val x = cx + r * cos(a)
        val y = cy + r * sin(a)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * The rank emblem: a faceted hexagon in the rank's colours with the level
 * number in the middle. Drawn, not an image, so every rank gets one for free.
 */
@Composable
fun RankEmblem(rank: Rank, level: Int, size: Dp, modifier: Modifier = Modifier) {
    val c1 = rankColor(rank)
    val c2 = rankColor2(rank)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val r = this.size.minDimension / 2f
            // Soft glow behind.
            drawCircle(Brush.radialGradient(listOf(c1.copy(alpha = 0.35f), Color.Transparent), Offset(cx, cy), r * 1.05f), r * 1.05f, Offset(cx, cy))
            drawPath(hexPath(cx, cy, r * 0.88f), Brush.linearGradient(listOf(c1, c2), Offset(0f, 0f), Offset(this.size.width, this.size.height)))
            drawPath(hexPath(cx, cy, r * 0.70f), Color(0xFF0C0E10))
            drawPath(hexPath(cx, cy, r * 0.70f), Brush.linearGradient(listOf(c1.copy(alpha = 0.9f), c2.copy(alpha = 0.6f))), style = Stroke(width = r * 0.05f, join = StrokeJoin.Round))
            // Top facet highlight.
            val hi = Path().apply {
                moveTo(cx, cy - r * 0.88f)
                lineTo(cx + r * 0.76f, cy - r * 0.44f)
                lineTo(cx, cy - r * 0.2f)
                lineTo(cx - r * 0.76f, cy - r * 0.44f)
                close()
            }
            drawPath(hi, Color.White.copy(alpha = 0.10f))
        }
        Text(
            level.toString(),
            color = c1,
            fontSize = (size.value * 0.30f).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-1).sp,
        )
    }
}

/** A badge medal: tier colours when unlocked, a grey hex with a lock when not. */
@Composable
fun BadgeMedal(group: BadgeGroup, tier: Int, unlocked: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val (c1, c2) = tierColors(tier)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val r = this.size.minDimension / 2f
            if (unlocked) {
                drawCircle(Brush.radialGradient(listOf(c1.copy(alpha = 0.28f), Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
                drawPath(hexPath(cx, cy, r * 0.86f), Brush.linearGradient(listOf(c1, c2), Offset(0f, 0f), Offset(this.size.width, this.size.height)))
                drawPath(hexPath(cx, cy, r * 0.68f), Color(0xFF0C0E10))
            } else {
                drawPath(hexPath(cx, cy, r * 0.86f), Hcx.SurfaceHigh)
                drawPath(hexPath(cx, cy, r * 0.68f), Color(0xFF0E1012))
            }
        }
        Icon(
            if (unlocked) groupIcon(group) else Icons.Filled.Lock,
            contentDescription = null,
            tint = if (unlocked) c1 else Hcx.Faint,
            modifier = Modifier.size(size * 0.34f),
        )
    }
}

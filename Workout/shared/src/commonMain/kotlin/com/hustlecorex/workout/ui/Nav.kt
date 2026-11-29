package com.hustlecorex.workout.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.ui.components.pressable

/**
 * FOUR SECTIONS, one floating bar.
 *
 *   Home      the day: rings, the week strip, today's mission, core lifts,
 *             body. The reason the app is opened.
 *   Progress  history, records, charts, body.
 *   Rank      level, streak, badges, the XP ledger. What is at stake.
 *   Rope      its own section because it owns a live interval timer that has
 *             to be one tap from cold.
 *
 * Settings is NOT a tab. It opens from Home's header, because it is visited
 * roughly twice in the life of the app.
 *
 * The live session is a full-screen push, not a tab. Once a workout starts
 * the bar is gone: anything that lets you wander off mid-set is a way to lose
 * the set you were on.
 */
enum class Section(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME("home", "Home", Icons.Filled.Home),
    // iPhone: a plain line chart. Android used Icons.Filled.Insights, a chart with sparkles.
    PROGRESS("progress", "Progress", Icons.AutoMirrored.Filled.ShowChart),
    RANK("rank", "Rank", Icons.Filled.EmojiEvents),
    ROPE("rope", "Rope", Icons.Filled.Bolt);

    companion object {
        val ALL: List<Section> = entries.toList()
        fun fromRoute(r: String?): Section = ALL.firstOrNull { it.route == r } ?: HOME
    }
}

object Routes {
    const val SESSION = "session"
    const val SETTINGS = "settings"
    const val TIMER = "timer"
    const val SUMMARY = "summary"
}

/**
 * The floating pill bar. The selected tab grows into a lime pill with its
 * label, the rest are icons. It floats over the content, so every scrolling
 * screen leaves ~110dp of bottom padding (PagePadding) for it.
 */
@Composable
fun BottomBar(
    current: Section,
    onSelect: (Section) -> Unit,
    /** A dot on Home while a workout is live and you are looking elsewhere. */
    sessionLive: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Hcx.Background.copy(alpha = 0.92f), Hcx.Background)))
            .navigationBarsPadding()
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .shadow(24.dp, RoundedCornerShape(999.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xF0121417))
                .border(1.dp, Hcx.BorderSoft, RoundedCornerShape(999.dp))
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Section.ALL.forEach { s ->
                val on = s == current
                val bg by animateColorAsState(if (on) Hcx.Primary else Color.Transparent, tween(220), label = "tab")
                val tint by animateColorAsState(if (on) Hcx.OnPrimary else Hcx.Muted, tween(220), label = "tabtint")
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(bg)
                        .pressable(scaleTo = 0.92f) { onSelect(s) }
                        .padding(horizontal = if (on) 18.dp else 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Icon(s.icon, contentDescription = s.label, tint = tint, modifier = Modifier.size(22.dp))
                        if (s == Section.HOME && sessionLive && !on) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(Hcx.Primary))
                        }
                    }
                    AnimatedVisibility(
                        visible = on,
                        enter = fadeIn(tween(180)) + expandHorizontally(tween(220)),
                        exit = fadeOut(tween(120)) + shrinkHorizontally(tween(200)),
                    ) {
                        Row {
                            Spacer(Modifier.width(8.dp))
                            Text(s.label, color = tint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/** The top line on every section. */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (subtitle != null) {
                Text(subtitle.uppercase(), color = Hcx.Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(2.dp))
            }
            Text(title, color = Hcx.Foreground, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
        }
        if (trailing != null) trailing()
    }
}

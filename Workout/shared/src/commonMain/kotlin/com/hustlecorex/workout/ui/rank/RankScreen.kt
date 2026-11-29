package com.hustlecorex.workout.ui.rank

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.data.WorkoutRepository
import com.hustlecorex.workout.domain.BadgeGroup
import com.hustlecorex.workout.domain.BadgeState
import com.hustlecorex.workout.domain.GameState
import com.hustlecorex.workout.domain.MAX_FREEZES
import com.hustlecorex.workout.domain.Rank
import com.hustlecorex.workout.domain.XpKind
import com.hustlecorex.workout.domain.groupThousands
import com.hustlecorex.workout.domain.xpForLevel
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.ScreenHeader
import com.hustlecorex.workout.ui.components.BadgeMedal
import com.hustlecorex.workout.ui.components.Eyebrow
import com.hustlecorex.workout.ui.components.IconDisc
import com.hustlecorex.workout.ui.components.Meter
import com.hustlecorex.workout.ui.components.Panel
import com.hustlecorex.workout.ui.components.RankEmblem
import com.hustlecorex.workout.ui.components.rankColor
import com.hustlecorex.workout.ui.components.rankColor2
import com.hustlecorex.workout.ui.components.tierColors
import com.hustlecorex.workout.ui.components.trimNumber
import com.hustlecorex.workout.platform.Math

/**
 * RANK: WHAT IS AT STAKE.
 *
 * The emblem and the XP bar say where you are. The demotion card says what
 * was lost. The rules are spelled out once, in plain words, because a game
 * whose rules you have to guess is a game you stop playing. Then every badge,
 * and the ledger of every XP gained and lost.
 */
@Composable
fun RankScreen(repo: WorkoutRepository) {
    val game by remember { repo.game() }.collectAsState(initial = null)
    Column(
        Modifier
            .fillMaxSize()
            .background(Hcx.PageBrush)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        ScreenHeader("Rank", subtitle = "Earn it daily")
        val g = game
        if (g != null) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                RankHero(g)
                if (g.demoted) DemotedCard(g)
                StatsRow(g)
                RulesCard()
                LadderCard(g)
                BadgesCard(g.badges)
                LedgerCard(g)
                Spacer(Modifier.height(110.dp))
            }
        }
    }
}

@Composable
private fun RankHero(g: GameState) {
    val c1 = rankColor(g.rank)
    val c2 = rankColor2(g.rank)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.verticalGradient(listOf(c2.copy(alpha = 0.28f), Hcx.Surface)))
            .border(1.dp, c1.copy(alpha = 0.3f), RoundedCornerShape(26.dp))
            .padding(20.dp),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            RankEmblem(g.rank, g.level, 132.dp)
            Spacer(Modifier.height(10.dp))
            Text(g.rank.title.uppercase(), color = c1, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text("Level ${g.level}", color = Hcx.Foreground, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
            Text("${groupThousands(g.xp)} XP", color = Hcx.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(14.dp))
            Meter(if (g.levelSpan == 0) 0f else g.levelXp.toFloat() / g.levelSpan, color = c1, height = 10.dp)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("${groupThousands(g.levelXp)} / ${groupThousands(g.levelSpan)}", color = Hcx.Muted, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                Text("${groupThousands(g.xpToNext)} XP to level ${g.level + 1}", color = Hcx.Muted, fontSize = 11.sp)
            }
            val next = Rank.entries.firstOrNull { it.minLevel > g.level }
            if (next != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "${next.title} at level ${next.minLevel}: ${groupThousands(xpForLevel(next.minLevel) - g.xp)} XP away",
                    color = rankColor(next), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun DemotedCard(g: GameState) {
    val back = xpForLevel(g.peakLevel) - g.xp
    Panel(accent = Hcx.Danger.copy(alpha = 0.5f), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconDisc(Icons.Filled.TrendingDown, Hcx.Danger)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (g.peakRank != g.rank) "Demoted from ${g.peakRank.title}" else "Down from level ${g.peakLevel}",
                    color = Hcx.Foreground, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
                Text("Missed days cost XP. ${groupThousands(back)} XP wins it back.", color = Hcx.Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun StatsRow(g: GameState) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MiniStat(Icons.Filled.LocalFireDepartment, Hcx.Amber, "${g.streak}", "day streak", Modifier.weight(1f))
        MiniStat(Icons.Filled.MilitaryTech, Hcx.Primary, "${g.bestStreak}", "best", Modifier.weight(1f))
        MiniStat(Icons.Filled.AcUnit, Hcx.Cyan, "${g.freezes}/$MAX_FREEZES", "freezes", Modifier.weight(1f))
        MiniStat(Icons.Filled.WorkspacePremium, Hcx.Pink, "x" + trimNumber(Math.round(g.multiplier * 100) / 100.0), "XP boost", Modifier.weight(1f))
    }
}

@Composable
private fun MiniStat(icon: ImageVector, color: Color, value: String, label: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Hcx.CardBrush)
            .border(1.dp, Hcx.BorderSoft, RoundedCornerShape(18.dp))
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, color = Hcx.Foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Hcx.Muted, fontSize = 10.sp)
    }
}

@Composable
private fun RulesCard() {
    var open by remember { mutableStateOf(false) }
    Panel(padding = 16.dp) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("How it works")
                Text("The rules", color = Hcx.Foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = Hcx.Muted)
        }
        AnimatedVisibility(open, enter = expandVertically(), exit = shrinkVertically()) {
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Rule("Every planned item done earns XP. A workout earns 100 plus 3 per set.")
                Rule("Every planned item missed costs XP once the day is over. Missing days in a row costs more: x1, x1.5, x2.")
                Rule("Finish every item in a day: +40 XP and the streak grows. The streak boosts all XP, up to +50% at 25 days.")
                Rule("A day not finished breaks the streak, unless a freeze covers it. A perfect week (7 of 7) earns a freeze, up to 2.")
                Rule("XP can fall, so a rank can be lost. Win it back by training.")
                Rule("Missed a day? Log it against that day from the week strip and the penalty goes away.")
            }
        }
    }
}

@Composable
private fun Rule(text: String) {
    Row {
        Box(Modifier.padding(top = 7.dp).size(5.dp).clip(RoundedCornerShape(99.dp)).background(Hcx.Primary))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Hcx.Muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun LadderCard(g: GameState) {
    Panel(padding = 16.dp) {
        Eyebrow("Ranks")
        Text("The ladder", color = Hcx.Foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Rank.entries.forEach { r ->
                val reached = g.level >= r.minLevel
                val current = r == g.rank
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (current) rankColor(r).copy(alpha = 0.10f) else Color.Transparent)
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                ) {
                    if (reached) {
                        RankEmblem(r, r.minLevel, if (current) 52.dp else 40.dp)
                    } else {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(99.dp)).background(Hcx.SurfaceHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(r.minLevel.toString(), color = Hcx.Faint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        r.title,
                        color = if (current) rankColor(r) else if (reached) Hcx.Muted else Hcx.Faint,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    )
                    Text("Lv ${r.minLevel}", color = Hcx.Faint, fontSize = 9.sp)
                }
            }
        }
    }
}

@Composable
private fun BadgesCard(badges: List<BadgeState>) {
    Panel(padding = 16.dp) {
        Eyebrow("Badges")
        Text("${badges.count { it.unlocked }} of ${badges.size} unlocked", color = Hcx.Foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        BadgeGroup.entries.forEach { group ->
            val list = badges.filter { it.def.group == group }
            if (list.isEmpty()) return@forEach
            Spacer(Modifier.height(14.dp))
            Text(group.label, color = Hcx.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            list.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { b -> BadgeTile(b, Modifier.weight(1f)) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun BadgeTile(b: BadgeState, modifier: Modifier) {
    val (c1, _) = tierColors(b.def.tier)
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (b.unlocked) c1.copy(alpha = 0.06f) else Hcx.SurfaceRaised.copy(alpha = 0.4f))
            .border(1.dp, if (b.unlocked) c1.copy(alpha = 0.25f) else Hcx.BorderSoft, RoundedCornerShape(16.dp))
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BadgeMedal(b.def.group, b.def.tier, b.unlocked, 46.dp)
        Spacer(Modifier.height(6.dp))
        Text(
            b.def.title,
            color = if (b.unlocked) Hcx.Foreground else Hcx.Muted,
            fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 13.sp,
        )
        Spacer(Modifier.height(4.dp))
        if (b.unlocked) {
            Text("Unlocked", color = c1, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        } else {
            Meter(b.fraction, color = c1, height = 3.dp, modifier = Modifier.padding(horizontal = 6.dp))
            Spacer(Modifier.height(2.dp))
            Text(
                trimNumber(Math.floor(b.value)) + "/" + trimNumber(b.def.target) + " " + b.def.unit,
                color = Hcx.Faint, fontSize = 9.sp, maxLines = 1,
            )
        }
    }
}

@Composable
private fun LedgerCard(g: GameState) {
    var all by remember { mutableStateOf(false) }
    val shown = if (all) g.events else g.events.take(12)
    Panel(padding = 16.dp) {
        Eyebrow("XP log")
        Text("Every gain and loss", color = Hcx.Foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        shown.forEach { e ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(e.date.drop(5), color = Hcx.Faint, fontSize = 11.sp, modifier = Modifier.width(44.dp))
                Text(e.label, color = Hcx.Foreground, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                val color = when (e.kind) {
                    XpKind.GAIN -> Hcx.Primary
                    XpKind.BONUS -> Hcx.Amber
                    XpKind.LOSS -> Hcx.Danger
                }
                Text(
                    if (e.amount == 0) "-" else if (e.amount > 0) "+${groupThousands(e.amount)}" else groupThousands(e.amount),
                    color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        if (g.events.size > 12) {
            Text(
                if (all) "Show less" else "Show all ${g.events.size}",
                color = Hcx.Primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp).clickable { all = !all },
            )
        }
    }
}

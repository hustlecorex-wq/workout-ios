package com.hustlecorex.workout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.notify.DailyReminder
import com.hustlecorex.workout.notify.ReminderPrefs
import com.hustlecorex.workout.notify.ReminderRoute
import com.hustlecorex.workout.data.sync.BuildLinks
import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.platform.ExternalLinks
import com.hustlecorex.workout.platform.LocalContext
import com.hustlecorex.workout.platform.ReminderScheduler
import com.hustlecorex.workout.platform.System
import com.hustlecorex.workout.platform.ToastHost
import com.hustlecorex.workout.ui.session.Cues
import kotlinx.coroutines.flow.first
import com.hustlecorex.workout.data.GamePrefs
import com.hustlecorex.workout.data.SessionRecovery
import com.hustlecorex.workout.data.Today
import com.hustlecorex.workout.data.WorkoutGraph
import com.hustlecorex.workout.domain.BadgeState
import com.hustlecorex.workout.domain.Rank
import com.hustlecorex.workout.domain.getActivePhase
import com.hustlecorex.workout.domain.musicForSession
import com.hustlecorex.workout.music.MusicBlock
import com.hustlecorex.workout.ui.components.MusicAccessDialog
import com.hustlecorex.workout.ui.components.rememberMusicAccess
import com.hustlecorex.workout.domain.todayDayKey
import com.hustlecorex.workout.ui.BottomBar
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.Routes
import com.hustlecorex.workout.ui.Section
import com.hustlecorex.workout.ui.WorkoutTheme
import com.hustlecorex.workout.ui.components.BadgeMedal
import com.hustlecorex.workout.ui.components.PrimaryButton
import com.hustlecorex.workout.ui.components.RankEmblem
import com.hustlecorex.workout.ui.components.rankColor
import com.hustlecorex.workout.ui.home.ActivityTimerScreen
import com.hustlecorex.workout.ui.home.HomeScreen
import com.hustlecorex.workout.ui.progress.ProgressScreen
import com.hustlecorex.workout.ui.rank.RankScreen
import com.hustlecorex.workout.ui.rope.RopeScreen
import com.hustlecorex.workout.ui.session.SessionScreen
import com.hustlecorex.workout.ui.session.SummaryScreen
import com.hustlecorex.workout.ui.settings.SettingsScreen

/**
 * THE WHOLE APP IS ONE SCREEN TREE.
 *
 * Android's MainActivity and WorkoutApp, merged: the iPhone hosts this composable
 * in one UIViewController (iosMain MainViewController), the desktop in one window.
 *
 * Navigation is a plain state machine: four sections under a floating bar and
 * a handful of full-screen pushes (the live workout, its summary, settings, a
 * timer). While a session is live the bar is not rendered at all.
 */
@Composable
fun App() {
    val uriHandler = LocalUriHandler.current
    remember { ExternalLinks.handler = uriHandler; 0 }
    WorkoutTheme {
        Box(Modifier.fillMaxSize().background(Hcx.Background)) {
            AppRoot()
            ToastHost()
        }
    }
}

/**
 * THE START-UP WORK WorkoutApp.onCreate did on Android, run once per process.
 *
 * The reminder is rebuilt here AND every time the app comes back to the front
 * (onAppForeground): on iPhone the notification text is fixed when it is
 * scheduled, so opening the app is what keeps tomorrow's text current.
 */
private var started = false

fun onAppStart() {
    if (started) return
    started = true
    val context = Context.app
    // Before anything reads the sync config: a TestFlight build comes connected.
    BuildLinks.seed(context)
    Cues.init(context)
    // v28: the no-music block reads its open holds, so a block survives a restart.
    MusicBlock.init(context)
    if (ReminderPrefs.enabled(context)) ReminderScheduler.requestPermission()
    DailyReminder.refresh(context)
}

/**
 * The app came back to the front: move to today, pull what other apps wrote meanwhile (the
 * Morning Focus weigh-in) and rebuild the reminder text for the days ahead.
 */
fun onAppForeground() {
    val context = Context.app
    Today.refresh()
    WorkoutGraph.repository(context).pullOnForeground()
    DailyReminder.refresh(context)
}

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val repo = remember { WorkoutGraph.repository(context) }

    var section by remember { mutableStateOf(Section.HOME) }
    var overlay by remember { mutableStateOf<String?>(null) }
    var timerFor by remember { mutableStateOf<Pair<String, String>?>(null) }
    var summaryFor by remember { mutableStateOf<String?>(null) }
    var openExercise by remember { mutableStateOf<String?>(null) }

    val live by repo.liveSession().collectAsState(initial = null)

    // The notification permission is asked once from onAppStart(). Denying it costs
    // the daily reminder and nothing else.
    LaunchedEffect(Unit) { onAppStart() }
    val startTodayFromNotification by ReminderRoute.startToday.collectAsState()

    // Once per launch, before anything renders a session: seed, rebuild an
    // untouched session on a newer rule, close a session left running.
    var recovery by remember { mutableStateOf<String?>(null) }
    var launched by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        repo.ensureSeeded()
        repo.refreshUntouchedLiveSession()
        when (val r = repo.recoverLiveSession()) {
            is SessionRecovery.ForceClosed -> recovery = "A session was left running and has been saved to " + r.log.date + "."
            is SessionRecovery.Discarded -> recovery = "An empty session from earlier was dropped."
            else -> Unit
        }
        launched = true
        // The reminders read the seeded program and week tracker: build them now.
        DailyReminder.markSeeded()
    }
    // The reminder's Start button, on a cold start or with the app already open.
    LaunchedEffect(launched, startTodayFromNotification) {
        if (launched && startTodayFromNotification) {
            ReminderRoute.consumed()
            // A workout already open is resumed, never replaced by a fresh one.
            if (repo.liveSession().first() != null) {
                overlay = Routes.SESSION
                return@LaunchedEffect
            }
            val program = repo.programOnce()
            val info = getActivePhase(program, System.currentTimeMillis())
            // Today's Gym / Home pick from Home, so the notification starts the same twin.
            com.hustlecorex.workout.data.VenuePrefs.load(context)
            val venue = com.hustlecorex.workout.data.VenuePrefs.venueOn(com.hustlecorex.workout.domain.todayISO())
            repo.startDay(program, info.phase, todayDayKey(), venue = venue)
            overlay = Routes.SESSION
        }
    }

    // v28: a live lifting day or routine with no music holds the Spotify block for as
    // long as it is open. Every logged set rewrites the row, which renews the two-hour
    // safety end, so a session left behind frees Spotify two hours after its last set.
    // Collected straight from Room, not from `live`, whose first value is a placeholder null.
    LaunchedEffect(Unit) {
        repo.liveSession().collect { s ->
            if (s != null && !musicForSession(s).allowed) MusicBlock.hold(context, "session", s.title, 120)
            else MusicBlock.release(context, "session")
        }
    }
    // The rope is held from the moment Home opens it until he leaves the Rope tab.
    LaunchedEffect(section) {
        if (section != Section.ROPE) MusicBlock.release(context, "rope")
    }
    // No access yet: ask once per block, the moment a no-music session starts.
    val musicHold by MusicBlock.active.collectAsState()
    val musicAccess = rememberMusicAccess()
    var askedFor by remember { mutableStateOf<Long?>(null) }
    val hold = musicHold
    if (hold != null && !musicAccess && askedFor != hold.since) {
        MusicAccessDialog(onDismiss = { askedFor = hold.since })
    }

    // A live session always wins the screen.
    LaunchedEffect(live != null) {
        if (live != null && overlay == null) overlay = Routes.SESSION
    }

    // ── Celebrations: a badge unlocked, a level gained or lost ───────────
    val game by remember { repo.game() }.collectAsState(initial = null)
    var newBadges by remember { mutableStateOf<List<BadgeState>>(emptyList()) }
    var levelChange by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(game) {
        val g = game ?: return@LaunchedEffect
        val unlocked = g.badges.filter { it.unlocked }
        val seen = GamePrefs.seenBadgesOrNull(context)
        if (seen == null || GamePrefs.rulesChanged(context)) {
            // First run of the game: everything already earned is history, not news.
            GamePrefs.markBadgesSeen(context, unlocked.map { it.def.id })
            GamePrefs.markLevelSeen(context, g.level)
            return@LaunchedEffect
        }
        val fresh = unlocked.filter { it.def.id !in seen }
        if (fresh.isNotEmpty()) newBadges = fresh
        val seenLevel = GamePrefs.seenLevel(context)
        if (seenLevel > 0 && seenLevel != g.level) levelChange = seenLevel to g.level
        else if (seenLevel == 0) GamePrefs.markLevelSeen(context, g.level)
    }

    when (overlay) {
        Routes.SESSION -> {
            SessionScreen(
                repo = repo,
                onExit = { overlay = null },
                onFinished = { id ->
                    summaryFor = id
                    overlay = if (id != null) Routes.SUMMARY else null
                },
            )
            return
        }
        Routes.SUMMARY -> {
            val id = summaryFor
            if (id != null) {
                SummaryScreen(repo = repo, logId = id, onDone = {
                    overlay = null
                    summaryFor = null
                    section = Section.HOME
                })
                return
            }
        }
        Routes.SETTINGS -> {
            SettingsScreen(repo = repo, onBack = { overlay = null })
            return
        }
        Routes.TIMER -> {
            val args = timerFor
            if (args != null) {
                ActivityTimerScreen(repo = repo, templateId = args.first, date = args.second, onExit = {
                    overlay = null
                    timerFor = null
                })
                return
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = section,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
            label = "section",
        ) { s ->
            Box(Modifier.fillMaxSize()) {
                when (s) {
                    Section.HOME -> HomeScreen(
                        repo = repo,
                        onOpenSession = { overlay = Routes.SESSION },
                        onOpenSettings = { overlay = Routes.SETTINGS },
                        onOpenTimer = { id, date ->
                            timerFor = id to date
                            overlay = Routes.TIMER
                        },
                        onOpenRope = { section = Section.ROPE },
                        onOpenExercise = { key ->
                            openExercise = key
                            section = Section.PROGRESS
                        },
                        onOpenRank = { section = Section.RANK },
                    )
                    Section.PROGRESS -> ProgressScreen(
                        repo = repo,
                        openExercise = openExercise,
                        onOpened = { openExercise = null },
                    )
                    Section.RANK -> RankScreen(repo = repo)
                    Section.ROPE -> Column(Modifier.fillMaxSize().statusBarsPadding()) { RopeScreen(repo = repo) }
                }
            }
        }

        // Above the tab bar, not over the header it would otherwise hide.
        recovery?.let { message ->
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 92.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Hcx.SurfaceRaised)
                    .clickable { recovery = null }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(message, color = Hcx.Warning, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f))
                Text("Dismiss", color = Hcx.Muted, fontSize = 11.sp)
            }
        }

        BottomBar(
            current = section,
            onSelect = { section = it },
            sessionLive = live != null,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    if (newBadges.isNotEmpty()) {
        BadgeDialog(newBadges) {
            GamePrefs.markBadgesSeen(context, newBadges.map { it.def.id })
            newBadges = emptyList()
        }
    } else levelChange?.let { (from, to) ->
        val g = game
        if (g != null) {
            LevelDialog(from, to, g.rank) {
                GamePrefs.markLevelSeen(context, to)
                levelChange = null
            }
        }
    }
}

@Composable
private fun BadgeDialog(badges: List<BadgeState>, onDone: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = Hcx.Surface,
        shape = RoundedCornerShape(28.dp),
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("BADGE UNLOCKED", color = Hcx.Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    badges.take(3).forEach { BadgeMedal(it.def.group, it.def.tier, true, 72.dp) }
                }
                Spacer(Modifier.height(14.dp))
                badges.take(3).forEach { b ->
                    Text(b.def.title, color = Hcx.Foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(b.def.description, color = Hcx.Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                }
                if (badges.size > 3) Text("+${badges.size - 3} more on the Rank tab", color = Hcx.Muted, fontSize = 12.sp)
            }
        },
        confirmButton = {
            PrimaryButton("Nice", onClick = onDone, modifier = Modifier.fillMaxWidth())
        },
    )
}

@Composable
private fun LevelDialog(from: Int, to: Int, rank: Rank, onDone: () -> Unit) {
    val up = to > from
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = Hcx.Surface,
        shape = RoundedCornerShape(28.dp),
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (up) "LEVEL UP" else "LEVEL LOST",
                    color = if (up) Hcx.Primary else Hcx.Danger,
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp,
                )
                Spacer(Modifier.height(14.dp))
                RankEmblem(rank, to, 110.dp)
                Spacer(Modifier.height(12.dp))
                Text("Level $to", color = Hcx.Foreground, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(rank.title, color = rankColor(rank), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (up) "From level $from. Keep the streak and it keeps climbing."
                    else "Down from level $from. Missed items cost XP. Train it back.",
                    color = Hcx.Muted, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                if (up) "Let's go" else "Understood",
                onClick = onDone,
                modifier = Modifier.fillMaxWidth(),
                color = if (up) Hcx.Primary else Hcx.Danger,
            )
        },
    )
}

package com.hustlecorex.workout.ui.settings

import com.hustlecorex.workout.platform.Context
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import com.hustlecorex.workout.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.data.WorkoutRepository
import com.hustlecorex.workout.data.sync.SupabaseClient
import com.hustlecorex.workout.data.sync.SyncConfig
import com.hustlecorex.workout.data.sync.SyncError
import com.hustlecorex.workout.data.sync.SyncResult
import com.hustlecorex.workout.data.sync.SyncState
import com.hustlecorex.workout.notify.DailyReminder
import com.hustlecorex.workout.notify.ReminderPrefs
import com.hustlecorex.workout.data.weekSeedRows
import com.hustlecorex.workout.domain.BUILD_DAYS
import com.hustlecorex.workout.domain.DayKey
import com.hustlecorex.workout.domain.MusicCall
import com.hustlecorex.workout.domain.musicForActivity
import com.hustlecorex.workout.domain.musicForDay
import com.hustlecorex.workout.music.MusicBlock
import com.hustlecorex.workout.ui.components.MusicIcon
import com.hustlecorex.workout.ui.components.MusicWhyDialog
import com.hustlecorex.workout.ui.components.musicColor
import com.hustlecorex.workout.ui.components.rememberMusicAccess
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.components.GhostButton
import com.hustlecorex.workout.ui.components.NumberField
import com.hustlecorex.workout.ui.components.Panel
import com.hustlecorex.workout.ui.components.PrimaryButton
import com.hustlecorex.workout.ui.components.SectionHeader
import com.hustlecorex.workout.ui.components.Well
import kotlinx.coroutines.launch
import com.hustlecorex.workout.platform.format
import com.hustlecorex.workout.platform.Calendar
import com.hustlecorex.workout.platform.ExternalLinks
import com.hustlecorex.workout.platform.platformName
import com.hustlecorex.workout.data.BodySync

/**
 * Visited roughly twice in the life of the app, which is why it is not a tab.
 *
 * On Android the one thing here that mattered was the exact-alarm warning. iOS
 * delivers a calendar notification at its minute with no permission games, so
 * the iPhone screen instead says where the reminder can be switched off behind
 * the app's back (the Settings app and Focus), with the button that opens it.
 */
@Composable
fun SettingsScreen(
    repo: WorkoutRepository,
    onBack: () -> Unit,
) {
    val context = LocalContext.current

    val initial = remember { ReminderPrefs.read(context) }
    var hour by remember { mutableIntStateOf(initial.first) }
    var minute by remember { mutableIntStateOf(initial.second) }
    var enabled by remember { mutableStateOf(ReminderPrefs.enabled(context)) }

    fun persist() = ReminderPrefs.write(context, hour, minute, enabled)

    Column(
        Modifier
            .fillMaxSize()
            .background(Hcx.Background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Hcx.Foreground,
                )
            }
            Text("Settings", color = Hcx.Foreground, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        Column(
            Modifier.padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Panel {
                SectionHeader(
                    "Daily reminder",
                    "One notification a morning, saying what you are training and what else is due.",
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (enabled) "On" else "Off",
                        color = if (enabled) Hcx.Foreground else Hcx.Muted,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it; persist() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF0A0A0A),
                            checkedTrackColor = Hcx.Primary,
                            uncheckedThumbColor = Hcx.Muted,
                            uncheckedTrackColor = Hcx.SurfaceRaised,
                        ),
                    )
                }

                if (enabled) {
                    Spacer(Modifier.height(12.dp))
                    Well {
                        Text(
                            "FIRES AT",
                            color = Hcx.Muted,
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            NumberField(
                                value = hour.toDouble(),
                                onChange = { hour = it.toInt(); persist() },
                                step = 1.0,
                                label = "Hour",
                                min = 0.0,
                                max = 23.0,
                                modifier = Modifier.weight(1f),
                            )
                            NumberField(
                                value = minute.toDouble(),
                                // Five minute steps. Nobody has ever needed a
                                // workout reminder at 06:37, and single-minute
                                // stepping turns setting 30 into thirty taps.
                                onChange = { minute = it.toInt(); persist() },
                                step = 5.0,
                                label = "Minute",
                                min = 0.0,
                                max = 55.0,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Next one at %02d:%02d.".format(hour, minute),
                            color = Hcx.Muted,
                            fontSize = 12.sp,
                        )
                    }

                    NotificationNotice()
                }
            }

            MusicSection()

            EquipmentSection()

            SyncSection(repo)

            BodyLinkSection()

            Panel {
                SectionHeader("Notifications", "Sound, banners and Focus are the iPhone's to own, not the app's.")
                GhostButton(
                    "Open Workout in Settings",
                    // UIApplication.openSettingsURLString: this app's own page in the Settings app.
                    onClick = { ExternalLinks.open("app-settings:") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Panel {
                SectionHeader("About")
                Text(
                    "Your training lives on this phone. It works with no signal, " +
                        "which is the normal state of a gym basement.",
                    color = Hcx.Muted,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * v28: NO-MUSIC SESSIONS. Whether the app can pause Spotify, the button that
 * fixes it when it cannot, and every session's rule in one list. Tap a row for
 * the reason.
 */
@Composable
private fun MusicSection() {
    val context = LocalContext.current
    val access = rememberMusicAccess()
    var why by remember { mutableStateOf<Pair<String, MusicCall>?>(null) }
    // Each lifting day once, then each kind of activity once, in week order.
    val rows = remember {
        val lifts = DayKey.ORDER.mapNotNull { k ->
            BUILD_DAYS[k]?.takeIf { !it.isRest }?.let { (k.short + " · " + it.title) to musicForDay(k) }
        }
        val acts = weekSeedRows().distinctBy { it.title }.map { it.title to musicForActivity(it.kind, it.title) }
        lifts + acts
    }
    Panel {
        SectionHeader(
            "No-music sessions",
            "Red sessions pause Spotify the moment it starts, until you finish. Green ones leave it alone.",
        )
        Text(
            if (access) "On. Workout can pause Spotify." else "Off. This device cannot pause other apps' music.",
            color = if (access) Hcx.MusicOn else Hcx.MusicOff,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        if (access) {
            Spacer(Modifier.height(6.dp))
            Text(
                "On iPhone, Workout stops other music the way a phone call does: when the session starts, after " +
                    "every set, and every few seconds while Workout is on screen. Music started while Workout is in " +
                    "the background plays until you open it again.",
                color = Hcx.Muted, fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        rows.forEach { (title, call) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { why = title to call },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MusicIcon(call, onClick = null, target = 36.dp)
                Text(title, color = Hcx.Foreground, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(call.headline, color = musicColor(call), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.size(6.dp))
            }
        }
    }
    why?.let { (title, call) -> MusicWhyDialog(title = title, call = call, onDismiss = { why = null }) }
}

/**
 * HIS KIT. The progression reads these on every session it builds: the
 * heaviest dumbbell is where a lift switches to the capped ladder (more reps,
 * slower reps, partials), and the vest's ceiling, step and spread drive every
 * vest suggestion. Changing one takes effect on the next workout started.
 */
@Composable
private fun EquipmentSection() {
    val context = LocalContext.current
    var eq by remember { mutableStateOf(com.hustlecorex.workout.data.EquipmentPrefs.get(context)) }
    fun save(next: com.hustlecorex.workout.domain.Equipment) {
        eq = next
        com.hustlecorex.workout.data.EquipmentPrefs.set(context, next)
    }
    Panel {
        SectionHeader(
            "Equipment",
            "Your home kit. At the heaviest home dumbbell a lift adds reps, then slows down, instead of stalling. Gym days use the Gym kit below.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(
                value = eq.dumbbellMaxKg,
                onChange = { save(eq.copy(dumbbellMaxKg = it)) },
                step = 1.0,
                label = "Home dumbbell max kg",
                min = 1.0,
                max = 80.0,
                weightMode = true,
                modifier = Modifier.weight(1f),
            )
            NumberField(
                value = eq.vestMaxKg,
                onChange = { save(eq.copy(vestMaxKg = it)) },
                step = 1.0,
                label = "Vest max kg",
                min = 1.0,
                max = 60.0,
                weightMode = true,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(
                value = eq.vestStepKg,
                onChange = { save(eq.copy(vestStepKg = it)) },
                step = 1.0,
                label = "Vest step kg",
                min = 1.0,
                max = 10.0,
                weightMode = true,
                modifier = Modifier.weight(1f),
            )
            NumberField(
                value = eq.vestSpreadKg,
                onChange = { save(eq.copy(vestSpreadKg = it)) },
                step = 1.0,
                label = "Vest spread kg",
                min = 0.0,
                max = 40.0,
                weightMode = true,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Spread: in one session, every vest load stays within this many kilos of the lightest, so the vest is set once.",
            color = Hcx.Muted, fontSize = 12.sp, lineHeight = 16.sp,
        )
    }
    Spacer(Modifier.height(12.dp))
    // v32: the gym's kit. The progression only ever asks for a load that exists.
    Panel {
        SectionHeader(
            "Gym kit",
            "The loads your gym really has. A jump is only suggested onto one of them, and when it is too big a jump the reps keep climbing first.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(
                value = eq.gymDumbbellStepKg,
                onChange = { save(eq.copy(gymDumbbellStepKg = it)) },
                step = 0.5,
                label = "Dumbbell gap kg",
                min = 0.5,
                max = 5.0,
                decimals = true,
                modifier = Modifier.weight(1f),
            )
            NumberField(
                value = eq.gymDumbbellMaxKg,
                onChange = { save(eq.copy(gymDumbbellMaxKg = it)) },
                step = 2.0,
                label = "Heaviest dumbbell kg",
                min = 10.0,
                max = 100.0,
                decimals = false,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(
                value = eq.gymPlateKg,
                onChange = { save(eq.copy(gymPlateKg = it)) },
                step = 0.25,
                label = "Smallest plate kg",
                min = 0.25,
                max = 5.0,
                decimals = true,
                modifier = Modifier.weight(1f),
            )
            NumberField(
                value = eq.cableStepKg,
                onChange = { save(eq.copy(cableStepKg = it)) },
                step = 0.25,
                label = "Cable plate kg",
                min = 0.5,
                max = 10.0,
                decimals = true,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Smallest plate: the belt goes up one plate, the hack squat and Smith one plate a side. Cable plate: used until your log shows a stack's real jump, then the log wins.",
            color = Hcx.Muted, fontSize = 12.sp, lineHeight = 16.sp,
        )
    }
}

/**
 * WHERE THE REMINDER CAN BE SWITCHED OFF BEHIND THE APP'S BACK.
 *
 * Android's two notices (Do Not Disturb swallowing reminders, exact alarms
 * denied) have no iPhone equivalent the app can read. What can silence it on an
 * iPhone is the notification permission (asked once, on first launch) and a
 * Focus that does not allow Workout. Neither is visible to the app, so the
 * screen says where to look, once, in words.
 */
@Composable
private fun NotificationNotice() {
    Spacer(Modifier.height(10.dp))
    Text(
        "No reminder arriving? Check Settings, Notifications, Workout is allowed, and that your morning Focus " +
            "lets Workout through.",
        color = Hcx.Muted,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    )
}

/**
 * THE BODY APP LINK (tape and smart-scale numbers to mikolas-body).
 *
 * Android baked this token in at build time from the gitignored body.properties.
 * An iPhone build has no such file, so it is typed once here and kept in the
 * Keychain, the same way as the Supabase key. Blank token = off.
 */
@Composable
private fun BodyLinkSection() {
    var url by remember { mutableStateOf(BodySync.url()) }
    var token by remember { mutableStateOf(BodySync.token()) }
    var saved by remember { mutableStateOf<String?>(null) }
    Panel {
        SectionHeader(
            "Body app",
            "Sends the tape measurements and the smart-scale readings to the Body page of Personal OS.",
        )
        LabeledField(
            label = "Body app URL",
            value = url,
            onChange = { url = it; saved = null },
            placeholder = BodySync.DEFAULT_URL,
            keyboardType = KeyboardType.Uri,
        )
        Spacer(Modifier.height(10.dp))
        LabeledField(
            label = "Body sync token",
            value = token,
            onChange = { token = it; saved = null },
            placeholder = "Paste the token for /api/body/sync",
            keyboardType = KeyboardType.Text,
        )
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            "Save",
            onClick = {
                BodySync.save(url, token)
                url = BodySync.url()
                token = BodySync.token()
                saved = if (BodySync.configured) "Saved. Tape and scale numbers go to the Body app from now on." else "Saved. Off until a token is filled in."
            },
            modifier = Modifier.fillMaxWidth(),
        )
        saved?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Hcx.Success, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

/**
 * THE SYNC SECTION.
 *
 * It exists because 43 real sessions were sitting in the dashboard database
 * while this phone said "First time - set a baseline" on every exercise. The
 * credentials are typed in here rather than shipped in the build for one
 * reason: a key in a repo is permanent and git history cannot be withdrawn.
 * SyncConfig carries the full argument.
 *
 * SAME HOUSE PATTERN AS THE TWO NOTICES ABOVE. State what is actually true, in
 * words, and put the thing that fixes it next to it. The specific failure this
 * guards against is a sync that quietly does nothing - a wrong key, a paused
 * project, a phone offline for a week - while the history screen looks merely
 * empty. An empty history and a broken connection must never look the same.
 */
@Composable
private fun SyncSection(repo: WorkoutRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var state by remember { mutableStateOf(SyncConfig.state(context)) }
    var url by remember { mutableStateOf(state.baseUrl) }
    var key by remember { mutableStateOf(state.anonKey) }
    var busy by remember { mutableStateOf(false) }

    // What the LAST action on this screen said, which is not the same as the
    // stored state: a save rejected for a bad URL never reaches storage, so it
    // has nowhere else to be reported.
    var notice by remember { mutableStateOf<String?>(null) }
    var noticeBad by remember { mutableStateOf(false) }

    Panel {
        SectionHeader(
            "Sync",
            "Pulls your training history out of the dashboard database, and sends sessions " +
                "logged on this phone back up.",
        )

        SyncStatus(state)

        Spacer(Modifier.height(12.dp))

        LabeledField(
            label = "Project URL",
            value = url,
            onChange = { url = it; notice = null },
            placeholder = "https://yourproject.supabase.co",
            keyboardType = KeyboardType.Uri,
        )

        Spacer(Modifier.height(10.dp))

        LabeledField(
            label = "Anon public key",
            value = key,
            onChange = { key = it; notice = null },
            placeholder = "Paste the anon public key from the project API settings",
            keyboardType = KeyboardType.Text,
            maxLines = 3,
        )

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(
                "Save",
                onClick = {
                    // Normalised BEFORE it is stored, so a trailing slash or a
                    // "/rest/v1" left on the end is fixed once here rather than
                    // producing a doubled path on every request from now on.
                    val cleaned = runCatching { SupabaseClient.normaliseBaseUrl(url) }
                    val problem = cleaned.exceptionOrNull()
                    when {
                        problem is SyncError -> {
                            notice = problem.text
                            noticeBad = true
                        }
                        key.trim().isEmpty() -> {
                            notice = "The key is empty. Copy the anon public key out of the " +
                                "Supabase project API settings and paste it in."
                            noticeBad = true
                        }
                        else -> {
                            val normalised = cleaned.getOrDefault(url.trim())
                            SyncConfig.save(context, normalised, key)
                            url = normalised
                            state = SyncConfig.state(context)
                            notice = "Saved. Hit Sync now to pull the history in."
                            noticeBad = false
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.weight(1f),
            )
            GhostButton(
                if (busy) "Syncing" else "Sync now",
                onClick = {
                    busy = true
                    notice = null
                    // The screen's own scope, and that is only safe because every
                    // step of the sync is idempotent on the row id. Backing out
                    // mid-sync cancels it between two upserts at worst, and the
                    // next run redoes exactly those rows rather than duplicating
                    // them. The LAUNCH sync is the one that has to outlive a
                    // screen, and it runs on AppScope.io instead.
                    scope.launch {
                        val result = repo.sync()
                        state = SyncConfig.state(context)
                        notice = result.message
                        noticeBad = result is SyncResult.Failed ||
                            (result is SyncResult.Ok && result.pushError != null)
                        busy = false
                    }
                },
                enabled = !busy,
                color = Hcx.Primary,
                modifier = Modifier.weight(1f),
            )
        }

        notice?.let { message ->
            Spacer(Modifier.height(10.dp))
            val tint = if (noticeBad) Hcx.Warning else Hcx.Success
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.10f))
                    .padding(12.dp),
            ) {
                Text(message, color = tint, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

/**
 * The connection in words, with nothing implied.
 *
 * The never-a-fake-zero rule applies here as much as it does to a metric: a
 * phone that has never synced says never, not "0 sessions pulled", because
 * those two read the same and mean completely different things.
 */
@Composable
private fun SyncStatus(state: SyncState) {
    Well {
        if (!state.configured) {
            Text(
                "Not connected",
                color = Hcx.Muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Nothing is being sent anywhere and nothing is being read. Your training is all " +
                    "on this phone, which is how the app works with no signal. Fill in both " +
                    "fields below to mirror it with the dashboard.",
                color = Hcx.Muted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            return@Well
        }

        Text(
            "Connected to " + hostOf(state.baseUrl),
            color = Hcx.Success,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (state.lastSyncAt <= 0L) {
                "Never synced yet."
            } else {
                val pulled = if (state.lastPulled == 1) {
                    "1 session"
                } else {
                    state.lastPulled.toString() + " sessions"
                }
                val up = if (state.lastPushed > 0) {
                    ", " + state.lastPushed + " went up."
                } else {
                    "."
                }
                "Last synced " + stamp(state.lastSyncAt) + ". " + pulled + " came down" + up
            },
            color = Hcx.Muted,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )

        state.lastError?.let { error ->
            Spacer(Modifier.height(8.dp))
            Text(
                "The last attempt failed",
                color = Hcx.Warning,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            Text(error, color = Hcx.Warning, fontSize = 12.sp, lineHeight = 17.sp)
        }

        if (!state.encrypted) {
            // Stated rather than hidden. The key is already public - it ships in
            // the web bundle - so this is not a leak, but it is a fact about
            // this phone and he is the only one who can decide it is acceptable.
            Spacer(Modifier.height(8.dp))
            Text(
                "This phone's secure storage refused the key, so the URL and key " +
                    "are stored in plain app-private storage instead. Sync still works.",
                color = Hcx.Muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

/** Host only. The full URL wraps onto three lines on a phone. */
private fun hostOf(raw: String): String = raw
    .removePrefix("https://")
    .removePrefix("http://")
    .trimEnd('/')

/**
 * LOCAL time, English month names and ASCII digits, "5 Nov at 07:03".
 *
 * A UTC stamp would read as an hour or two off for no visible reason, and the
 * device locale is what turns a date into Arabic-Indic digits on a phone set
 * to one. Android wrote this with SimpleDateFormat("d MMM 'at' HH:mm", Locale.US).
 */
private fun stamp(millis: Long): String {
    val c = Calendar.getInstance()
    c.timeInMillis = millis
    return c.get(Calendar.DAY_OF_MONTH).toString() + " " + STAMP_MONTHS[c.get(Calendar.MONTH)] + " at " +
        "%02d:%02d".format(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
}

private val STAMP_MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/**
 * A plain text field, built here rather than added to the kit.
 *
 * The kit deliberately has no text field: the whole app is built around
 * NumberField because typing is the wrong interaction in a gym. These two are
 * the exception that proves it - typed once ever, and the only free text the
 * app asks for.
 */
@Composable
private fun LabeledField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    maxLines: Int = 1,
) {
    Column {
        Text(
            label.uppercase(),
            color = Hcx.Muted,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Hcx.Background)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = Hcx.Foreground, fontSize = 13.sp),
                cursorBrush = SolidColor(Hcx.Primary),
                singleLine = maxLines == 1,
                maxLines = maxLines,
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    // A key is case-sensitive base64 and a URL is a URL.
                    // Autocorrect on either one corrupts it silently.
                    autoCorrectEnabled = false,
                ),
                decorationBox = { inner ->
                    if (value.isEmpty()) {
                        Text(placeholder, color = Hcx.Muted, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                    inner()
                },
            )
        }
    }
}

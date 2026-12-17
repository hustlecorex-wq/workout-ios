package com.hustlecorex.workout.data

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.data.db.ActivityTemplateEntity
import com.hustlecorex.workout.data.db.CompletionEntity
import com.hustlecorex.workout.data.db.Converters
import com.hustlecorex.workout.data.db.LiveSessionEntity
import com.hustlecorex.workout.data.db.ProgramEntity
import com.hustlecorex.workout.data.db.RopeSessionEntity
import com.hustlecorex.workout.data.db.RopeSkillEntity
import com.hustlecorex.workout.data.db.RunEntity
import com.hustlecorex.workout.data.db.WorkoutDatabase
import com.hustlecorex.workout.data.db.toDomain
import com.hustlecorex.workout.data.db.toEntity
import com.hustlecorex.workout.data.sync.SyncConfig
import com.hustlecorex.workout.data.sync.SyncResult
import com.hustlecorex.workout.data.sync.WorkoutSync
import com.hustlecorex.workout.domain.*
import com.hustlecorex.workout.data.sync.Outbox
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.concurrent.atomics.AtomicBoolean
import com.hustlecorex.workout.platform.uriEncode
import com.hustlecorex.workout.platform.Calendar
import com.hustlecorex.workout.platform.System

/**
 * THE ONLY THING THE UI TALKS TO.
 *
 * Every read is a Flow off Room, so a screen renders from disk on the first
 * frame and never has a loading state that depends on a radio. Every write goes
 * to disk before it goes anywhere else. There is no network in this file at
 * all, and that is the product decision, not an unfinished part of it: the gym
 * has no signal, so the phone has to be the source of truth rather than a cache
 * in front of one.
 *
 * The domain package is wildcard-imported. That is deliberate - the training
 * logic lives in four files owned elsewhere (Program, Progression,
 * SessionLogic, Prs) and pinning each symbol by name here would mean this file
 * fails to compile every time one of them moves a function between them.
 *
 * THE ONE EXCEPTION TO "NO NETWORK IN THIS FILE" is sync(), added when the 43
 * sessions already on the server turned out to be invisible to this phone. It
 * does not change the rule above: nothing READS through the network, every
 * screen still renders off Room, and a sync that fails costs nothing but a
 * message. `appContext` is nullable and defaulted so the construction site does
 * not have to change to compile - a repository built without it simply reports
 * that sync is not available rather than failing at the call.
 */
class WorkoutRepository(
    private val db: WorkoutDatabase,
    private val appContext: Context? = null,
) {

    private val logDao = db.sessionLogs()
    private val templateDao = db.templates()
    private val completionDao = db.completions()
    private val runDao = db.runs()
    private val ropeDao = db.ropeSessions()
    private val skillDao = db.ropeSkills()
    private val programDao = db.program()
    private val liveDao = db.liveSession()

    // ─── The program ──────────────────────────────────────────────────────

    /**
     * Built ONCE and reused, never per emission.
     *
     * buildDefaultProgram() anchors cycleStartDate to the moment it is called,
     * and the active phase is derived from that anchor. Calling it inside the
     * map would re-anchor the cycle on every emission, so week 3 of build would
     * flicker back to week 1 whenever any unrelated row changed.
     */
    private val defaultProgram: WorkoutProgram by lazy {
        buildDefaultProgram(System.currentTimeMillis())
    }

    /**
     * Falls back to the default program rather than emitting null, so nothing
     * downstream has to carry a "no program yet" branch. A row that fails to
     * decode takes the same path as no row at all: a corrupt blob must not cost
     * the user the ability to train today.
     */
    fun program(): Flow<WorkoutProgram> = programDao.observe().map { rows ->
        rows.firstOrNull()?.let { Converters.decodeProgram(it.programJson) } ?: defaultProgram
    }

    suspend fun programOnce(): WorkoutProgram =
        programDao.getOnce()?.let { Converters.decodeProgram(it.programJson) } ?: defaultProgram

    suspend fun saveProgram(program: WorkoutProgram) {
        programDao.upsert(
            ProgramEntity(
                programJson = Converters.encodeProgram(program),
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    /**
     * First-run setup. Idempotent, so it is safe to call on every launch.
     *
     * The week and the rope ladder are seeded here as well as the program,
     * because a fresh install with an empty week tracker reads as broken rather
     * than as new - and the 7am notification's "also due" list would be empty on
     * day one, which is the day it most needs to say something.
     */
    suspend fun ensureSeeded() {
        val existing = programDao.getOnce()?.let { Converters.decodeProgram(it.programJson) }
        var weekReplaced = false
        if (existing == null) {
            saveProgram(buildDefaultProgram(System.currentTimeMillis()))
        } else if (existing.version < PROGRAM_VERSION) {
            // A revised plan. Rebuild from the current BUILD_DAYS, keeping only
            // what is genuinely his: the cycle clock, a pinned phase, his notes
            // and which days are ticked. The week tracker (rope, Muay Thai,
            // neck) changed too, so it gets replaced alongside it rather than
            // through the idempotent path below, which is a no-op once any row
            // already exists.
            saveProgram(normalizeProgram(existing))
            seedWeek(replace = true)
            weekReplaced = true
        }
        if (!weekReplaced) seedWeek(replace = false)
        seedRopeSkills()

        // THE LAUNCH SYNC HANGS OFF HERE because this is the one call the app
        // already makes exactly once per launch, before any screen has read the
        // history. It does not block: syncOnLaunch() hands the work to
        // AppScope.io and returns immediately, so a phone with no signal costs
        // nothing and a phone with signal has the 43 sessions by the time the
        // second screen is opened.
        syncOnLaunch()
    }

    // ─── The lifting log ──────────────────────────────────────────────────

    fun logs(): Flow<List<ActivityLog>> =
        logDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    fun logsSince(from: String): Flow<List<ActivityLog>> =
        logDao.observeSince(from).map { rows -> rows.map { it.toDomain() } }

    suspend fun logsOnce(): List<ActivityLog> = logDao.allOnce().map { it.toDomain() }

    /** Insert or overwrite by id. Re-saving the same log is an edit, never a duplicate. */
    suspend fun saveLog(log: ActivityLog) {
        logDao.upsert(log.toEntity())
        appContext?.let { TickBridge.push(it, this) }
    }

    /**
     * A row that came DOWN from the server, born synced.
     *
     * saveLog() cannot be reused for this: it writes synced = false, which would
     * make the next sync push the entire pulled history straight back up and
     * then do it again on every launch after that.
     */
    suspend fun saveSyncedLog(log: ActivityLog) = logDao.upsert(log.toEntity(synced = true))

    /**
     * Deletes a session here AND on the dashboard when sync is set up.
     *
     * The id is queued BEFORE the local delete, so a pull that lands between
     * the two already finds it held back and cannot write the row back. The
     * server delete then runs in the background, and anything it cannot finish
     * (no signal) stays queued for the next sync.
     */
    suspend fun deleteLog(id: String) {
        val ctx = appContext
        val mirrored = ctx != null && SyncConfig.isConfigured(ctx)
        if (mirrored) SyncConfig.addPendingDelete(ctx!!, id)
        logDao.delete(id)
        if (mirrored) AppScope.io.launch { runCatching { WorkoutSync.flushDeletesNow(ctx!!) } }
    }

    /** Everything still owed to the server. WorkoutSync.push() is what drains it. */
    suspend fun unsyncedLogs(): List<ActivityLog> = logDao.unsyncedOnce().map { it.toDomain() }

    suspend fun markLogSynced(id: String) = logDao.markSynced(id)

    // ─── Sync ─────────────────────────────────────────────────────────────

    /**
     * Set once per process, not per call. Two screens and the launch trigger can
     * all ask, and a second sync adds nothing the first is not already doing.
     */
    private val launchSyncStarted = AtomicBoolean(false)
    private val hubLaunchStarted = AtomicBoolean(false)

    /**
     * Push what is owed, then pull the server's history in. Merges, never wipes.
     *
     * Safe to call from anywhere: it never throws, and everything it could have
     * gone wrong with comes back inside the result in words. See WorkoutSync for
     * the push-before-pull ordering and why a failed push still lets the pull
     * through.
     */
    suspend fun sync(): SyncResult {
        val context = appContext ?: return SyncResult.Failed(
            "Sync is not wired up in this build. Nothing is lost - the app is fully local.",
        )
        return WorkoutSync.run(context, this).also { runCatching { adoptCyclePositionOnce(context) } }
    }

    /** True when a URL and a key have been saved. Nothing else should read the prefs. */
    fun syncConfigured(): Boolean = appContext?.let { SyncConfig.isConfigured(it) } ?: false

    /**
     * FIRE AND FORGET, ONCE PER LAUNCH.
     *
     * On AppScope.io rather than a screen's scope, because a sync that starts
     * when the app opens and is cancelled two seconds later when the user
     * navigates is worse than no sync: it can have pushed half a backlog and
     * marked none of it. AppScope lives as long as the process.
     *
     * Unconfigured is a silent no-op. An app with no key must behave exactly as
     * it did before sync existed, which means no network call and no nagging.
     */
    fun syncOnLaunch() {
        val context = appContext ?: return
        // The dashboard API half (ticks, weights, rope skills, photos) needs no
        // key, so it runs even when the Supabase mirror is not configured.
        if (hubLaunchStarted.compareAndSet(false, true)) {
            AppScope.io.launch {
                BodyStore.load(context)
                runCatching { backfillCompletionsOnce(context) }
                runCatching { Outbox.flush(context) }
                runCatching { BodyStore.refresh(context) }
                TickBridge.push(context, this@WorkoutRepository)
                BodySync.push(context)
            }
        }
        if (!SyncConfig.isConfigured(context)) return
        if (!launchSyncStarted.compareAndSet(false, true)) return
        AppScope.io.launch {
            // The result is deliberately dropped. It is already recorded in
            // SyncConfig for the Settings screen to read, and there is no screen
            // on launch that should be interrupted to report a sync.
            runCatching { WorkoutSync.run(context, this@WorkoutRepository) }
            runCatching { adoptCyclePositionOnce(context) }
        }
    }

    /**
     * BACK TO THE FRONT. syncOnLaunch() runs once per process and the iPhone keeps the process
     * for days, while other apps write meanwhile: Morning Focus saves the morning weight straight
     * to the server. So the dashboard half is pulled again every time the app is opened.
     */
    fun pullOnForeground() {
        val context = appContext ?: return
        AppScope.io.launch {
            BodyStore.load(context)
            runCatching { Outbox.flush(context) }
            runCatching { BodyStore.refresh(context) }
            TickBridge.push(context, this@WorkoutRepository)
        }
    }

    /**
     * A FRESH INSTALL PICKS UP THE CYCLE WHERE THE OTHER PHONE IS.
     *
     * The week counter runs from program.cycleStartDate, which never leaves the phone. A new
     * install seeded it to the day it was first opened, so the iPhone read "week 1 of 5,
     * cycle 1" while the Android phone was in week 4 of cycle 2. Every synced session carries
     * its weekInCycle and cycleNumber, so once the first pull has landed the start date is
     * set from the newest of them.
     *
     * Once per install. After that this phone keeps its own clock, and a cycle restarted by
     * hand is not undone by older history on the next sync.
     */
    private suspend fun adoptCyclePositionOnce(context: Context) {
        val prefs = context.getSharedPreferences(CYCLE_PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(CYCLE_ADOPTED, false)) return
        val newest = logsOnce()
            .filter { it.weekInCycle != null && it.cycleNumber != null }
            .maxByOrNull { it.date }
            ?: return // nothing pulled yet: try again after the next sync
        val day = calOfIso(newest.date) ?: return
        val program = programOnce()
        val start = cycleStartFor(day.timeInMillis, newest.weekInCycle!!, newest.cycleNumber!!)
        if (start != program.cycleStartDate) saveProgram(program.copy(cycleStartDate = start))
        prefs.edit().putBoolean(CYCLE_ADOPTED, true).apply()
    }

    // ─── The live session ─────────────────────────────────────────────────

    /**
     * A session already past MAX_SESSION_MS is suppressed here rather than
     * emitted. It is not a workout in progress any more, it is a recovery job,
     * and letting the UI resume it would put two writers on the same row while
     * recoverLiveSession() is closing it out.
     */
    fun liveSession(): Flow<ActiveSession?> = liveDao.observe().map { rows ->
        val session = rows.firstOrNull()?.let { Converters.decodeSession(it.sessionJson) }
        when {
            session == null -> null
            System.currentTimeMillis() - session.startedAt >= MAX_SESSION_MS -> null
            else -> session
        }
    }

    /** Null clears the row. Called on every set, not on the way out - see LiveSessionEntity. */
    suspend fun saveLiveSession(session: ActiveSession?) {
        if (session == null) {
            liveDao.clear()
            return
        }
        liveDao.upsert(
            LiveSessionEntity(
                sessionJson = Converters.encodeSession(session),
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    /**
     * STALE-SESSION RECOVERY. Call this once on launch, before anything else
     * reads the live session.
     *
     * The failure it exists for: a session is started, the phone goes in a
     * pocket, and the app is next opened the following evening. Resuming that
     * as a live workout would append tonight's sets to yesterday's session and
     * log the whole thing against today, which corrupts both days at once. So
     * past MAX_SESSION_MS the session is closed on the spot:
     *
     *   - duration is 90 minutes, not the real wall-clock gap. The gap is
     *     however long the phone sat in a pocket and is not a number about
     *     training. 90 is the cap a normal session would have hit anyway.
     *   - the log is dated to THE DAY IT STARTED, never today. session.date is
     *     set at startDay and already holds that day (it also holds the right
     *     answer for a catch-up session logged against an earlier date), with
     *     isoOf(startedAt) as the fallback for a session written before that
     *     field existed. Dating it today is the specific bug this prevents.
     *   - a session with nothing logged is discarded in silence. There is
     *     nothing to tell the user and an empty log is worse than no log.
     *
     * The result says which of those happened so the UI can say so out loud. A
     * session that closes itself with no explanation reads as lost data.
     */
    suspend fun recoverLiveSession(nowMs: Long = System.currentTimeMillis()): SessionRecovery {
        val row = liveDao.getOnce() ?: return SessionRecovery.None
        val session = Converters.decodeSession(row.sessionJson)
        if (session == null) {
            // Unreadable. Clearing it is the only move that does not leave the
            // app failing the same way on every launch from here on.
            liveDao.clear()
            return SessionRecovery.None
        }
        if (nowMs - session.startedAt < MAX_SESSION_MS) return SessionRecovery.Resumed(session)

        val closed = finishSession(session, nowMs, ::eid)
        liveDao.clear()
        if (closed == null) return SessionRecovery.Discarded(session.title)

        // finishSession dates the log `session.date ?: todayISO()`, and todayISO
        // at RECOVERY time is the wrong day by definition here. The override is
        // the whole point of this branch.
        val log = closed.copy(
            date = session.date ?: isoOf(session.startedAt),
            duration = MAX_SESSION_MINUTES,
        )
        logDao.upsert(log.toEntity())
        return SessionRecovery.ForceClosed(log)
    }

    // ─── Starting a day ───────────────────────────────────────────────────

    /**
     * Builds the session for one planned day and stores it as the live session.
     *
     * `forDate` is the day this gets logged AGAINST. It defaults to today and is
     * only ever different when a missed day is being caught up from the tracker,
     * which is exactly when writing it to today would corrupt the history it is
     * meant to repair.
     *
     * BOTH LOAD MODES ARE PRECOMPUTED into byMode, the same as the dashboard
     * does. The mode toggle then has nothing to work out at tap time: the
     * numbers for the mode being switched to are the ones that mode actually
     * produced last time. Computing the other mode lazily on tap means a lookup
     * over the whole history on the main thread, mid-set.
     *
     * A rest day builds an empty session rather than throwing. Callers should
     * check DayPlan.isRest first, but a caller that does not gets something
     * harmless rather than a crash on the one screen that must never crash.
     */
    suspend fun startDay(
        program: WorkoutProgram,
        phase: PhaseKey,
        dayKey: DayKey,
        forDate: String? = null,
        venue: Venue = Venue.GYM,
    ): ActiveSession {
        val session = buildSession(program, phase, dayKey, forDate, venue = venue)
        // Persisted immediately rather than on the first logged set. A session
        // that only exists in memory until something is written is exactly the
        // one lost when the app is killed while the first exercise is being read.
        saveLiveSession(session)
        return session
    }

    /**
     * Saves the session's current exercise order as that workout's order, so
     * every later session of it opens the same way. Keyed by the day TITLE.
     * Routines (neck, mobility) are never saved: those follow their script.
     */
    suspend fun saveExerciseOrder(session: ActiveSession) {
        if (session.routineId != null) return
        val program = programOnce()
        val order = session.exercises.map { norm(it.planName ?: it.name) }
        saveProgram(program.copy(exerciseOrder = program.exerciseOrder + (norm(session.title) to order)))
    }

    /**
     * REBUILDS A LIVE SESSION THAT AN OLDER RULE BUILT, if nothing is logged in it.
     *
     * The one real case: a workout opened on the previous build, still sitting
     * at 0 sets, carries that build's suggestions (18.5 kg jumps, a weighted
     * Ring Dip with no load). Everything but the numbers is kept: when it
     * started, which day it is logged against, the phase. A session with even
     * one logged set is never touched, because those numbers really happened.
     */
    suspend fun refreshUntouchedLiveSession(): Boolean {
        val row = liveDao.getOnce() ?: return false
        val live = Converters.decodeSession(row.sessionJson) ?: return false
        if (live.ruleVersion >= SUGGESTION_RULE_VERSION) return false
        if (live.exercises.any { ex -> ex.sets.any { it.done } }) return false
        if (System.currentTimeMillis() - live.startedAt >= MAX_SESSION_MS) return false
        // The session keeps the DAY it was opened as, found by title. A plan
        // revision that moves days around (v10 moved Full Body from Saturday
        // to Sunday) must not turn an open Full Body into whatever Saturday
        // is now.
        val program = programOnce()
        val plan = program.phases[live.phase]
        // v21: a home session's title is its twin's, so both sets of days are searched.
        val dayKey = (plan?.days?.values.orEmpty() + plan?.homeDays?.values.orEmpty())
            .firstOrNull { norm(it.title) == norm(live.title) }?.key
            ?: live.dayKey
        val fresh = buildSession(
            program, live.phase, dayKey, live.date,
            routine = routineById(live.routineId),
            venue = live.venue,
        ).copy(activityRefId = live.activityRefId)
        saveLiveSession(fresh.copy(startedAt = live.startedAt, date = live.date ?: fresh.date))
        return true
    }

    /**
     * MOVES THE OPEN WORKOUT TO THE OTHER VENUE, for the Gym / Home switch on
     * Home. Only a lifting session with nothing logged is rebuilt: a logged set
     * really happened where it happened. Returns false when there is nothing it
     * may rebuild, and the caller says why.
     */
    suspend fun switchLiveVenue(venue: Venue): Boolean {
        val row = liveDao.getOnce() ?: return false
        val live = Converters.decodeSession(row.sessionJson) ?: return false
        if (live.routineId != null || live.venue == venue) return false
        if (live.exercises.any { ex -> ex.sets.any { it.done } }) return false
        val fresh = buildSession(programOnce(), live.phase, live.dayKey, live.date, venue = venue)
        saveLiveSession(fresh.copy(startedAt = live.startedAt, date = live.date ?: fresh.date))
        return true
    }

    private suspend fun buildSession(
        program: WorkoutProgram,
        phase: PhaseKey,
        dayKey: DayKey,
        forDate: String?,
        routine: Routine? = null,
        venue: Venue = Venue.GYM,
    ): ActiveSession {
        val info = runCatching { getActivePhase(program, System.currentTimeMillis()) }.getOrNull()
        // A routine (neck, mobility) is the same wherever it is done.
        val where = if (routine != null) Venue.GYM else venue
        val day = if (routine != null) {
            DayPlan(key = dayKey, title = routine.title, focus = routine.focus, exercises = routine.exercises)
        } else {
            // Through dayFor, so the last build week's Wednesday is the max test.
            // The week is the one stored on the session, so rebuildAtLevel reads
            // the same day back.
            dayFor(program, phase, dayKey, info?.weekInCycle ?: 1, where)
                ?: DayPlan(key = dayKey, title = dayKey.long, rest = true)
        }

        val history = logsOnce()
        val ctx = buildContext(program, phase, day.title, dayKey, history, where)

        // A routine keeps its own order. A lifting day uses the order he saved.
        val planned = if (routine != null) day.exercises else orderedExercises(program, day)
        val exercises = applyVestSpread(planned.map { p -> buildSessionExercise(program, p, ctx) }, ctx.equipment)

        val session = ActiveSession(
            phase = phase,
            dayKey = dayKey,
            title = day.title,
            focus = day.focus,
            startedAt = System.currentTimeMillis(),
            date = forDate ?: todayISO(),
            exercises = exercises,
            // Taken from the ACTIVE phase even when a different phase was
            // picked by hand, matching the dashboard. The week counter
            // describes where the cycle is, not which day was tapped.
            weekInPhase = info?.weekInPhase ?: 1,
            totalInPhase = info?.totalInPhase ?: (program.phases[phase]?.weeks ?: 1),
            weekInCycle = info?.weekInCycle ?: 1,
            cycleNumber = info?.cycleNumber ?: 1,
            ruleVersion = SUGGESTION_RULE_VERSION,
            routineId = routine?.id,
            venue = where,
        )
        return session
    }

    /** Everything the per-exercise build reads, computed once per session. */
    private class BuildContext(
        val last: Map<String, LastUsed>,
        val logs: List<ActivityLog>,
        val deload: Boolean,
        val equipment: Equipment,
    )

    /**
     * His kit, from Settings, at a venue. Settings describe the home kit (the
     * 16 kg pair). At the gym the dumbbells are uncapped in 2 kg steps.
     */
    fun equipment(venue: Venue = Venue.HOME): Equipment =
        (appContext?.let { EquipmentPrefs.get(it) } ?: Equipment()).at(venue)

    private fun buildContext(
        program: WorkoutProgram,
        phase: PhaseKey,
        title: String,
        dayKey: DayKey,
        history: List<ActivityLog>,
        venue: Venue,
    ): BuildContext {
        // The bodyweight maths uses his latest weigh-in, not an assumed 80 kg.
        appContext?.let { BodyStore.load(it) }
        BodyStore.latestWeight()?.takeIf { it in 40.0..200.0 }?.let { BodyMass.kg = it }
        return buildContextWith(program, phase, title, dayKey, history, venue)
    }

    private fun buildContextWith(
        program: WorkoutProgram,
        phase: PhaseKey,
        title: String,
        dayKey: DayKey,
        history: List<ActivityLog>,
        venue: Venue,
    ): BuildContext = BuildContext(
        last = buildLastUsedMap(
            history, dayKey,
            wantedTitle = title,
            sharedNames = sharedAcrossDays(program, venue),
            fatiguedIds = fatiguedLogIds(history),
        ),
        logs = history,
        deload = phase == PhaseKey.DELOAD,
        equipment = equipment(venue),
    )

    /**
     * THE VEST IS SET ONCE PER SESSION. Every vest move progresses on its own
     * (no waiting for the weaker one), but within one session the loads stay
     * within vestSpreadKg (10 kg) of the lightest, so the vest is not being
     * re-plated between exercises. A move held back by this says so.
     */
    private fun applyVestSpread(list: List<SessionExercise>, eq: Equipment): List<SessionExercise> {
        fun load(e: SessionExercise) = e.sets.firstOrNull()?.weight ?: 0.0
        val vest = list.withIndex().filter { (_, e) ->
            implementOf(e.name) == Implement.VEST && e.mode == LoadMode.WEIGHTED && load(e) > 0.0
        }
        if (vest.size < 2) return list
        val lightest = vest.minBy { load(it.value) }.value
        val ceiling = load(lightest) + eq.vestSpreadKg
        val held = vest.map { it.index }.toSet()
        return list.mapIndexed { i, e ->
            if (i !in held || load(e) <= ceiling) e
            else e.copy(
                sets = e.sets.map { s -> if (s.done) s else s.copy(weight = ceiling) },
                shared = "Vest held at ${kg(ceiling)} kg, within ${kg(eq.vestSpreadKg)} kg of ${lightest.name}",
            )
        }
    }

    /**
     * A short routine (neck, mobility) as the live session, started from its
     * week-tracker item. Finishing it ticks that item for `forDate`.
     */
    suspend fun startRoutine(
        routine: Routine,
        activityRefId: String?,
        forDate: String? = null,
    ): ActiveSession {
        val program = programOnce()
        val info = getActivePhase(program, System.currentTimeMillis())
        val session = buildSession(program, info.phase, todayDayKey(), forDate, routine = routine)
            .copy(activityRefId = activityRefId)
        saveLiveSession(session)
        return session
    }

    /**
     * One exercise of the live session rebuilt at a chosen ladder level, for
     * the level picker in the runner. Null when the exercise cannot be found in
     * the plan any more.
     */
    suspend fun rebuildAtLevel(session: ActiveSession, index: Int, level: Int): SessionExercise? {
        val ex = session.exercises.getOrNull(index) ?: return null
        val program = programOnce()
        val routine = routineById(session.routineId)
        val planned = (routine?.exercises ?: dayFor(program, session.phase, session.dayKey, session.weekInCycle, session.venue)?.exercises.orEmpty())
            .firstOrNull { it.id == ex.planId }
            ?: return null
        val title = routine?.title ?: session.title
        val ctx = buildContext(program, session.phase, title, session.dayKey, logsOnce(), session.venue)
        return buildSessionExercise(program, planned, ctx, forcedLevel = level)
    }

    /**
     * REPLACE (v24): swaps one exercise of the live session to its stand-in when
     * the cables or the machine are taken, or back to the plan's lift. Same sets,
     * reps, rest and effort as the plan slot; the load comes from the stand-in's
     * own history. Null when nothing can be swapped or a set is already logged.
     */
    suspend fun swapExercise(session: ActiveSession, index: Int): SessionExercise? {
        val ex = session.exercises.getOrNull(index) ?: return null
        if (ex.sets.any { it.done } || session.routineId != null) return null
        val target = swapTarget(ex.name, ex.planName) ?: return null
        val program = programOnce()
        val planned = dayFor(program, session.phase, session.dayKey, session.weekInCycle, session.venue)
            ?.exercises?.firstOrNull { it.id == ex.planId } ?: return null
        val back = norm(target) == norm(planned.name)
        val p = if (back) planned else planned.copy(name = target, note = swapOf(planned.name)?.cue ?: planned.note)
        val ctx = buildContext(program, session.phase, session.title, session.dayKey, logsOnce(), session.venue)
        val built = buildSessionExercise(program, p, ctx)
        // planName keeps the slot's own name, so the saved order and the swap
        // back still know which plan lift this is.
        return built.copy(planId = planned.id, planName = if (back) null else planned.name)
    }

    private fun buildSessionExercise(
        program: WorkoutProgram,
        p: PlannedExercise,
        ctx: BuildContext,
        forcedLevel: Int? = null,
    ): SessionExercise {
        val last = ctx.last
        val rx = prescribe(program, p, ctx.logs, todayISO(), ctx.deload, forcedLevel, ctx.equipment)
        if (rx != null) return fromPrescription(program, p, rx, last, ctx)

        var byMode = LoadMode.entries.associateWith { mode -> buildModeRef(p, mode, last, ctx) }
        val ref0 = byMode[LoadMode.WEIGHTED]
        val ref1 = byMode[LoadMode.BODYWEIGHT]
        // START IN THE MODE IT WAS ACTUALLY LAST DONE IN, not the plan's flag.
        // Ring Dip is programmed weighted and has only ever been done
        // bodyweight, so the flag opened it on "pick a load" with no history
        // while real rep numbers sat one toggle away. The plan flag only
        // decides when neither mode has history, or for holds and warm-ups
        // where there is nothing to switch.
        val wDate = ref0?.prevDate
        val bDate = ref1?.prevDate
        // A machine is only ever picked by hand, so once it has history it is
        // what he uses for this lift. It wins a tie: a session switched to the
        // machine part-way was switched on purpose.
        val mDate = byMode[LoadMode.MACHINE]?.prevDate?.takeIf { canUseMachine(p) }
        var mode = when {
            p.kind == ExerciseKind.WARMUP ->
                if (p.weighted) LoadMode.WEIGHTED else LoadMode.BODYWEIGHT
            mDate != null && mDate >= (wDate ?: "") && mDate >= (bDate ?: "") -> LoadMode.MACHINE
            wDate != null && bDate != null ->
                if (wDate >= bDate) LoadMode.WEIGHTED else LoadMode.BODYWEIGHT
            wDate != null -> LoadMode.WEIGHTED
            bDate != null -> LoadMode.BODYWEIGHT
            else -> if (p.weighted && !p.timed) LoadMode.WEIGHTED else LoadMode.BODYWEIGHT
        }
        // The rule can ask for the other mode: bodyweight at the top of the
        // range puts the vest on, a hold past its ceiling takes a plate, a new
        // rep range can take the load off. Those suggestions move with it.
        val wants = byMode[mode]?.suggestions?.firstOrNull()?.mode
        if (wants != null && wants != mode) {
            val moved = byMode.getValue(mode).suggestions
            byMode = byMode + (wants to (byMode[wants] ?: ModeRef()).copy(suggestions = moved))
            mode = wants
        }
        val ref = byMode[mode] ?: ModeRef()

        return SessionExercise(
            planId = p.id,
            name = p.name,
            reps = p.reps,
            note = p.note,
            myNote = program.exerciseNotes[norm(p.name)],
            kind = p.kind,
            weighted = mode == LoadMode.WEIGHTED,
            machine = mode == LoadMode.MACHINE,
            canUseMachine = canUseMachine(p),
            timed = p.timed,
            rest = p.rest,
            ssGroup = p.ssGroup,
            ssRest = p.ssRest,
            // A warm-up has no load to add. A hold only when it can take a plate.
            canSwitchMode = p.kind != ExerciseKind.WARMUP && (!p.timed || norm(p.name) == "deadhang"),
            byMode = byMode,
            sets = ref.suggestions.map { s ->
                SetEntry(
                    reps = s.reps,
                    // Bodyweight means the weight field is not just empty, it is
                    // meaningless. Seeding it with a suggestion would log added
                    // load that was never on the bar.
                    weight = if (mode != LoadMode.BODYWEIGHT) s.weight else 0.0,
                    done = false,
                    secs = if (p.timed) s.reps else null,
                    tempo = s.technique,
                    out = s.repOut,
                )
            },
            rir = p.rir,
            technique = ref.suggestions.firstOrNull()?.technique,
            canUseBand = bandable(p),
            band = if (bandable(p)) startingBand(p.name, byMode.getValue(LoadMode.BODYWEIGHT)) else null,
        )
    }

    /**
     * A ladder or shared-load move. The prescription decides the exercise (the
     * ladder level), the load and the reps. The "last time" numbers under each
     * cell still come from that exercise's own history. Both modes keep their
     * reference so the BW/KG toggle still works, and the prescribed mode gets
     * the prescription as its suggestions.
     */
    private fun fromPrescription(
        program: WorkoutProgram,
        p: PlannedExercise,
        rx: Prescription,
        last: Map<String, LastUsed>,
        ctx: BuildContext,
    ): SessionExercise {
        val asDone = p.copy(name = rx.name)
        // Rings and vest moves stay bodyweight until the prescription puts load on them.
        val mode = if (rx.loadKg > 0 || (p.weighted && !p.timed)) LoadMode.WEIGHTED else LoadMode.BODYWEIGHT
        val suggestions = rx.reps.map { r ->
            Suggestion(reps = r, weight = rx.loadKg, reason = rx.reason, tone = rx.tone, technique = rx.technique)
        }
        val byMode = LoadMode.entries.associateWith { m ->
            val ref = buildModeRef(asDone, m, last, ctx)
            if (m == mode) ref.copy(suggestions = suggestions) else ref
        }
        val cue = rx.levelCue
        val note = listOfNotNull(cue, p.note?.takeIf { it != cue }).joinToString(". ").ifEmpty { null }
        // A hold shows the pass mark of the level it is on, not the plan's first level.
        val shownReps = if (p.timed) {
            holdLadderFor(rx.name)?.levels?.firstOrNull { norm(it.name) == norm(rx.name) }?.capSecs?.toString() ?: p.reps
        } else p.reps
        return SessionExercise(
            planId = p.id,
            name = rx.name,
            reps = shownReps,
            note = note,
            myNote = program.exerciseNotes[norm(p.name)],
            kind = p.kind,
            weighted = mode == LoadMode.WEIGHTED,
            timed = p.timed,
            rest = p.rest,
            ssGroup = p.ssGroup,
            ssRest = p.ssRest,
            canSwitchMode = !p.timed,
            byMode = byMode,
            sets = suggestions.map { s ->
                SetEntry(
                    reps = s.reps,
                    weight = if (mode != LoadMode.BODYWEIGHT) s.weight else 0.0,
                    done = false,
                    secs = if (p.timed) s.reps else null,
                    tempo = s.technique,
                )
            },
            planName = p.name,
            ladderId = rx.ladderId,
            level = rx.level,
            levelCount = rx.levelCount,
            shared = rx.shared,
            rir = p.rir,
            technique = rx.technique,
            canUseBand = bandable(asDone),
            band = if (bandable(asDone)) startingBand(asDone.name, byMode.getValue(LoadMode.BODYWEIGHT)) else null,
        )
    }

    /** A band can go under this lift: not a warm-up, not a hold, and only by name (Bands.kt). */
    private fun bandable(p: PlannedExercise): Boolean =
        p.kind != ExerciseKind.WARMUP && !p.timed && canUseBand(p.name)

    /**
     * The band a lift opens on: the one he picked last time he chose (an empty
     * pick is "no band"), else the band of his last session, else none.
     */
    private fun startingBand(name: String, ref: ModeRef): String? {
        val ctx = appContext
        val stored = if (ctx != null) BandPrefs.choice(ctx, name) else null
        return when {
            stored == null -> commonBand(ref.history.firstOrNull() ?: ref.prevSets)
            stored.isEmpty() -> null
            else -> stored
        }
    }

    /** He picked a band (or none) on a lift. Remembered for the next session. */
    fun rememberBand(name: String, wire: String?) {
        val ctx = appContext ?: return
        BandPrefs.set(ctx, name, wire)
    }

    /**
     * Machine mode is for a lift done on a stack with its own numbers. Not a
     * warm-up, not a hold (the seconds are the number there), not a ladder
     * move, whose level is the progression.
     */
    private fun canUseMachine(p: PlannedExercise): Boolean =
        p.kind != ExerciseKind.WARMUP && !p.timed

    private fun buildModeRef(
        p: PlannedExercise,
        mode: LoadMode,
        last: Map<String, LastUsed>,
        ctx: BuildContext,
    ): ModeRef {
        // A max test with no test of its own yet starts from the lift it tests,
        // so the first number to beat is his real best, not a default.
        val rec = last[histKey(p.name, mode)]
            ?: maxTestBase(p.name)?.let { last[histKey(it, mode)] }
        val prevArr = rec?.sets.orEmpty()
        val prevArr2 = rec?.sets2.orEmpty()
        val sessions = rec?.sessions.orEmpty()

        // The whole exercise at once, so every set shares one working load
        // decided from the whole last session rather than from one set of it.
        val suggestions = suggestExercise(
            name = p.name,
            target = p.reps,
            sets = p.sets,
            weighted = mode == LoadMode.WEIGHTED,
            timed = p.timed,
            history = sessions,
            kind = p.kind,
            equipment = ctx.equipment,
            fatigued = rec?.fatigued.orEmpty(),
            deload = ctx.deload,
            machine = mode == LoadMode.MACHINE,
            rir = p.rir,
            bwFinisher = p.bwFinisher,
        ).let { base ->
            // v25: at the top of the range ON A BAND the next step is a lighter band, not a vest.
            if (mode == LoadMode.BODYWEIGHT && canUseBand(p.name)) adjustForBand(p.reps, sessions, base) else base
        }

        // v32: the loads this lift can move to and his rep curve, for the live
        // adjust after each set. Only on lifts the rep-out engine runs.
        val machine = mode == LoadMode.MACHINE
        val live = mode != LoadMode.BODYWEIGHT && !p.timed && p.kind != ExerciseKind.WARMUP && !ctx.deload
        val ladder = if (live) loadLadderFor(p.name, machine, ctx.equipment, sessions) else null
        val honest = sessions.filterIndexed { i, _ -> rec?.fatigued?.getOrNull(i) != true }
        return ModeRef(
            prevSets = expand(prevArr, p.sets),
            prevSets2 = expand(prevArr2, p.sets),
            prevDate = rec?.date,
            prevSameSession = rec?.sameSession ?: false,
            suggestions = suggestions,
            history = sessions,
            loadStep = ladder?.step,
            loadGrid = ladder?.grid ?: false,
            loadMax = ladder?.max,
            repCurve = if (ladder != null) repCurveFor(p.name, honest, emptyList(), effortFor(p.kind, p.rir), machine) else EPLEY_C,
        )
    }

    // ─── The week tracker ─────────────────────────────────────────────────

    fun templates(): Flow<List<ActivityTemplateEntity>> = templateDao.observeAll()

    fun activeTemplates(): Flow<List<ActivityTemplateEntity>> = templateDao.observeActive()

    /** Both ends inclusive. ISO dates compare as strings, which is the whole point of the format. */
    fun completions(from: String, to: String): Flow<List<CompletionEntity>> =
        completionDao.observeBetween(from, to)

    /** Returns the NEW state: true = now done. */
    suspend fun toggleCompletion(
        template: ActivityTemplateEntity,
        doneOn: String = todayISO(),
    ): Boolean = toggleCompletion(
        refId = template.id,
        kind = template.kind,
        title = template.title,
        durationMin = template.durationMin,
        note = template.note,
        doneOn = doneOn,
    )

    /**
     * kind, title and durationMin are stored on the completion rather than
     * looked up through refId later. The template can be renamed or deleted and
     * the history still says what was actually done that day.
     */
    suspend fun toggleCompletion(
        refId: String,
        kind: String,
        title: String,
        durationMin: Int = 0,
        note: String = "",
        doneOn: String = todayISO(),
    ): Boolean {
        if (completionDao.findOnce(doneOn, refId) != null) {
            completionDao.deleteAt(doneOn, refId)
            pushUntick(doneOn, refId)
            return false
        }
        pushTick(doneOn, refId, kind, title, durationMin, note)
        completionDao.upsert(
            CompletionEntity(
                id = eid(),
                doneOn = doneOn,
                refId = refId,
                kind = kind,
                title = title,
                durationMin = durationMin,
                note = note,
                createdAt = System.currentTimeMillis(),
            ),
        )
        return true
    }

    /**
     * Marks an item done (or not) for a date, whatever its state was. Used when
     * finishing a routine or a timer, where a toggle could untick something
     * already ticked by hand.
     */
    suspend fun setCompletion(
        refId: String,
        kind: String,
        title: String,
        doneOn: String,
        done: Boolean,
        durationMin: Int = 0,
        note: String = "",
    ) {
        val have = completionDao.findOnce(doneOn, refId) != null
        if (have == done) return
        toggleCompletion(refId, kind, title, durationMin, note, doneOn)
    }

    // ─── Mirroring ticks to the dashboard ─────────────────────────────────

    private fun tickBody(doneOn: String, refId: String, kind: String, title: String, durationMin: Int, note: String) =
        kotlinx.serialization.json.buildJsonObject {
            put("doneOn", kotlinx.serialization.json.JsonPrimitive(doneOn))
            put("refId", kotlinx.serialization.json.JsonPrimitive(refId))
            put("kind", kotlinx.serialization.json.JsonPrimitive(kind))
            put("title", kotlinx.serialization.json.JsonPrimitive(title))
            put("durationMin", kotlinx.serialization.json.JsonPrimitive(durationMin))
            put("note", kotlinx.serialization.json.JsonPrimitive(note))
        }.toString()

    private fun pushTick(doneOn: String, refId: String, kind: String, title: String, durationMin: Int, note: String) {
        val context = appContext ?: return
        Outbox.add(context, "POST", "/api/training/completions", tickBody(doneOn, refId, kind, title, durationMin, note))
        AppScope.io.launch { Outbox.flush(context) }
        TickBridge.push(context, this)
    }

    private fun pushUntick(doneOn: String, refId: String) {
        val context = appContext ?: return
        val q = "doneOn=" + uriEncode(doneOn) + "&refId=" + uriEncode(refId)
        Outbox.add(context, "DELETE", "/api/training/completions?$q", null)
        AppScope.io.launch { Outbox.flush(context) }
        TickBridge.push(context, this)
    }

    /**
     * Once per install: every tick from the last 120 days goes up, so the PC
     * overview has the history from before this mirror existed. The server
     * upserts on (date, item), so running it twice would be harmless anyway.
     */
    private suspend fun backfillCompletionsOnce(context: Context) {
        val prefs = context.getSharedPreferences("hub_outbox", Context.MODE_PRIVATE)
        if (prefs.getBoolean("completions_backfilled_v2", false)) return
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_MONTH, -120)
        completionDao.sinceOnce(isoOf(c.timeInMillis)).forEach { r ->
            Outbox.add(context, "POST", "/api/training/completions", tickBody(r.doneOn, r.refId, r.kind, r.title, r.durationMin, r.note))
        }
        prefs.edit().putBoolean("completions_backfilled_v2", true).apply()
    }

    /** A week-tracker item by id, active or not. */
    suspend fun templateOnce(id: String): ActivityTemplateEntity? = templateDao.byIdOnce(id)

    /** Titles of everything on today's template that has not been ticked yet. */
    suspend fun dueTodayTitles(
        dayKey: DayKey = todayDayKey(),
        today: String = todayISO(),
    ): List<String> {
        val done = completionDao.refIdsOnOnce(today).toSet()
        return extrasOnce(today, dayKey)
            .filter { it.id !in done }
            .map { it.title }
    }

    /**
     * v33: the extras that fall on a date once moves are applied. Without a
     * context (tests) the moves are unknown and the weekday's own list is it.
     */
    private suspend fun extrasOnce(iso: String, key: DayKey = dayKeyOfIso(iso)): List<ActivityTemplateEntity> {
        val ctx = appContext ?: return templateDao.activeForWeekdayOnce(key.sundayFirstIndex)
        MovePrefs.load(ctx)
        val moves = MovePrefs.moves.value
        if (moves.isEmpty()) return templateDao.activeForWeekdayOnce(key.sundayFirstIndex)
        return extrasOn(iso, templateDao.observeActive().first(), moves, { it.id }, { it.weekday }).map { it.item }
    }

    /**
     * For Tick's "Training" non-negotiable: how many parts today's training has
     * and how many are done, the sauna left out, plus the same count for each
     * weekday (Sunday-first) so a rest day can tick itself.
     */
    suspend fun trainingForTick(): TickTraining {
        val program = programOnce()
        val phase = getActivePhase(program, System.currentTimeMillis())
        val today = todayISO()
        val todayKey = todayDayKey()
        val monday = addDaysIso(today, -DayKey.ORDER.indexOf(todayKey))
        val weekly = DayKey.ORDER.mapIndexed { i, key ->
            val day = dayFor(program, phase.phase, key, phase.weekInCycle)
            val lift = if (day != null && !day.isRest) 1 else 0
            lift + extrasOnce(addDaysIso(monday, i), key).count { it.kind != "sauna" }
        }
        val sundayFirst = DayKey.ORDER.map { it.sundayFirstIndex }
        val planned = weekly[DayKey.ORDER.indexOf(todayKey)]
        val refs = completionDao.refIdsOnOnce(today).toSet()
        var done = extrasOnce(today, todayKey).count { it.kind != "sauna" && it.id in refs }
        val day = dayFor(program, phase.phase, todayKey, phase.weekInCycle)
        if (day != null && !day.isRest) {
            val byLog = logsOnce().any { l ->
                l.activityType == "Workout" && l.date == today && norm(l.workoutName) !in ROUTINE_TITLES &&
                    (norm(l.workoutName) == norm(day.title) || l.dayKey == todayKey.wire)
            }
            if (byLog || ("lift:" + todayKey.wire) in refs) done++
        }
        // Tick wants Sunday first; DayKey.ORDER starts on Monday.
        val bySunday = IntArray(7)
        sundayFirst.forEachIndexed { i, idx -> bySunday[idx] = weekly[i] }
        return TickTraining(today, planned, done, bySunday.toList())
    }

    suspend fun addTemplate(
        weekday: Int,
        kind: String,
        title: String,
        durationMin: Int = 0,
        note: String = "",
        timeOfDay: String = "",
        sortOrder: Double? = null,
    ): ActivityTemplateEntity {
        val row = ActivityTemplateEntity(
            id = eid(),
            weekday = weekday.coerceIn(0, 6),
            kind = kind,
            title = title,
            timeOfDay = timeOfDay,
            durationMin = durationMin,
            note = note,
            active = true,
            // Lands at the end of its day by default. A monotonic clock stamp
            // rather than count + 1, because two adds in the same second would
            // otherwise collide and the pair would then order arbitrarily.
            sortOrder = sortOrder ?: System.currentTimeMillis().toDouble(),
        )
        templateDao.upsert(row)
        return row
    }

    /** Whole-row write. The caller edits a copy of the row it already has. */
    suspend fun updateTemplate(template: ActivityTemplateEntity) = templateDao.upsert(template)

    /**
     * Deletes the TEMPLATE only. Completions already written against it stay,
     * and stay readable, because they carry their own title and kind.
     */
    suspend fun deleteTemplate(id: String) = templateDao.delete(id)

    /**
     * `replace = false` is idempotent: with any template rows present it does
     * nothing. `replace = true` lays the current plan down fresh, which is what
     * a plan change needs. Either way it never touches completions, so
     * re-seeding cannot erase a day already done.
     */
    suspend fun seedWeek(replace: Boolean = false): Int {
        if (replace) {
            templateDao.clear()
        } else if (templateDao.countOnce() > 0) {
            return 0
        }
        val rows = weekSeedRows()
        templateDao.upsertAll(rows)
        return rows.size
    }

    // ─── Running ──────────────────────────────────────────────────────────

    fun runs(): Flow<List<RunEntity>> = runDao.observeAll()

    fun runsSince(from: String): Flow<List<RunEntity>> = runDao.observeSince(from)

    suspend fun runsOnce(): List<RunEntity> = runDao.allOnce()

    suspend fun saveRun(run: RunEntity) = runDao.upsert(run)

    suspend fun deleteRun(id: String) = runDao.delete(id)

    // ─── Jump rope ────────────────────────────────────────────────────────

    fun ropeSessions(): Flow<List<RopeSessionEntity>> = ropeDao.observeAll()

    suspend fun ropeSessionsOnce(): List<RopeSessionEntity> = ropeDao.allOnce()

    suspend fun saveRopeSession(session: RopeSessionEntity) = ropeDao.upsert(session)

    suspend fun deleteRopeSession(id: String) = ropeDao.delete(id)

    fun ropeSkills(): Flow<List<RopeSkillEntity>> = skillDao.observeAll()

    /** status is one of cant | learning | can. */
    suspend fun setRopeSkillStatus(id: String, status: String) {
        skillDao.setStatus(id, status)
        // Mirrored to the dashboard BY NAME: the phone and the web seeded their
        // ladders separately, so the ids never matched.
        val context = appContext ?: return
        val row = skillDao.allOnce().firstOrNull { it.id == id } ?: return
        val body = kotlinx.serialization.json.buildJsonObject {
            put("name", kotlinx.serialization.json.JsonPrimitive(row.name))
            put("status", kotlinx.serialization.json.JsonPrimitive(status))
            put("difficulty", kotlinx.serialization.json.JsonPrimitive(row.difficulty))
            put("role", kotlinx.serialization.json.JsonPrimitive("admin"))
        }.toString()
        Outbox.add(context, "PUT", "/api/cardio/rope-skills/by-name", body)
        AppScope.io.launch { Outbox.flush(context) }
    }

    /**
     * Matches on the lower-cased name and inserts only what is missing, so
     * re-running it after the ladder has been added to fills the gaps and never
     * touches a status already set. Returns how many were added.
     */
    suspend fun seedRopeSkills(): Int {
        // Links and renames first, by id, so a renamed skill is found under its
        // new name below instead of being inserted a second time.
        refreshRopeGuides()
        val have = skillDao.allOnce().map { it.name.trim().lowercase() }.toSet()
        val missing = ropeSkillRows().filter { it.name.trim().lowercase() !in have }
        if (missing.isNotEmpty()) skillDao.upsertAll(missing)
        return missing.size
    }

    /**
     * Brings seeded rows up to the current seed's name, guide link and
     * description. Rows the user added are never touched: only ids the seed
     * itself minted are updated, and only where something actually differs.
     */
    suspend fun refreshRopeGuides(): Int {
        val seed = ropeSkillRows().associateBy { it.id }
        var changed = 0
        skillDao.allOnce().forEach { row ->
            val want = seed[row.id] ?: return@forEach
            if (row.name != want.name || row.videoUrl != want.videoUrl || row.description != want.description) {
                skillDao.setGuide(row.id, want.name, want.videoUrl, want.description)
                changed++
            }
        }
        return changed
    }

    // ─── Derived ──────────────────────────────────────────────────────────

    /**
     * Both of these are computed from the log Flow rather than stored.
     *
     * A trend and a PR are pure functions of the history, so a stored copy has
     * exactly one job: to disagree with the history after a log is edited or
     * deleted. Recomputing costs a pass over the sessions, which is nothing at
     * this scale, and it can never go stale.
     */
    fun trends() = logs().map { buildTrendIndex(it) }

    fun prs(): Flow<List<PRRecord>> = logs().map { detectPRs(it) }

    /** Every tick ever made. The game reads the whole history. */
    fun allCompletions(): Flow<List<CompletionEntity>> = completionDao.observeBetween("0000-01-01", "9999-12-31")

    /**
     * THE GAME STATE, re-derived whenever anything it reads changes: a set
     * logged, an item ticked, a weight saved, the plan revised. See Game.kt for
     * why none of it is stored.
     */
    fun game(): Flow<GameState> {
        val ctx = appContext
        val epoch = if (ctx != null) GamePrefs.epoch(ctx) else todayISO()
        if (ctx != null) { BodyStore.load(ctx); MovePrefs.load(ctx) }
        val body = kotlinx.coroutines.flow.combine(BodyStore.weights, BodyStore.photoMonths, MovePrefs.moves) { w, p, m -> Triple(w, p, m) }
        val plan = kotlinx.coroutines.flow.combine(program(), activeTemplates(), ropeSkills()) { pr, t, r -> Triple(pr, t, r) }
        return kotlinx.coroutines.flow.combine(logs(), allCompletions(), plan, body) { logs, ticks, (prog, templates, skills), (weights, photos, moves) ->
            val days = prog.phases[PhaseKey.BUILD]?.days ?: BUILD_DAYS
            computeGame(
                GameInput(
                    logs = logs,
                    ticks = ticks.map { GameTick(it.doneOn, it.refId, it.kind, it.title) },
                    weights = weights,
                    photoMonths = photos,
                    items = templates.map { GameItem(it.id, it.weekday, it.kind, it.title) },
                    liftDays = days.values.filter { !it.isRest }.associate { it.key to it.title },
                    prs = detectPRs(logs),
                    ropeSkillsMastered = skills.count { it.status == "can" },
                    epoch = epoch,
                    today = todayISO(),
                    moves = moves,
                ),
            )
        }.flowOn(kotlinx.coroutines.Dispatchers.Default)
    }

    // ─── Internals ────────────────────────────────────────────────────────

    /**
     * MUST MATCH the key buildLastUsedMap() builds, or every lookup misses in
     * silence and every exercise starts as if it had no history.
     *
     * History is keyed by exercise AND load mode. A muscle-up done bodyweight
     * and a muscle-up done with 10kg hanging off you are two different lifts,
     * and mixing their numbers made "last time" a lie in exactly the place the
     * mode toggle now lets you switch.
     */
    private fun histKey(name: String, mode: LoadMode): String = "${norm(name)}|${mode.wire}"

    /**
     * Set i pulls last session's set i, falling back to the final logged set
     * when this session has more sets than last time. Null when there is no
     * history at all, which suggestSet reads as a first attempt.
     */
    private fun pickSet(arr: List<PrevSet>, i: Int): PrevSet? =
        if (arr.isEmpty()) null else arr.getOrNull(i) ?: arr.last()

    /** The per-set reference padded out to this session's set count, using the same fallback. */
    private fun expand(arr: List<PrevSet>, sets: Int): List<PrevSet> =
        if (arr.isEmpty()) emptyList() else List(sets) { i -> pickSet(arr, i) }.filterNotNull()
}

/**
 * What happened to the session that was still open on launch. The UI needs all
 * four cases: a session that closes itself with no explanation reads as lost
 * data, which is the thing this whole mechanism exists to prevent.
 */
sealed interface SessionRecovery {
    /** Nothing was in progress. */
    object None : SessionRecovery

    /** Still live and inside the window. Hand it straight back to the runner. */
    data class Resumed(val session: ActiveSession) : SessionRecovery

    /** Went stale with sets logged. Already written to the history, dated to the day it started. */
    data class ForceClosed(val log: ActivityLog) : SessionRecovery

    /** Went stale with nothing logged. Dropped. The title is only there to say which one. */
    data class Discarded(val title: String) : SessionRecovery
}

/** adoptCyclePositionOnce: one flag per install, in its own prefs file. */
private const val CYCLE_PREFS = "cycle_adopt"
private const val CYCLE_ADOPTED = "adopted_v1"

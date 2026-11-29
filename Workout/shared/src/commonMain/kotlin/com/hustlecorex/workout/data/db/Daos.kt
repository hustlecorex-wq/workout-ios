package com.hustlecorex.workout.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * ONE DAO PER TABLE, and two shapes of read on each.
 *
 * `observe*` returns Flow and is what every screen collects: Room re-runs the
 * query and re-emits whenever the table changes, so saving a set updates the
 * history list with nothing wiring the two together.
 *
 * `*Once` is a suspend one-shot. It exists for the two callers that genuinely
 * cannot collect a Flow: the 7am notification, which runs on a worker thread
 * inside a BroadcastReceiver's goAsync() window with no scope to collect in and
 * a process that dies the moment it returns, and startDay(), which needs the
 * whole history exactly once to work out what was lifted last week.
 *
 * INSERTS ARE OnConflictStrategy.REPLACE throughout, which is what makes every
 * save idempotent - re-saving a session by id overwrites it instead of throwing
 * a constraint violation. On CompletionEntity that is doing real work: REPLACE
 * fires on the UNIQUE (doneOn, refId) index too, so re-ticking the same item on
 * the same day replaces the row rather than stacking a duplicate behind it.
 */

@Dao
interface SessionLogDao {

    @Query("SELECT * FROM session_logs ORDER BY date DESC, createdAt DESC")
    fun observeAll(): Flow<List<SessionLogEntity>>

    /** `from` inclusive. ISO dates compare correctly as strings, which is the whole point of the format. */
    @Query("SELECT * FROM session_logs WHERE date >= :from ORDER BY date DESC, createdAt DESC")
    fun observeSince(from: String): Flow<List<SessionLogEntity>>

    @Query("SELECT * FROM session_logs ORDER BY date DESC, createdAt DESC")
    suspend fun allOnce(): List<SessionLogEntity>

    @Query("SELECT * FROM session_logs WHERE id = :id LIMIT 1")
    suspend fun byIdOnce(id: String): SessionLogEntity?

    /** Everything still owed to the dashboard, oldest first so a push replays in order. */
    @Query("SELECT * FROM session_logs WHERE synced = 0 ORDER BY createdAt ASC")
    suspend fun unsyncedOnce(): List<SessionLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: SessionLogEntity)

    @Query("UPDATE session_logs SET synced = 1 WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("DELETE FROM session_logs WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface ActivityTemplateDao {

    /**
     * weekday then sortOrder is the order the week is actually done in, not
     * just a tidy sort: the seed lays sauna before mobility because mobility is
     * done while still warm, and reordering these alphabetically would quietly
     * invert that.
     */
    @Query("SELECT * FROM activity_templates WHERE active = 1 ORDER BY weekday ASC, sortOrder ASC")
    fun observeActive(): Flow<List<ActivityTemplateEntity>>

    /** Inactive ones included, because the editor has to be able to switch one back on. */
    @Query("SELECT * FROM activity_templates ORDER BY weekday ASC, sortOrder ASC")
    fun observeAll(): Flow<List<ActivityTemplateEntity>>

    @Query("SELECT * FROM activity_templates WHERE active = 1 AND weekday = :weekday ORDER BY sortOrder ASC")
    suspend fun activeForWeekdayOnce(weekday: Int): List<ActivityTemplateEntity>

    @Query("SELECT * FROM activity_templates WHERE id = :id LIMIT 1")
    suspend fun byIdOnce(id: String): ActivityTemplateEntity?

    @Query("SELECT COUNT(*) FROM activity_templates")
    suspend fun countOnce(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: ActivityTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<ActivityTemplateEntity>)

    @Query("DELETE FROM activity_templates WHERE id = :id")
    suspend fun delete(id: String)

    /**
     * Clears the TEMPLATE only. `completions` is the history and is never in
     * scope here, so re-seeding the week can never erase a day already done.
     */
    @Query("DELETE FROM activity_templates")
    suspend fun clear()
}

@Dao
interface CompletionDao {

    /** Both ends inclusive. The tracker renders one week but reads a wider window so streaks need no second pass. */
    @Query("SELECT * FROM completions WHERE doneOn BETWEEN :from AND :to ORDER BY doneOn DESC, createdAt DESC")
    fun observeBetween(from: String, to: String): Flow<List<CompletionEntity>>

    @Query("SELECT * FROM completions ORDER BY doneOn DESC, createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<CompletionEntity>>

    @Query("SELECT * FROM completions WHERE doneOn >= :from")
    suspend fun sinceOnce(from: String): List<CompletionEntity>

    @Query("SELECT refId FROM completions WHERE doneOn = :doneOn")
    suspend fun refIdsOnOnce(doneOn: String): List<String>

    @Query("SELECT * FROM completions WHERE doneOn = :doneOn AND refId = :refId LIMIT 1")
    suspend fun findOnce(doneOn: String, refId: String): CompletionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: CompletionEntity)

    /** Addressed by (date, item), not by row id. See CompletionEntity for why. */
    @Query("DELETE FROM completions WHERE doneOn = :doneOn AND refId = :refId")
    suspend fun deleteAt(doneOn: String, refId: String)
}

@Dao
interface RunDao {

    @Query("SELECT * FROM runs ORDER BY date DESC, createdAt DESC")
    fun observeAll(): Flow<List<RunEntity>>

    @Query("SELECT * FROM runs WHERE date >= :from ORDER BY date DESC, createdAt DESC")
    fun observeSince(from: String): Flow<List<RunEntity>>

    @Query("SELECT * FROM runs ORDER BY date DESC, createdAt DESC")
    suspend fun allOnce(): List<RunEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: RunEntity)

    @Query("DELETE FROM runs WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface RopeSessionDao {

    @Query("SELECT * FROM rope_sessions ORDER BY date DESC, createdAt DESC")
    fun observeAll(): Flow<List<RopeSessionEntity>>

    @Query("SELECT * FROM rope_sessions WHERE date >= :from ORDER BY date DESC, createdAt DESC")
    fun observeSince(from: String): Flow<List<RopeSessionEntity>>

    @Query("SELECT * FROM rope_sessions ORDER BY date DESC, createdAt DESC")
    suspend fun allOnce(): List<RopeSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: RopeSessionEntity)

    @Query("DELETE FROM rope_sessions WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface RopeSkillDao {

    @Query("SELECT * FROM rope_skills ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<RopeSkillEntity>>

    @Query("SELECT * FROM rope_skills ORDER BY sortOrder ASC, name ASC")
    suspend fun allOnce(): List<RopeSkillEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<RopeSkillEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: RopeSkillEntity)

    /**
     * A targeted UPDATE rather than a read-modify-write of the whole row. The
     * seed matches on name and can run at any time, so an upsert of a stale
     * in-memory copy here would hand back the old description as well as the
     * new status.
     */
    @Query("UPDATE rope_skills SET status = :status WHERE id = :id")
    suspend fun setStatus(id: String, status: String)

    /**
     * The seed's own fields on a seeded row, by id: name, guide link and
     * description. Never status, never sortOrder, so a skill already marked
     * "can" stays "can" when its link is upgraded.
     */
    @Query("UPDATE rope_skills SET name = :name, videoUrl = :videoUrl, description = :description WHERE id = :id")
    suspend fun setGuide(id: String, name: String, videoUrl: String?, description: String?)

    @Query("DELETE FROM rope_skills WHERE id = :id")
    suspend fun delete(id: String)
}

/**
 * The two single-row tables observe as a LIST rather than as Flow<T?>.
 *
 * Both hold at most one row, so the list is always empty or one long and the
 * repository takes firstOrNull(). Room can emit a nullable single result, but
 * the list form is the one that behaves identically across Room versions and
 * needs no argument defaults on a DAO method, and neither of those is worth
 * finding out about on a phone.
 */
@Dao
interface ProgramDao {

    @Query("SELECT * FROM program LIMIT 1")
    fun observe(): Flow<List<ProgramEntity>>

    @Query("SELECT * FROM program LIMIT 1")
    suspend fun getOnce(): ProgramEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: ProgramEntity)
}

@Dao
interface LiveSessionDao {

    @Query("SELECT * FROM live_session LIMIT 1")
    fun observe(): Flow<List<LiveSessionEntity>>

    @Query("SELECT * FROM live_session LIMIT 1")
    suspend fun getOnce(): LiveSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: LiveSessionEntity)

    @Query("DELETE FROM live_session")
    suspend fun clear()
}

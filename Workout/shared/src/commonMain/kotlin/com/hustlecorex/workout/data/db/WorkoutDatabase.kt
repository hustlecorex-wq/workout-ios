package com.hustlecorex.workout.data.db

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

/**
 * THE DATABASE. Eight tables, one file, no server behind it.
 *
 * ON fallbackToDestructiveMigration() - READ THIS BEFORE SHIPPING A VERSION 2.
 *
 * It is set in WorkoutGraph, and at version 1 it is genuinely free: there is no
 * version 0 to migrate FROM, so the fallback can only ever fire on a downgrade
 * or on a corrupt schema, both of which would otherwise be a crash loop on
 * launch with no way out except clearing app data by hand.
 *
 * It stops being free the moment version goes to 2. THIS FILE HOLDS THE ONLY
 * COPY OF THE TRAINING HISTORY. There is no sync, no export and no backup
 * (android:allowBackup is false in the manifest; on iPhone the Supabase mirror
 * holds the workouts but not the runs, rope log or ticks), so a destructive migration
 * past version 1 does not "reset the cache" - it deletes real logged sessions,
 * the runs, the rope log and the skill statuses, permanently.
 *
 * So before version 2:
 *   1. Write a real Migration(1, 2) and add it with .addMigrations(). An added
 *      nullable column is one ALTER TABLE and takes minutes.
 *   2. Remove the fallbackToDestructiveMigration() call in WorkoutGraph. Leaving
 *      it in means a typo in the migration silently wipes the data instead of
 *      throwing, which is the exact failure it is meant to prevent.
 *   3. Turn exportSchema on and commit the schema json, so the next migration
 *      after that one can be diffed rather than guessed at.
 * exportSchema is false only because there is nothing to diff against yet.
 *
 * Adding a nullable field to something stored as JSON (a LoggedSet, a
 * SessionExercise) is NOT a schema change and needs none of this - that is the
 * main reason the nested structures are JSON columns. See Converters.
 */
@Database(
    entities = [
        SessionLogEntity::class,
        ActivityTemplateEntity::class,
        CompletionEntity::class,
        RunEntity::class,
        RopeSessionEntity::class,
        RopeSkillEntity::class,
        ProgramEntity::class,
        LiveSessionEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@ConstructedBy(WorkoutDatabaseConstructor::class)
abstract class WorkoutDatabase : RoomDatabase() {

    abstract fun sessionLogs(): SessionLogDao
    abstract fun templates(): ActivityTemplateDao
    abstract fun completions(): CompletionDao
    abstract fun runs(): RunDao
    abstract fun ropeSessions(): RopeSessionDao
    abstract fun ropeSkills(): RopeSkillDao
    abstract fun program(): ProgramDao
    abstract fun liveSession(): LiveSessionDao

    companion object {
        const val NAME = "workout.db"
    }
}

/**
 * Room KMP: the KSP processor generates the actual for each target (desktop, iosArm64,
 * iosSimulatorArm64). Nothing to write by hand; this line only has to exist.
 */
@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT")
expect object WorkoutDatabaseConstructor : RoomDatabaseConstructor<WorkoutDatabase> {
    override fun initialize(): WorkoutDatabase
}

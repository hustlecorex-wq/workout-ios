@file:OptIn(ExperimentalForeignApi::class)

package com.hustlecorex.workout.data

import androidx.room.Room
import androidx.room.RoomDatabase
import com.hustlecorex.workout.data.db.WorkoutDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

/** The database file in the app's Documents folder (backed up with the phone, kept across updates). */
internal actual fun databaseBuilder(fileName: String): RoomDatabase.Builder<WorkoutDatabase> =
    Room.databaseBuilder<WorkoutDatabase>(name = documentDirectory() + "/" + fileName)

private fun documentDirectory(): String {
    val dir = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = false,
        error = null,
    )
    return requireNotNull(dir?.path) { "No Documents directory" }
}

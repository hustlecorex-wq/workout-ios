package com.hustlecorex.workout.data

import androidx.room.Room
import androidx.room.RoomDatabase
import com.hustlecorex.workout.data.db.WorkoutDatabase
import com.hustlecorex.workout.platform.desktopHome
import java.io.File

internal actual fun databaseBuilder(fileName: String): RoomDatabase.Builder<WorkoutDatabase> =
    Room.databaseBuilder<WorkoutDatabase>(name = File(desktopHome, fileName).absolutePath)

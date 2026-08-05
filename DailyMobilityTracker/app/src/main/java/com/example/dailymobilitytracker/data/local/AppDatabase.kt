package com.example.dailymobilitytracker.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.dailymobilitytracker.data.local.dao.ExerciseCompletionDao
import com.example.dailymobilitytracker.data.local.dao.ExerciseDefinitionDao
import com.example.dailymobilitytracker.data.local.dao.ProfileDao
import com.example.dailymobilitytracker.data.local.dao.WorkoutConfigurationDao
import com.example.dailymobilitytracker.data.local.dao.WorkoutDayDao
import com.example.dailymobilitytracker.data.local.dao.WorkoutSectionDao
import com.example.dailymobilitytracker.data.local.entity.ExerciseCompletionEntity
import com.example.dailymobilitytracker.data.local.entity.ExerciseDefinitionEntity
import com.example.dailymobilitytracker.data.local.entity.UserProfileEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutConfigurationEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutDayEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutSectionEntity
import com.example.dailymobilitytracker.util.Converters

@Database(
    entities = [
        UserProfileEntity::class,
        WorkoutConfigurationEntity::class,
        WorkoutSectionEntity::class,
        ExerciseDefinitionEntity::class,
        WorkoutDayEntity::class,
        ExerciseCompletionEntity::class,
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun workoutConfigurationDao(): WorkoutConfigurationDao
    abstract fun workoutSectionDao(): WorkoutSectionDao
    abstract fun exerciseDefinitionDao(): ExerciseDefinitionDao
    abstract fun workoutDayDao(): WorkoutDayDao
    abstract fun exerciseCompletionDao(): ExerciseCompletionDao
}

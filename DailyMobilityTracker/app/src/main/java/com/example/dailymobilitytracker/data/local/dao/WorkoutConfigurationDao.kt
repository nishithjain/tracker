package com.example.dailymobilitytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.dailymobilitytracker.data.local.entity.WorkoutConfigurationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutConfigurationDao {
    @Query("SELECT * FROM workout_configuration LIMIT 1")
    fun observeConfiguration(): Flow<WorkoutConfigurationEntity?>

    @Query("SELECT * FROM workout_configuration LIMIT 1")
    suspend fun getConfiguration(): WorkoutConfigurationEntity?

    @Upsert
    suspend fun upsert(configuration: WorkoutConfigurationEntity)

    @Query("DELETE FROM workout_configuration")
    suspend fun clear()
}

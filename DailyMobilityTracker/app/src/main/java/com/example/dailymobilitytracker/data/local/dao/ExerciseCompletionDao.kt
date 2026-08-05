package com.example.dailymobilitytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.dailymobilitytracker.data.local.entity.ExerciseCompletionEntity
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface ExerciseCompletionDao {
    @Query("SELECT * FROM exercise_completions WHERE workoutDayId = :dayId ORDER BY sectionOrderSnapshot, exerciseOrderSnapshot")
    fun getCompletionsForDayFlow(dayId: Long): Flow<List<ExerciseCompletionEntity>>

    @Query("SELECT * FROM exercise_completions WHERE workoutDayId = :dayId ORDER BY sectionOrderSnapshot, exerciseOrderSnapshot")
    suspend fun getCompletionsForDay(dayId: Long): List<ExerciseCompletionEntity>

    @Query("SELECT * FROM exercise_completions WHERE workoutDayId = :dayId AND exerciseId = :exerciseId LIMIT 1")
    suspend fun getCompletion(dayId: Long, exerciseId: String): ExerciseCompletionEntity?

    @Insert
    suspend fun insertCompletion(completion: ExerciseCompletionEntity): Long

    @Update
    suspend fun updateCompletion(completion: ExerciseCompletionEntity)

    @Query("DELETE FROM exercise_completions WHERE workoutDayId = :dayId")
    suspend fun deleteByDay(dayId: Long)

    @Query("SELECT * FROM exercise_completions")
    suspend fun getAllCompletions(): List<ExerciseCompletionEntity>

    @Query("SELECT * FROM exercise_completions ORDER BY workoutDayId DESC")
    fun getAllCompletionsFlow(): Flow<List<ExerciseCompletionEntity>>
}

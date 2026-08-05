package com.example.dailymobilitytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.dailymobilitytracker.data.local.entity.ExerciseDefinitionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDefinitionDao {
    @Query("SELECT * FROM exercise_definitions ORDER BY sectionOrder, exerciseOrder")
    fun getAllDefinitionsFlow(): Flow<List<ExerciseDefinitionEntity>>

    @Query("SELECT * FROM exercise_definitions WHERE active = 1 ORDER BY sectionOrder, exerciseOrder")
    suspend fun getActiveDefinitions(): List<ExerciseDefinitionEntity>

    @Query("SELECT * FROM exercise_definitions WHERE exerciseId = :exerciseId LIMIT 1")
    suspend fun getDefinition(exerciseId: String): ExerciseDefinitionEntity?

    @Insert
    suspend fun insertDefinition(definition: ExerciseDefinitionEntity)

    @Update
    suspend fun updateDefinition(definition: ExerciseDefinitionEntity)

    @Query("SELECT * FROM exercise_definitions WHERE exerciseId IN (:ids)")
    suspend fun getDefinitionsByIds(ids: List<String>): List<ExerciseDefinitionEntity>

    @Query("SELECT * FROM exercise_definitions")
    suspend fun getAllDefinitions(): List<ExerciseDefinitionEntity>

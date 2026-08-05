package com.example.dailymobilitytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.dailymobilitytracker.data.local.entity.ExerciseDefinitionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDefinitionDao {
    @Query("SELECT * FROM exercise_definitions ORDER BY sectionOrder, exerciseOrder")
    fun getAllDefinitionsFlow(): Flow<List<ExerciseDefinitionEntity>>

    @Query(
        """
        SELECT e.* FROM exercise_definitions e
        INNER JOIN workout_sections s ON e.sectionId = s.sectionId
        WHERE e.active = 1 AND s.active = 1
        ORDER BY e.sectionOrder, e.exerciseOrder
        """
    )
    fun getActiveDefinitionsFlow(): Flow<List<ExerciseDefinitionEntity>>

    @Query(
        """
        SELECT e.* FROM exercise_definitions e
        INNER JOIN workout_sections s ON e.sectionId = s.sectionId
        WHERE e.active = 1 AND s.active = 1
        ORDER BY e.sectionOrder, e.exerciseOrder
        """
    )
    suspend fun getActiveDefinitions(): List<ExerciseDefinitionEntity>

    @Query("SELECT * FROM exercise_definitions WHERE exerciseId = :exerciseId LIMIT 1")
    suspend fun getDefinition(exerciseId: String): ExerciseDefinitionEntity?

    @Query("SELECT * FROM exercise_definitions WHERE sectionId = :sectionId ORDER BY exerciseOrder")
    suspend fun getDefinitionsForSection(sectionId: String): List<ExerciseDefinitionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDefinition(definition: ExerciseDefinitionEntity): Long

    @Insert
    suspend fun insertDefinition(definition: ExerciseDefinitionEntity): Long

    @Update
    suspend fun updateDefinition(definition: ExerciseDefinitionEntity)

    @Query("SELECT * FROM exercise_definitions WHERE exerciseId IN (:ids)")
    suspend fun getDefinitionsByIds(ids: List<String>): List<ExerciseDefinitionEntity>

    @Query("SELECT * FROM exercise_definitions")
    suspend fun getAllDefinitions(): List<ExerciseDefinitionEntity>

    @Query("DELETE FROM exercise_definitions")
    suspend fun clear()
}

package com.example.dailymobilitytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.example.dailymobilitytracker.data.local.entity.WorkoutSectionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutSectionDao {
    @Query("SELECT * FROM workout_sections ORDER BY displayOrder ASC")
    fun observeSections(): Flow<List<WorkoutSectionEntity>>

    @Query("SELECT * FROM workout_sections WHERE active = 1 ORDER BY displayOrder ASC")
    fun observeActiveSections(): Flow<List<WorkoutSectionEntity>>

    @Query("SELECT * FROM workout_sections ORDER BY displayOrder ASC")
    suspend fun getAllSections(): List<WorkoutSectionEntity>

    @Query("SELECT * FROM workout_sections WHERE active = 1 ORDER BY displayOrder ASC")
    suspend fun getActiveSections(): List<WorkoutSectionEntity>

    @Query("SELECT * FROM workout_sections WHERE sectionId = :sectionId LIMIT 1")
    suspend fun getSection(sectionId: String): WorkoutSectionEntity?

    @Upsert
    suspend fun upsert(section: WorkoutSectionEntity)

    @Upsert
    suspend fun upsertAll(sections: List<WorkoutSectionEntity>)

    @Update
    suspend fun update(section: WorkoutSectionEntity)

    @Query("DELETE FROM workout_sections")
    suspend fun clear()
}

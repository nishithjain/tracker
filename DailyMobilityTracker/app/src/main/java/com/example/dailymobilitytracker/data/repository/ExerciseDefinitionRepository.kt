package com.example.dailymobilitytracker.data.repository

import com.example.dailymobilitytracker.data.local.dao.ExerciseDefinitionDao
import com.example.dailymobilitytracker.data.local.entity.ExerciseDefinitionEntity
import kotlinx.coroutines.flow.Flow

class ExerciseDefinitionRepository(private val dao: ExerciseDefinitionDao) {
    fun getAllDefinitionsFlow(): Flow<List<ExerciseDefinitionEntity>> = dao.getAllDefinitionsFlow()
    suspend fun getActiveDefinitions(): List<ExerciseDefinitionEntity> = dao.getActiveDefinitions()
    suspend fun getDefinition(exerciseId: String): ExerciseDefinitionEntity? = dao.getDefinition(exerciseId)
    suspend fun insertDefinition(definition: ExerciseDefinitionEntity): Long = dao.insertDefinition(definition)
    suspend fun updateDefinition(definition: ExerciseDefinitionEntity) = dao.updateDefinition(definition)
    suspend fun getAllDefinitions(): List<ExerciseDefinitionEntity> = dao.getAllDefinitions()
    suspend fun getDefinitionsByIds(ids: List<String>): List<ExerciseDefinitionEntity> = dao.getDefinitionsByIds(ids)
}

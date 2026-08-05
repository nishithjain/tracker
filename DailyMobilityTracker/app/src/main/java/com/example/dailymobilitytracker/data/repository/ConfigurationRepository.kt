package com.example.dailymobilitytracker.data.repository

import com.example.dailymobilitytracker.data.config.WorkoutConfigLoader
import com.example.dailymobilitytracker.data.config.WorkoutConfigValidator
import com.example.dailymobilitytracker.data.local.entity.ExerciseDefinitionEntity
import java.time.LocalDateTime

class ConfigurationRepository(
    private val exerciseDefinitionRepository: ExerciseDefinitionRepository,
    private val configLoader: WorkoutConfigLoader,
    private val configValidator: WorkoutConfigValidator
) {
    suspend fun synchronize(configurationVersion: Int): Result<String> {
        return when (val configResult = configLoader.loadConfig()) {
            is Result.Error -> Result.Error(configResult.message)
            is Result.Success -> {
                val config = configResult.data
                val validation = configValidator.validate(config)
                when (validation) {
                    is Result.Error -> Result.Error(validation.message)
                    is Result.Success -> {
                        val now = LocalDateTime.now()
                        config.sections.forEach { section ->
                            section.exercises.forEach { exercise ->
                                val existing = exerciseDefinitionRepository.getDefinition(exercise.id)
                                val entity = ExerciseDefinitionEntity(
                                    exerciseId = exercise.id,
                                    sectionId = section.id,
                                    sectionName = section.name,
                                    exerciseName = exercise.name,
                                    trackingType = exercise.trackingType,
                                    targetReps = exercise.targetReps,
                                    targetSeconds = exercise.targetSeconds,
                                    minimumSeconds = exercise.minimumSeconds,
                                    maximumSeconds = exercise.maximumSeconds,
                                    perSide = exercise.perSide,
                                    exerciseOrder = exercise.order,
                                    sectionOrder = section.order,
                                    instructions = exercise.instructions,
                                    active = exercise.active,
                                    configurationVersion = configurationVersion,
                                    createdAt = existing?.createdAt ?: now,
                                    updatedAt = now
                                )
                                if (existing == null) {
                                    exerciseDefinitionRepository.insertDefinition(entity)
                                } else if (existing != entity) {
                                    exerciseDefinitionRepository.updateDefinition(entity)
                                }
                            }
                        }
                        Result.Success("Configuration synchronized.")
                    }
                }
            }
        }
    }
}

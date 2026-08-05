package com.example.dailymobilitytracker.domain.usecase

import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.config.WorkoutConfig
import com.example.dailymobilitytracker.data.repository.ConfigurationRepository
import com.example.dailymobilitytracker.data.repository.ConfigurationSyncResult
import com.example.dailymobilitytracker.domain.ExerciseInput
import com.example.dailymobilitytracker.domain.SectionInput
import com.example.dailymobilitytracker.domain.WorkoutDetailsInput
import com.example.dailymobilitytracker.domain.model.ConfigurationInfo
import com.example.dailymobilitytracker.domain.model.EditableWorkout
import com.example.dailymobilitytracker.domain.model.ExportPayload
import com.example.dailymobilitytracker.domain.model.ImportPreview
import kotlinx.coroutines.flow.Flow

class ConfigurationSyncUseCase(
    private val configurationRepository: ConfigurationRepository
) {
    suspend fun synchronize(): Result<ConfigurationSyncResult> =
        configurationRepository.ensureInitialized()

    suspend fun configurationInfo(): Result<ConfigurationInfo> =
        configurationRepository.configurationInfo()

    fun observeEditableWorkout(): Flow<EditableWorkout?> =
        configurationRepository.observeEditableWorkout()

    suspend fun getEditableWorkout(): Result<EditableWorkout> =
        configurationRepository.getEditableWorkout()

    suspend fun updateWorkoutDetails(input: WorkoutDetailsInput): Result<Unit> =
        configurationRepository.updateWorkoutDetails(input)

    suspend fun addSection(input: SectionInput): Result<String> =
        configurationRepository.addSection(input)

    suspend fun updateSection(sectionId: String, input: SectionInput): Result<Unit> =
        configurationRepository.updateSection(sectionId, input)

    suspend fun deactivateSection(sectionId: String): Result<Unit> =
        configurationRepository.deactivateSection(sectionId)

    suspend fun reorderSections(orderedIds: List<String>): Result<Unit> =
        configurationRepository.reorderSections(orderedIds)

    suspend fun addExercise(input: ExerciseInput): Result<String> =
        configurationRepository.addExercise(input)

    suspend fun updateExercise(exerciseId: String, input: ExerciseInput): Result<Unit> =
        configurationRepository.updateExercise(exerciseId, input)

    suspend fun duplicateExercise(exerciseId: String): Result<String> =
        configurationRepository.duplicateExercise(exerciseId)

    suspend fun deactivateExercise(exerciseId: String): Result<Unit> =
        configurationRepository.deactivateExercise(exerciseId)

    suspend fun reorderExercises(sectionId: String, orderedIds: List<String>): Result<Unit> =
        configurationRepository.reorderExercises(sectionId, orderedIds)

    suspend fun moveExercise(exerciseId: String, targetSectionId: String): Result<Unit> =
        configurationRepository.moveExercise(exerciseId, targetSectionId)

    suspend fun exportJson(includeInactive: Boolean): Result<ExportPayload> =
        configurationRepository.exportJson(includeInactive)

    suspend fun prepareImport(text: String): Result<Pair<WorkoutConfig, ImportPreview>> =
        configurationRepository.prepareImport(text)

    suspend fun applyImport(config: WorkoutConfig): Result<ConfigurationSyncResult> =
        configurationRepository.applyImport(config)

    suspend fun restoreDefault(): Result<ConfigurationSyncResult> =
        configurationRepository.restoreDefault()
}

package com.example.dailymobilitytracker.data.repository

import android.util.Log
import androidx.room.withTransaction
import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.config.WorkoutConfig
import com.example.dailymobilitytracker.data.config.WorkoutConfigJson
import com.example.dailymobilitytracker.data.config.WorkoutConfigLoader
import com.example.dailymobilitytracker.data.config.WorkoutConfigValidator
import com.example.dailymobilitytracker.data.config.WorkoutExercise
import com.example.dailymobilitytracker.data.config.WorkoutInfo
import com.example.dailymobilitytracker.data.config.WorkoutSection
import com.example.dailymobilitytracker.data.local.AppDatabase
import com.example.dailymobilitytracker.data.local.dao.WorkoutConfigurationDao
import com.example.dailymobilitytracker.data.local.dao.WorkoutSectionDao
import com.example.dailymobilitytracker.data.local.entity.ConfigurationSource
import com.example.dailymobilitytracker.data.local.entity.ExerciseDefinitionEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutConfigurationEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutSectionEntity
import com.example.dailymobilitytracker.domain.IdGenerator
import com.example.dailymobilitytracker.domain.TargetTextFormatter
import com.example.dailymobilitytracker.domain.ExerciseInput
import com.example.dailymobilitytracker.domain.SectionInput
import com.example.dailymobilitytracker.domain.WorkoutDetailsInput
import com.example.dailymobilitytracker.domain.WorkoutEditorValidator
import com.example.dailymobilitytracker.domain.model.ConfigurationInfo
import com.example.dailymobilitytracker.domain.model.EditableExercise
import com.example.dailymobilitytracker.domain.model.EditableSection
import com.example.dailymobilitytracker.domain.model.EditableWorkout
import com.example.dailymobilitytracker.domain.model.ExportPayload
import com.example.dailymobilitytracker.domain.model.ImportPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDateTime

data class ConfigurationSyncResult(
    val schemaVersion: Int,
    val sectionCount: Int,
    val activeExerciseCount: Int,
    val added: Int,
    val updated: Int,
    val unchanged: Int,
    val deactivated: Int,
    val message: String,
    val seeded: Boolean = false
)

class ConfigurationRepository(
    private val database: AppDatabase,
    private val configurationDao: WorkoutConfigurationDao,
    private val sectionDao: WorkoutSectionDao,
    private val exerciseDefinitionRepository: ExerciseDefinitionRepository,
    private val configLoader: WorkoutConfigLoader,
    private val configValidator: WorkoutConfigValidator,
    private val dateTimeProvider: DateTimeProvider
) {
    fun observeConfiguration(): Flow<WorkoutConfigurationEntity?> = configurationDao.observeConfiguration()
    fun observeSections(): Flow<List<WorkoutSectionEntity>> = sectionDao.observeSections()

    fun observeEditableWorkout(): Flow<EditableWorkout?> =
        combine(
            configurationDao.observeConfiguration(),
            sectionDao.observeSections(),
            exerciseDefinitionRepository.getAllDefinitionsFlow()
        ) { config, sections, exercises ->
            if (config == null) null else toEditableWorkout(config, sections, exercises)
        }

    /**
     * Seed from assets only when no active configuration exists.
     * Never overwrites user-edited / imported configuration.
     */
    suspend fun ensureInitialized(): Result<ConfigurationSyncResult> {
        val existing = configurationDao.getConfiguration()
        if (existing != null) {
            val active = exerciseDefinitionRepository.getActiveDefinitions().size
            val sections = sectionDao.getActiveSections().size
            return Result.Success(
                ConfigurationSyncResult(
                    schemaVersion = existing.schemaVersion,
                    sectionCount = sections,
                    activeExerciseCount = active,
                    added = 0,
                    updated = 0,
                    unchanged = active,
                    deactivated = 0,
                    message = "Using Room workout configuration.",
                    seeded = false
                )
            )
        }

        // Migrated DB may have exercises but no config row — rebuild metadata from definitions.
        val legacy = exerciseDefinitionRepository.getAllDefinitions()
        if (legacy.isNotEmpty()) {
            return rebuildMetadataFromDefinitions(legacy)
        }

        return when (val loaded = configLoader.loadConfig()) {
            is Result.Error -> loaded
            is Result.Success -> when (val validated = configValidator.validate(loaded.data)) {
                is Result.Error -> validated
                is Result.Success -> applyConfig(
                    config = validated.data,
                    source = ConfigurationSource.ASSET_DEFAULT,
                    deactivateMissing = true,
                    replaceWorkoutId = true
                ).let { result ->
                    when (result) {
                        is Result.Error -> result
                        is Result.Success -> Result.Success(result.data.copy(seeded = true, message = "Default workout loaded from assets."))
                    }
                }
            }
        }
    }

    suspend fun configurationInfo(): Result<ConfigurationInfo> {
        return when (val init = ensureInitialized()) {
            is Result.Error -> init
            is Result.Success -> {
                val config = configurationDao.getConfiguration()
                    ?: return Result.Error("Workout configuration is missing.")
                val sections = sectionDao.getAllSections()
                val activeExercises = exerciseDefinitionRepository.getActiveDefinitions()
                Result.Success(
                    ConfigurationInfo(
                        workoutId = config.workoutId,
                        workoutName = config.name,
                        workoutDescription = config.description,
                        schemaVersion = config.schemaVersion,
                        configurationRevision = config.configurationRevision,
                        source = config.source,
                        sectionCount = sections.size,
                        activeSectionCount = sections.count { it.active },
                        activeExerciseCount = activeExercises.size,
                        lastUpdated = config.updatedAt,
                        statusMessage = init.data.message
                    )
                )
            }
        }
    }

    suspend fun getEditableWorkout(): Result<EditableWorkout> {
        return when (val init = ensureInitialized()) {
            is Result.Error -> init
            is Result.Success -> {
                val config = configurationDao.getConfiguration()
                    ?: return Result.Error("Workout configuration is missing.")
                val sections = sectionDao.getAllSections()
                val exercises = exerciseDefinitionRepository.getAllDefinitions()
                Result.Success(toEditableWorkout(config, sections, exercises))
            }
        }
    }

    suspend fun updateWorkoutDetails(input: WorkoutDetailsInput): Result<Unit> {
        val validated = WorkoutEditorValidator.validateWorkoutDetails(input).getOrElse {
            return Result.Error(it.message ?: "Invalid workout details.")
        }
        return try {
            database.withTransaction {
                val current = requireConfig()
                configurationDao.upsert(
                    current.copy(
                        name = validated.name,
                        description = validated.description,
                        source = ConfigurationSource.USER_EDITED,
                        configurationRevision = current.configurationRevision + 1,
                        updatedAt = dateTimeProvider.now()
                    )
                )
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Unable to save workout details: ${exception.message}")
        }
    }

    suspend fun addSection(input: SectionInput): Result<String> {
        val validated = WorkoutEditorValidator.validateSection(input).getOrElse {
            return Result.Error(it.message ?: "Invalid section.")
        }
        return try {
            database.withTransaction {
                val config = requireConfig()
                val existingIds = sectionDao.getAllSections().map { it.sectionId }.toSet()
                val sectionId = IdGenerator.uniqueId(validated.name, existingIds)
                val order = (sectionDao.getAllSections().maxOfOrNull { it.displayOrder } ?: 0) + 1
                val now = dateTimeProvider.now()
                sectionDao.upsert(
                    WorkoutSectionEntity(
                        sectionId = sectionId,
                        workoutId = config.workoutId,
                        name = validated.name,
                        description = validated.description,
                        displayOrder = order,
                        active = validated.active,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                bumpRevision(config, now)
                sectionId
            }.let { Result.Success(it) }
        } catch (exception: Exception) {
            Result.Error("Unable to add section: ${exception.message}")
        }
    }

    suspend fun updateSection(sectionId: String, input: SectionInput): Result<Unit> {
        val validated = WorkoutEditorValidator.validateSection(input).getOrElse {
            return Result.Error(it.message ?: "Invalid section.")
        }
        return try {
            database.withTransaction {
                val config = requireConfig()
                val existing = sectionDao.getSection(sectionId)
                    ?: throw IllegalArgumentException("Section not found.")
                val now = dateTimeProvider.now()
                sectionDao.update(
                    existing.copy(
                        name = validated.name,
                        description = validated.description,
                        active = validated.active,
                        updatedAt = now
                    )
                )
                // Keep denormalized section names on exercises current for future workouts.
                exerciseDefinitionRepository.getDefinitionsForSection(sectionId).forEach { exercise ->
                    exerciseDefinitionRepository.updateDefinition(
                        exercise.copy(sectionName = validated.name, sectionOrder = existing.displayOrder, updatedAt = now)
                    )
                }
                if (!validated.active) {
                    exerciseDefinitionRepository.getDefinitionsForSection(sectionId).forEach { exercise ->
                        if (exercise.active) {
                            exerciseDefinitionRepository.updateDefinition(
                                exercise.copy(active = false, updatedAt = now)
                            )
                        }
                    }
                }
                bumpRevision(config, now)
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Unable to update section: ${exception.message}")
        }
    }

    suspend fun deactivateSection(sectionId: String): Result<Unit> {
        val section = sectionDao.getSection(sectionId) ?: return Result.Error("Section not found.")
        return updateSection(
            sectionId,
            SectionInput(name = section.name, description = section.description, active = false)
        )
    }

    suspend fun reorderSections(orderedIds: List<String>): Result<Unit> {
        return try {
            database.withTransaction {
                val config = requireConfig()
                val now = dateTimeProvider.now()
                orderedIds.forEachIndexed { index, id ->
                    val section = sectionDao.getSection(id) ?: return@forEachIndexed
                    val order = index + 1
                    sectionDao.update(section.copy(displayOrder = order, updatedAt = now))
                    exerciseDefinitionRepository.getDefinitionsForSection(id).forEach { exercise ->
                        exerciseDefinitionRepository.updateDefinition(
                            exercise.copy(sectionOrder = order, updatedAt = now)
                        )
                    }
                }
                bumpRevision(config, now)
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Unable to reorder sections: ${exception.message}")
        }
    }

    suspend fun addExercise(input: ExerciseInput): Result<String> {
        val validated = WorkoutEditorValidator.validateExercise(input).getOrElse {
            return Result.Error(it.message ?: "Invalid exercise.")
        }
        return try {
            database.withTransaction {
                val config = requireConfig()
                val section = sectionDao.getSection(validated.sectionId)
                    ?: throw IllegalArgumentException("Section not found.")
                if (!section.active && validated.active) {
                    throw IllegalArgumentException("Cannot add an active exercise to an inactive section.")
                }
                val existingIds = exerciseDefinitionRepository.getAllDefinitions().map { it.exerciseId }.toSet()
                val exerciseId = IdGenerator.uniqueId(validated.name, existingIds)
                val order = (exerciseDefinitionRepository.getDefinitionsForSection(section.sectionId)
                    .maxOfOrNull { it.exerciseOrder } ?: 0) + 1
                val now = dateTimeProvider.now()
                exerciseDefinitionRepository.insertDefinition(
                    ExerciseDefinitionEntity(
                        exerciseId = exerciseId,
                        workoutId = config.workoutId,
                        sectionId = section.sectionId,
                        sectionName = section.name,
                        exerciseName = validated.name,
                        trackingType = validated.trackingType,
                        targetReps = validated.targetReps,
                        targetSeconds = validated.targetSeconds,
                        minimumSeconds = validated.minimumSeconds,
                        maximumSeconds = validated.maximumSeconds,
                        perSide = validated.perSide,
                        customTargetText = validated.customTargetText,
                        exerciseOrder = order,
                        sectionOrder = section.displayOrder,
                        instructions = validated.instructions,
                        active = validated.active,
                        configurationVersion = config.configurationRevision + 1,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                bumpRevision(config, now)
                exerciseId
            }.let { Result.Success(it) }
        } catch (exception: Exception) {
            Result.Error("Unable to add exercise: ${exception.message}")
        }
    }

    suspend fun updateExercise(exerciseId: String, input: ExerciseInput): Result<Unit> {
        val validated = WorkoutEditorValidator.validateExercise(input).getOrElse {
            return Result.Error(it.message ?: "Invalid exercise.")
        }
        return try {
            database.withTransaction {
                val config = requireConfig()
                val existing = exerciseDefinitionRepository.getDefinition(exerciseId)
                    ?: throw IllegalArgumentException("Exercise not found.")
                val section = sectionDao.getSection(validated.sectionId)
                    ?: throw IllegalArgumentException("Section not found.")
                val now = dateTimeProvider.now()
                exerciseDefinitionRepository.updateDefinition(
                    existing.copy(
                        sectionId = section.sectionId,
                        sectionName = section.name,
                        sectionOrder = section.displayOrder,
                        exerciseName = validated.name,
                        trackingType = validated.trackingType,
                        targetReps = validated.targetReps,
                        targetSeconds = validated.targetSeconds,
                        minimumSeconds = validated.minimumSeconds,
                        maximumSeconds = validated.maximumSeconds,
                        perSide = validated.perSide,
                        customTargetText = validated.customTargetText,
                        instructions = validated.instructions,
                        active = validated.active,
                        configurationVersion = config.configurationRevision + 1,
                        updatedAt = now
                    )
                )
                bumpRevision(config, now)
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Unable to update exercise: ${exception.message}")
        }
    }

    suspend fun duplicateExercise(exerciseId: String): Result<String> {
        val existing = exerciseDefinitionRepository.getDefinition(exerciseId)
            ?: return Result.Error("Exercise not found.")
        return addExercise(
            ExerciseInput(
                name = "${existing.exerciseName} Copy",
                sectionId = existing.sectionId,
                trackingType = existing.trackingType,
                targetReps = existing.targetReps,
                targetSeconds = existing.targetSeconds,
                minimumSeconds = existing.minimumSeconds,
                maximumSeconds = existing.maximumSeconds,
                perSide = existing.perSide,
                customTargetText = existing.customTargetText,
                instructions = existing.instructions,
                active = existing.active
            )
        )
    }

    suspend fun deactivateExercise(exerciseId: String): Result<Unit> {
        val existing = exerciseDefinitionRepository.getDefinition(exerciseId)
            ?: return Result.Error("Exercise not found.")
        return updateExercise(
            exerciseId,
            ExerciseInput(
                name = existing.exerciseName,
                sectionId = existing.sectionId,
                trackingType = existing.trackingType,
                targetReps = existing.targetReps,
                targetSeconds = existing.targetSeconds,
                minimumSeconds = existing.minimumSeconds,
                maximumSeconds = existing.maximumSeconds,
                perSide = existing.perSide,
                customTargetText = existing.customTargetText,
                instructions = existing.instructions,
                active = false
            )
        )
    }

    suspend fun reorderExercises(sectionId: String, orderedIds: List<String>): Result<Unit> {
        return try {
            database.withTransaction {
                val config = requireConfig()
                val now = dateTimeProvider.now()
                orderedIds.forEachIndexed { index, id ->
                    val exercise = exerciseDefinitionRepository.getDefinition(id) ?: return@forEachIndexed
                    if (exercise.sectionId != sectionId) return@forEachIndexed
                    exerciseDefinitionRepository.updateDefinition(
                        exercise.copy(exerciseOrder = index + 1, updatedAt = now)
                    )
                }
                bumpRevision(config, now)
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Unable to reorder exercises: ${exception.message}")
        }
    }

    suspend fun moveExercise(exerciseId: String, targetSectionId: String): Result<Unit> {
        val existing = exerciseDefinitionRepository.getDefinition(exerciseId)
            ?: return Result.Error("Exercise not found.")
        return updateExercise(
            exerciseId,
            ExerciseInput(
                name = existing.exerciseName,
                sectionId = targetSectionId,
                trackingType = existing.trackingType,
                targetReps = existing.targetReps,
                targetSeconds = existing.targetSeconds,
                minimumSeconds = existing.minimumSeconds,
                maximumSeconds = existing.maximumSeconds,
                perSide = existing.perSide,
                customTargetText = existing.customTargetText,
                instructions = existing.instructions,
                active = existing.active
            )
        )
    }

    suspend fun exportJson(includeInactive: Boolean): Result<ExportPayload> {
        return when (val workout = getEditableWorkout()) {
            is Result.Error -> workout
            is Result.Success -> {
                val config = toWorkoutConfig(workout.data, includeInactive)
                val text = WorkoutConfigJson.encode(config)
                val stamp = dateTimeProvider.formatFileTimestamp(dateTimeProvider.now())
                Result.Success(
                    ExportPayload(
                        filename = "workouts_$stamp.json",
                        mimeType = "application/json",
                        bytes = text.toByteArray(Charsets.UTF_8)
                    )
                )
            }
        }
    }

    suspend fun prepareImport(text: String, maxBytes: Int = MAX_IMPORT_BYTES): Result<Pair<WorkoutConfig, ImportPreview>> {
        if (text.toByteArray(Charsets.UTF_8).size > maxBytes) {
            return Result.Error("The selected file is too large. Maximum size is ${maxBytes / 1024} KB.")
        }
        return when (val parsed = configLoader.loadConfigFromText(text)) {
            is Result.Error -> parsed
            is Result.Success -> when (val validated = configValidator.validate(parsed.data)) {
                is Result.Error -> validated
                is Result.Success -> {
                    val preview = buildImportPreview(validated.data)
                    Result.Success(validated.data to preview)
                }
            }
        }
    }

    suspend fun applyImport(config: WorkoutConfig): Result<ConfigurationSyncResult> =
        applyConfig(config, source = ConfigurationSource.IMPORTED, deactivateMissing = true, replaceWorkoutId = true)

    suspend fun restoreDefault(): Result<ConfigurationSyncResult> {
        return when (val loaded = configLoader.loadConfig()) {
            is Result.Error -> loaded
            is Result.Success -> when (val validated = configValidator.validate(loaded.data)) {
                is Result.Error -> validated
                is Result.Success -> applyConfig(
                    config = validated.data,
                    source = ConfigurationSource.ASSET_DEFAULT,
                    deactivateMissing = true,
                    replaceWorkoutId = true
                )
            }
        }
    }

    private suspend fun rebuildMetadataFromDefinitions(
        definitions: List<ExerciseDefinitionEntity>
    ): Result<ConfigurationSyncResult> {
        return try {
            database.withTransaction {
                val now = dateTimeProvider.now()
                val workoutId = definitions.firstOrNull()?.workoutId ?: "daily_mobility_routine"
                configurationDao.upsert(
                    WorkoutConfigurationEntity(
                        workoutId = workoutId,
                        name = "Daily Mobility Routine",
                        description = "Migrated from existing exercise definitions",
                        schemaVersion = 1,
                        configurationRevision = 1,
                        source = ConfigurationSource.USER_EDITED,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                definitions.groupBy { it.sectionId }.forEach { (sectionId, exercises) ->
                    val first = exercises.minBy { it.sectionOrder }
                    sectionDao.upsert(
                        WorkoutSectionEntity(
                            sectionId = sectionId,
                            workoutId = workoutId,
                            name = first.sectionName,
                            description = "",
                            displayOrder = first.sectionOrder,
                            active = exercises.any { it.active },
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
            val active = exerciseDefinitionRepository.getActiveDefinitions().size
            Result.Success(
                ConfigurationSyncResult(
                    schemaVersion = 1,
                    sectionCount = sectionDao.getAllSections().size,
                    activeExerciseCount = active,
                    added = 0,
                    updated = 0,
                    unchanged = definitions.size,
                    deactivated = 0,
                    message = "Workout metadata rebuilt from existing definitions.",
                    seeded = false
                )
            )
        } catch (exception: Exception) {
            Result.Error("Unable to rebuild workout metadata: ${exception.message}")
        }
    }

    private suspend fun applyConfig(
        config: WorkoutConfig,
        source: String,
        deactivateMissing: Boolean,
        replaceWorkoutId: Boolean
    ): Result<ConfigurationSyncResult> {
        return try {
            var added = 0
            var updated = 0
            var unchanged = 0
            var deactivated = 0
            database.withTransaction {
                val now = dateTimeProvider.now()
                val previous = configurationDao.getConfiguration()
                val revision = (previous?.configurationRevision ?: 0) + 1
                val workoutId = if (replaceWorkoutId || previous == null) config.workout.id else previous.workoutId

                // Avoid leaving a second configuration row when the workout ID changes.
                // Clearing cascades old sections; they are re-written below in this transaction.
                if (previous != null && previous.workoutId != workoutId) {
                    configurationDao.clear()
                }

                configurationDao.upsert(
                    WorkoutConfigurationEntity(
                        workoutId = workoutId,
                        name = config.workout.name,
                        description = config.workout.description,
                        schemaVersion = config.schemaVersion,
                        configurationRevision = revision,
                        source = source,
                        createdAt = previous?.createdAt ?: now,
                        updatedAt = now
                    )
                )

                val seenSectionIds = mutableSetOf<String>()
                val seenExerciseIds = mutableSetOf<String>()

                config.sections.forEach { section ->
                    seenSectionIds += section.id
                    val existingSection = sectionDao.getSection(section.id)
                    sectionDao.upsert(
                        WorkoutSectionEntity(
                            sectionId = section.id,
                            workoutId = workoutId,
                            name = section.name,
                            description = section.description,
                            displayOrder = section.order,
                            active = section.active,
                            createdAt = existingSection?.createdAt ?: now,
                            updatedAt = now
                        )
                    )

                    section.exercises.forEach { exercise ->
                        seenExerciseIds += exercise.id
                        val existing = exerciseDefinitionRepository.getDefinition(exercise.id)
                        val entity = ExerciseDefinitionEntity(
                            exerciseId = exercise.id,
                            workoutId = workoutId,
                            sectionId = section.id,
                            sectionName = section.name,
                            exerciseName = exercise.name,
                            trackingType = exercise.trackingType,
                            targetReps = exercise.targetReps,
                            targetSeconds = exercise.targetSeconds,
                            minimumSeconds = exercise.minimumSeconds,
                            maximumSeconds = exercise.maximumSeconds,
                            perSide = exercise.perSide,
                            customTargetText = exercise.customTargetText,
                            exerciseOrder = exercise.order,
                            sectionOrder = section.order,
                            instructions = exercise.instructions,
                            active = exercise.active && section.active,
                            configurationVersion = revision,
                            createdAt = existing?.createdAt ?: now,
                            updatedAt = now
                        )
                        when {
                            existing == null -> {
                                exerciseDefinitionRepository.insertDefinition(entity)
                                added++
                            }
                            contentChanged(existing, entity) -> {
                                exerciseDefinitionRepository.updateDefinition(entity.copy(createdAt = existing.createdAt))
                                updated++
                            }
                            else -> unchanged++
                        }
                    }
                }

                if (deactivateMissing) {
                    sectionDao.getAllSections().forEach { section ->
                        if (section.sectionId !in seenSectionIds && section.active) {
                            sectionDao.update(section.copy(active = false, updatedAt = now))
                            deactivated++
                        }
                    }
                    exerciseDefinitionRepository.getAllDefinitions().forEach { exercise ->
                        if (exercise.exerciseId !in seenExerciseIds && exercise.active) {
                            exerciseDefinitionRepository.updateDefinition(
                                exercise.copy(active = false, updatedAt = now)
                            )
                            deactivated++
                        }
                    }
                }
            }

            val activeCount = exerciseDefinitionRepository.getActiveDefinitions().size
            val result = ConfigurationSyncResult(
                schemaVersion = config.schemaVersion,
                sectionCount = config.sections.size,
                activeExerciseCount = activeCount,
                added = added,
                updated = updated,
                unchanged = unchanged,
                deactivated = deactivated,
                message = "Configuration applied."
            )
            Log.i(TAG, "Config apply: added=$added updated=$updated unchanged=$unchanged deactivated=$deactivated source=$source")
            Result.Success(result)
        } catch (exception: Exception) {
            Result.Error("Unable to apply workout configuration: ${exception.message}")
        }
    }

    private suspend fun buildImportPreview(config: WorkoutConfig): ImportPreview {
        val sections = sectionDao.getAllSections()
        val exercises = exerciseDefinitionRepository.getAllDefinitions()
        val existingSectionIds = sections.map { it.sectionId }.toSet()
        val existingExerciseIds = exercises.map { it.exerciseId }.toSet()
        val incomingSectionIds = config.sections.map { it.id }.toSet()
        val incomingExerciseIds = config.sections.flatMap { section -> section.exercises.map { it.id } }.toSet()

        val addedSections = incomingSectionIds.count { it !in existingSectionIds }
        val updatedSections = incomingSectionIds.count { it in existingSectionIds }
        val deactivatedSections = existingSectionIds.count { it !in incomingSectionIds && sections.first { s -> s.sectionId == it }.active }

        val addedExercises = incomingExerciseIds.count { it !in existingExerciseIds }
        val updatedExercises = incomingExerciseIds.count { it in existingExerciseIds }
        val deactivatedExercises = existingExerciseIds.count {
            it !in incomingExerciseIds && exercises.first { e -> e.exerciseId == it }.active
        }

        return ImportPreview(
            workoutName = config.workout.name,
            schemaVersion = config.schemaVersion,
            sectionCount = config.sections.size,
            exerciseCount = incomingExerciseIds.size,
            activeExerciseCount = config.sections.sumOf { section -> section.exercises.count { it.active && section.active } },
            addedSections = addedSections,
            updatedSections = updatedSections,
            deactivatedSections = deactivatedSections,
            addedExercises = addedExercises,
            updatedExercises = updatedExercises,
            deactivatedExercises = deactivatedExercises
        )
    }

    private fun toEditableWorkout(
        config: WorkoutConfigurationEntity,
        sections: List<WorkoutSectionEntity>,
        exercises: List<ExerciseDefinitionEntity>
    ): EditableWorkout {
        val editableSections = sections.sortedBy { it.displayOrder }.map { section ->
            val sectionExercises = exercises.filter { it.sectionId == section.sectionId }
            EditableSection(
                sectionId = section.sectionId,
                name = section.name,
                description = section.description,
                displayOrder = section.displayOrder,
                active = section.active,
                exerciseCount = sectionExercises.size,
                activeExerciseCount = sectionExercises.count { it.active }
            )
        }
        val editableExercises = exercises.sortedWith(compareBy({ it.sectionOrder }, { it.exerciseOrder })).map { exercise ->
            EditableExercise(
                exerciseId = exercise.exerciseId,
                sectionId = exercise.sectionId,
                sectionName = exercise.sectionName,
                name = exercise.exerciseName,
                trackingType = exercise.trackingType,
                targetReps = exercise.targetReps,
                targetSeconds = exercise.targetSeconds,
                minimumSeconds = exercise.minimumSeconds,
                maximumSeconds = exercise.maximumSeconds,
                perSide = exercise.perSide,
                customTargetText = exercise.customTargetText,
                instructions = exercise.instructions,
                exerciseOrder = exercise.exerciseOrder,
                active = exercise.active,
                targetText = TargetTextFormatter.format(exercise)
            )
        }
        return EditableWorkout(
            workoutId = config.workoutId,
            name = config.name,
            description = config.description,
            schemaVersion = config.schemaVersion,
            configurationRevision = config.configurationRevision,
            source = config.source,
            updatedAt = config.updatedAt,
            sections = editableSections,
            exercises = editableExercises
        )
    }

    private fun toWorkoutConfig(workout: EditableWorkout, includeInactive: Boolean): WorkoutConfig {
        val sections = workout.sections
            .filter { includeInactive || it.active }
            .map { section ->
                val exercises = workout.exercises
                    .filter { it.sectionId == section.sectionId }
                    .filter { includeInactive || it.active }
                    .sortedBy { it.exerciseOrder }
                    .map { exercise ->
                        WorkoutExercise(
                            id = exercise.exerciseId,
                            name = exercise.name,
                            order = exercise.exerciseOrder,
                            trackingType = exercise.trackingType,
                            targetReps = exercise.targetReps,
                            targetSeconds = exercise.targetSeconds,
                            minimumSeconds = exercise.minimumSeconds,
                            maximumSeconds = exercise.maximumSeconds,
                            perSide = exercise.perSide,
                            customTargetText = exercise.customTargetText,
                            instructions = exercise.instructions,
                            active = exercise.active
                        )
                    }
                WorkoutSection(
                    id = section.sectionId,
                    name = section.name,
                    description = section.description,
                    order = section.displayOrder,
                    active = section.active,
                    exercises = exercises
                )
            }
        return WorkoutConfig(
            schemaVersion = workout.schemaVersion,
            workout = WorkoutInfo(
                id = workout.workoutId,
                name = workout.name,
                description = workout.description
            ),
            sections = sections
        )
    }

    private fun contentChanged(existing: ExerciseDefinitionEntity, incoming: ExerciseDefinitionEntity): Boolean {
        return existing.copy(createdAt = incoming.createdAt, updatedAt = incoming.updatedAt, configurationVersion = incoming.configurationVersion) !=
            incoming.copy(createdAt = incoming.createdAt, updatedAt = incoming.updatedAt, configurationVersion = incoming.configurationVersion)
    }

    private suspend fun requireConfig(): WorkoutConfigurationEntity =
        configurationDao.getConfiguration() ?: throw IllegalStateException("Workout configuration is missing.")

    private suspend fun bumpRevision(config: WorkoutConfigurationEntity, now: LocalDateTime) {
        configurationDao.upsert(
            config.copy(
                configurationRevision = config.configurationRevision + 1,
                source = ConfigurationSource.USER_EDITED,
                updatedAt = now
            )
        )
    }

    companion object {
        private const val TAG = "ConfigurationRepository"
        const val MAX_IMPORT_BYTES = 1 * 1024 * 1024
    }
}

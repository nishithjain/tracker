package com.example.dailymobilitytracker.domain.usecase

import androidx.room.withTransaction
import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.local.AppDatabase
import com.example.dailymobilitytracker.data.local.entity.ExerciseCompletionEntity
import com.example.dailymobilitytracker.data.local.entity.ExerciseDefinitionEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutDayEntity
import com.example.dailymobilitytracker.data.repository.ExerciseDefinitionRepository
import com.example.dailymobilitytracker.data.repository.WorkoutRepository
import com.example.dailymobilitytracker.domain.DefaultWorkoutDatePolicy
import com.example.dailymobilitytracker.domain.GreetingHelper
import com.example.dailymobilitytracker.domain.ProgressCalculator
import com.example.dailymobilitytracker.domain.StreakCalculator
import com.example.dailymobilitytracker.domain.TargetTextFormatter
import com.example.dailymobilitytracker.domain.WorkoutDateMode
import com.example.dailymobilitytracker.domain.WorkoutDatePolicy
import com.example.dailymobilitytracker.domain.model.DashboardExercise
import com.example.dailymobilitytracker.domain.model.DashboardSection
import com.example.dailymobilitytracker.domain.model.DashboardUiModel
import com.example.dailymobilitytracker.domain.model.NotesSaveState
import com.example.dailymobilitytracker.domain.model.WorkoutStatus
import com.example.dailymobilitytracker.domain.settings.WorkoutEditingSettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutUseCase(
    private val database: AppDatabase,
    private val workoutRepository: WorkoutRepository,
    private val exerciseDefinitionRepository: ExerciseDefinitionRepository,
    private val dateTimeProvider: DateTimeProvider,
    private val workoutDatePolicy: WorkoutDatePolicy,
    private val workoutEditingSettings: WorkoutEditingSettingsRepository
) {
    fun observeDashboard(selectedDate: LocalDate, personName: String): Flow<DashboardUiModel> {
        val definitionsFlow = exerciseDefinitionRepository.getActiveDefinitionsFlow()
        return combine(
            definitionsFlow,
            workoutRepository.getWorkoutDayFlow(selectedDate),
            workoutEditingSettings.allowNonTodayEditing
        ) { activeDefinitions, day, allowNonTodayEditing ->
            Triple(activeDefinitions, day, allowNonTodayEditing)
        }.flatMapLatest { (activeDefinitions, day, allowNonTodayEditing) ->
            val completionsFlow = if (day == null) {
                flowOf(emptyList())
            } else {
                workoutRepository.getCompletionsForDayFlow(day.id)
            }
            completionsFlow.map { completions ->
                buildDashboard(
                    selectedDate = selectedDate,
                    personName = personName,
                    day = day,
                    activeDefinitions = activeDefinitions,
                    completions = completions,
                    allowNonTodayEditing = allowNonTodayEditing
                )
            }
        }
    }

    suspend fun loadDashboard(selectedDate: LocalDate, personName: String): DashboardUiModel {
        val day = workoutRepository.getWorkoutDay(selectedDate)
        val activeDefinitions = exerciseDefinitionRepository.getActiveDefinitions()
        val completions = if (day == null) emptyList() else workoutRepository.getCompletionsForDay(day.id)
        val allowNonTodayEditing = workoutEditingSettings.getAllowNonTodayEditing()
        return buildDashboard(
            selectedDate,
            personName,
            day,
            activeDefinitions,
            completions,
            allowNonTodayEditing
        )
    }

    private suspend fun buildDashboard(
        selectedDate: LocalDate,
        personName: String,
        day: WorkoutDayEntity?,
        activeDefinitions: List<ExerciseDefinitionEntity>,
        completions: List<ExerciseCompletionEntity>,
        allowNonTodayEditing: Boolean
    ): DashboardUiModel {
        val mode = workoutDatePolicy.dateMode(selectedDate)
        val isToday = mode == WorkoutDateMode.TODAY
        val isEditable = workoutDatePolicy.canEdit(selectedDate, allowNonTodayEditing)

        return when (mode) {
            WorkoutDateMode.PAST -> buildPastDashboard(
                selectedDate = selectedDate,
                personName = personName,
                day = day,
                activeDefinitions = activeDefinitions,
                completions = completions,
                isToday = isToday,
                isEditable = isEditable,
                allowNonTodayEditing = allowNonTodayEditing,
                dateMode = mode
            )
            WorkoutDateMode.FUTURE -> buildFutureDashboard(
                selectedDate = selectedDate,
                personName = personName,
                day = day,
                activeDefinitions = activeDefinitions,
                completions = completions,
                isToday = isToday,
                isEditable = isEditable,
                allowNonTodayEditing = allowNonTodayEditing,
                dateMode = mode
            )
            WorkoutDateMode.TODAY -> buildLiveDashboard(
                selectedDate = selectedDate,
                personName = personName,
                day = day,
                activeDefinitions = activeDefinitions,
                completions = completions,
                isToday = isToday,
                isEditable = isEditable,
                allowNonTodayEditing = allowNonTodayEditing,
                dateMode = mode
            )
        }
    }

    private suspend fun buildLiveDashboard(
        selectedDate: LocalDate,
        personName: String,
        day: WorkoutDayEntity?,
        activeDefinitions: List<ExerciseDefinitionEntity>,
        completions: List<ExerciseCompletionEntity>,
        isToday: Boolean,
        isEditable: Boolean,
        allowNonTodayEditing: Boolean,
        dateMode: WorkoutDateMode
    ): DashboardUiModel {
        val completionMap = completions.associateBy { it.exerciseId }
        val completedCount = activeDefinitions.count { definition ->
            completionMap[definition.exerciseId]?.completed == true
        }
        val totalCount = activeDefinitions.size
        val percentage = ProgressCalculator.percentage(completedCount, totalCount)
        val status = day?.status ?: ProgressCalculator.status(completedCount, totalCount)
        val sections = sectionsFromDefinitions(activeDefinitions, completionMap)
        return DashboardUiModel(
            greeting = GreetingHelper.greeting(personName, dateTimeProvider.now()),
            personName = personName,
            selectedDate = selectedDate,
            isToday = isToday,
            allowNonTodayEditing = allowNonTodayEditing,
            isEditable = isEditable,
            canRunLiveTimer = workoutDatePolicy.canRunLiveTimer(selectedDate),
            dateMode = dateMode,
            status = status,
            statusLabel = WorkoutStatus.displayLabel(status),
            completedCount = completedCount,
            totalCount = totalCount,
            remainingCount = ProgressCalculator.remaining(completedCount, totalCount),
            completionPercentage = percentage,
            currentStreak = currentStreak(),
            notes = day?.notes.orEmpty(),
            sections = sections,
            notesSaveState = NotesSaveState.Idle,
            hasRecordedWorkout = day != null
        )
    }

    private suspend fun buildPastDashboard(
        selectedDate: LocalDate,
        personName: String,
        day: WorkoutDayEntity?,
        activeDefinitions: List<ExerciseDefinitionEntity>,
        completions: List<ExerciseCompletionEntity>,
        isToday: Boolean,
        isEditable: Boolean,
        allowNonTodayEditing: Boolean,
        dateMode: WorkoutDateMode
    ): DashboardUiModel {
        if (day != null && completions.isNotEmpty()) {
            val sections = sectionsFromCompletions(completions)
            val completedCount = completions.count { it.completed }
            val totalCount = completions.size
            return DashboardUiModel(
                greeting = GreetingHelper.greeting(personName, dateTimeProvider.now()),
                personName = personName,
                selectedDate = selectedDate,
                isToday = isToday,
                allowNonTodayEditing = allowNonTodayEditing,
                isEditable = isEditable,
                canRunLiveTimer = workoutDatePolicy.canRunLiveTimer(selectedDate),
                dateMode = dateMode,
                status = day.status,
                statusLabel = WorkoutStatus.displayLabel(day.status),
                completedCount = completedCount,
                totalCount = totalCount,
                remainingCount = ProgressCalculator.remaining(completedCount, totalCount),
                completionPercentage = ProgressCalculator.percentage(completedCount, totalCount),
                currentStreak = currentStreak(),
                notes = day.notes,
                sections = sections,
                notesSaveState = NotesSaveState.Idle,
                hasRecordedWorkout = true
            )
        }

        // No historical completions: preview active configuration without creating rows.
        val sections = sectionsFromDefinitions(activeDefinitions, emptyMap())
        val totalCount = activeDefinitions.size
        return DashboardUiModel(
            greeting = GreetingHelper.greeting(personName, dateTimeProvider.now()),
            personName = personName,
            selectedDate = selectedDate,
            isToday = isToday,
            allowNonTodayEditing = allowNonTodayEditing,
            isEditable = isEditable,
            canRunLiveTimer = workoutDatePolicy.canRunLiveTimer(selectedDate),
            dateMode = dateMode,
            status = day?.status ?: WorkoutStatus.NOT_STARTED,
            statusLabel = WorkoutStatus.displayLabel(day?.status ?: WorkoutStatus.NOT_STARTED),
            completedCount = 0,
            totalCount = totalCount,
            remainingCount = totalCount,
            completionPercentage = 0,
            currentStreak = currentStreak(),
            notes = day?.notes.orEmpty(),
            sections = sections,
            notesSaveState = NotesSaveState.Idle,
            hasRecordedWorkout = day != null
        )
    }

    private suspend fun buildFutureDashboard(
        selectedDate: LocalDate,
        personName: String,
        day: WorkoutDayEntity?,
        activeDefinitions: List<ExerciseDefinitionEntity>,
        completions: List<ExerciseCompletionEntity>,
        isToday: Boolean,
        isEditable: Boolean,
        allowNonTodayEditing: Boolean,
        dateMode: WorkoutDateMode
    ): DashboardUiModel {
        // Prefer existing future rows when present; otherwise preview active configuration without writes.
        if (day != null && completions.isNotEmpty()) {
            val sections = sectionsFromCompletions(completions)
            val completedCount = completions.count { it.completed }
            val totalCount = completions.size
            return DashboardUiModel(
                greeting = GreetingHelper.greeting(personName, dateTimeProvider.now()),
                personName = personName,
                selectedDate = selectedDate,
                isToday = isToday,
                allowNonTodayEditing = allowNonTodayEditing,
                isEditable = isEditable,
                canRunLiveTimer = workoutDatePolicy.canRunLiveTimer(selectedDate),
                dateMode = dateMode,
                status = day.status,
                statusLabel = WorkoutStatus.displayLabel(day.status),
                completedCount = completedCount,
                totalCount = totalCount,
                remainingCount = ProgressCalculator.remaining(completedCount, totalCount),
                completionPercentage = ProgressCalculator.percentage(completedCount, totalCount),
                currentStreak = currentStreak(),
                notes = day.notes,
                sections = sections,
                notesSaveState = NotesSaveState.Idle,
                hasRecordedWorkout = true
            )
        }

        val sections = sectionsFromDefinitions(activeDefinitions, emptyMap())
        val totalCount = activeDefinitions.size
        return DashboardUiModel(
            greeting = GreetingHelper.greeting(personName, dateTimeProvider.now()),
            personName = personName,
            selectedDate = selectedDate,
            isToday = isToday,
            allowNonTodayEditing = allowNonTodayEditing,
            isEditable = isEditable,
            canRunLiveTimer = workoutDatePolicy.canRunLiveTimer(selectedDate),
            dateMode = dateMode,
            status = WorkoutStatus.NOT_STARTED,
            statusLabel = WorkoutStatus.displayLabel(WorkoutStatus.NOT_STARTED),
            completedCount = 0,
            totalCount = totalCount,
            remainingCount = totalCount,
            completionPercentage = 0,
            currentStreak = currentStreak(),
            notes = day?.notes.orEmpty(),
            sections = sections,
            notesSaveState = NotesSaveState.Idle,
            hasRecordedWorkout = day != null
        )
    }

    private fun sectionsFromDefinitions(
        activeDefinitions: List<ExerciseDefinitionEntity>,
        completionMap: Map<String, ExerciseCompletionEntity>
    ): List<DashboardSection> {
        return activeDefinitions
            .groupBy { it.sectionId }
            .map { (_, exercises) ->
                val first = exercises.first()
                DashboardSection(
                    sectionId = first.sectionId,
                    sectionName = first.sectionName,
                    sectionOrder = first.sectionOrder,
                    exercises = exercises.sortedBy { it.exerciseOrder }.map { definition ->
                        val completion = completionMap[definition.exerciseId]
                        DashboardExercise(
                            exerciseId = definition.exerciseId,
                            name = definition.exerciseName,
                            targetText = TargetTextFormatter.format(definition),
                            trackingType = definition.trackingType,
                            targetSeconds = definition.targetSeconds,
                            minimumSeconds = definition.minimumSeconds,
                            maximumSeconds = definition.maximumSeconds,
                            perSide = definition.perSide,
                            perSideText = TargetTextFormatter.perSideText(definition.perSide),
                            instructions = definition.instructions,
                            completed = completion?.completed == true,
                            completedAt = completion?.completedAt,
                            sectionId = definition.sectionId,
                            sectionName = definition.sectionName,
                            sectionOrder = definition.sectionOrder,
                            exerciseOrder = definition.exerciseOrder
                        )
                    }
                )
            }
            .sortedBy { it.sectionOrder }
    }

    private fun sectionsFromCompletions(
        completions: List<ExerciseCompletionEntity>
    ): List<DashboardSection> {
        return completions
            .groupBy { it.sectionIdSnapshot }
            .map { (sectionId, items) ->
                val first = items.minBy { it.sectionOrderSnapshot }
                DashboardSection(
                    sectionId = sectionId,
                    sectionName = first.sectionNameSnapshot,
                    sectionOrder = first.sectionOrderSnapshot,
                    exercises = items.sortedBy { it.exerciseOrderSnapshot }.map { completion ->
                        DashboardExercise(
                            exerciseId = completion.exerciseId,
                            name = completion.exerciseNameSnapshot,
                            targetText = completion.targetTextSnapshot,
                            trackingType = completion.trackingTypeSnapshot,
                            targetSeconds = null,
                            minimumSeconds = null,
                            maximumSeconds = null,
                            perSide = completion.perSideSnapshot,
                            perSideText = TargetTextFormatter.perSideText(completion.perSideSnapshot),
                            instructions = "",
                            completed = completion.completed,
                            completedAt = completion.completedAt,
                            sectionId = completion.sectionIdSnapshot,
                            sectionName = completion.sectionNameSnapshot,
                            sectionOrder = completion.sectionOrderSnapshot,
                            exerciseOrder = completion.exerciseOrderSnapshot
                        )
                    }
                )
            }
            .sortedBy { it.sectionOrder }
    }

    suspend fun currentStreak(): Int {
        val completedDates = workoutRepository.getDaysByStatus(WorkoutStatus.COMPLETED).map { it.workoutDate }
        return StreakCalculator.currentStreak(completedDates, dateTimeProvider.today())
    }

    suspend fun toggleExercise(date: LocalDate, exerciseId: String): Result<Unit> {
        rejectIfNotEditable(date)?.let { return it }
        return try {
            database.withTransaction {
                val day = getOrCreateEditableDay(date)
                val now = dateTimeProvider.now()
                val existing = workoutRepository.getCompletion(day.id, exerciseId)
                val updated = if (existing != null) {
                    // Preserve historical snapshots; only mutate completion fields.
                    if (existing.completed) {
                        existing.copy(
                            completed = false,
                            completedAt = null,
                            actualReps = null,
                            actualSeconds = null,
                            updatedAt = now
                        )
                    } else {
                        existing.copy(
                            completed = true,
                            completedAt = now,
                            actualReps = if (existing.trackingTypeSnapshot == "reps") {
                                existing.actualReps
                            } else {
                                null
                            },
                            actualSeconds = when (existing.trackingTypeSnapshot) {
                                "seconds", "hold_range" -> existing.actualSeconds
                                else -> null
                            },
                            updatedAt = now
                        )
                    }
                } else {
                    val definition = exerciseDefinitionRepository.getDefinition(exerciseId)
                        ?: throw IllegalArgumentException("Exercise not found.")
                    if (!definition.active) throw IllegalArgumentException("Exercise is inactive.")
                    val completion = createCompletion(day.id, definition, now)
                    completion.copy(
                        completed = true,
                        completedAt = now,
                        actualReps = if (definition.trackingType == "reps") definition.targetReps else null,
                        actualSeconds = when (definition.trackingType) {
                            "seconds" -> definition.targetSeconds
                            "hold_range" -> definition.minimumSeconds
                            else -> null
                        },
                        updatedAt = now
                    )
                }
                if (existing == null) {
                    workoutRepository.insertCompletionForDate(date, updated)
                } else {
                    workoutRepository.updateCompletionForDate(date, updated)
                }
                refreshDayStatus(day.id)
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Unable to update exercise: ${exception.message}")
        }
    }

    suspend fun completeExerciseWithTimer(
        date: LocalDate,
        exerciseId: String,
        actualSeconds: Int
    ): Result<Unit> {
        // Live timers are today-only; prefer rejecting here even if non-today editing is on.
        if (!workoutDatePolicy.canRunLiveTimer(date)) {
            return Result.Error(DefaultWorkoutDatePolicy.TIMER_REJECTED_MESSAGE)
        }
        rejectIfNotEditable(date)?.let { return it }
        if (actualSeconds <= 0) {
            return Result.Error("Timer duration must be greater than zero.")
        }
        return try {
            database.withTransaction {
                val definition = exerciseDefinitionRepository.getDefinition(exerciseId)
                    ?: throw IllegalArgumentException("Exercise not found.")
                if (!definition.active) throw IllegalArgumentException("Exercise is inactive.")
                when (definition.trackingType) {
                    "seconds", "hold_range" -> Unit
                    else -> throw IllegalArgumentException("This exercise does not support timer completion.")
                }
                if (definition.trackingType == "hold_range") {
                    val min = definition.minimumSeconds
                        ?: throw IllegalArgumentException("Hold range is incomplete.")
                    val max = definition.maximumSeconds
                        ?: throw IllegalArgumentException("Hold range is incomplete.")
                    if (actualSeconds !in min..max) {
                        throw IllegalArgumentException("Hold duration must be between $min and $max seconds.")
                    }
                }
                val day = getOrCreateEditableDay(date)
                val now = dateTimeProvider.now()
                val existing = workoutRepository.getCompletion(day.id, exerciseId)
                val completion = existing ?: createCompletion(day.id, definition, now)
                val updated = completion.copy(
                    completed = true,
                    completedAt = now,
                    actualReps = null,
                    actualSeconds = actualSeconds,
                    updatedAt = now
                )
                if (existing == null) {
                    workoutRepository.insertCompletionForDate(date, updated)
                } else {
                    workoutRepository.updateCompletionForDate(date, updated)
                }
                refreshDayStatus(day.id)
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Unable to complete exercise from timer: ${exception.message}")
        }
    }

    suspend fun markAllComplete(date: LocalDate): Result<Unit> {
        rejectIfNotEditable(date)?.let { return it }
        return try {
            database.withTransaction {
                val day = getOrCreateEditableDay(date)
                val now = dateTimeProvider.now()
                val existingCompletions = workoutRepository.getCompletionsForDay(day.id)
                if (existingCompletions.isNotEmpty()) {
                    existingCompletions.forEach { completion ->
                        if (completion.completed) return@forEach
                        workoutRepository.updateCompletionForDate(
                            date,
                            completion.copy(
                                completed = true,
                                completedAt = now,
                                updatedAt = now
                            )
                        )
                    }
                } else {
                    val definitions = exerciseDefinitionRepository.getActiveDefinitions()
                    definitions.forEach { definition ->
                        val base = createCompletion(day.id, definition, now)
                        workoutRepository.insertCompletionForDate(
                            date,
                            base.copy(
                                completed = true,
                                completedAt = now,
                                actualReps = if (definition.trackingType == "reps") definition.targetReps else null,
                                actualSeconds = when (definition.trackingType) {
                                    "seconds" -> definition.targetSeconds
                                    "hold_range" -> definition.minimumSeconds
                                    else -> null
                                },
                                updatedAt = now
                            )
                        )
                    }
                }
                refreshDayStatus(day.id)
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Unable to mark all complete: ${exception.message}")
        }
    }

    suspend fun resetDay(date: LocalDate, clearNotes: Boolean): Result<Unit> {
        rejectIfNotEditable(date)?.let { return it }
        return try {
            database.withTransaction {
                val day = workoutRepository.getWorkoutDay(date)
                    ?: return@withTransaction
                val now = dateTimeProvider.now()
                workoutRepository.getCompletionsForDay(day.id).forEach { completion ->
                    workoutRepository.updateCompletionForDate(
                        date,
                        completion.copy(
                            completed = false,
                            completedAt = null,
                            actualReps = null,
                            actualSeconds = null,
                            updatedAt = now
                        )
                    )
                }
                workoutRepository.updateWorkoutDay(
                    day.copy(
                        status = WorkoutStatus.NOT_STARTED,
                        startedAt = null,
                        completedAt = null,
                        notes = if (clearNotes) "" else day.notes,
                        updatedAt = now
                    )
                )
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Unable to reset day: ${exception.message}")
        }
    }

    suspend fun saveNotes(date: LocalDate, notes: String): Result<Unit> {
        rejectIfNotEditable(date)?.let { return it }
        if (notes.length > MAX_NOTES_LENGTH) {
            return Result.Error("Notes cannot exceed $MAX_NOTES_LENGTH characters.")
        }
        return try {
            database.withTransaction {
                val day = getOrCreateEditableDay(date)
                workoutRepository.updateWorkoutDay(
                    day.copy(notes = notes, updatedAt = dateTimeProvider.now())
                )
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Unable to save notes: ${exception.message}")
        }
    }

    private suspend fun rejectIfNotEditable(date: LocalDate): Result.Error? {
        val allowNonTodayEditing = workoutEditingSettings.getAllowNonTodayEditing()
        if (!workoutDatePolicy.canEdit(date, allowNonTodayEditing)) {
            return Result.Error(DefaultWorkoutDatePolicy.WRITE_REJECTED_MESSAGE)
        }
        return null
    }

    /**
     * Creates a WorkoutDay only when a genuine write occurs.
     * Previously untracked dates use the currently active workout configuration when
     * completions are later seeded (see [markAllComplete] / [toggleExercise]).
     */
    private suspend fun getOrCreateEditableDay(date: LocalDate): WorkoutDayEntity {
        val allowNonTodayEditing = workoutEditingSettings.getAllowNonTodayEditing()
        if (!workoutDatePolicy.canEdit(date, allowNonTodayEditing)) {
            throw IllegalStateException(DefaultWorkoutDatePolicy.WRITE_REJECTED_MESSAGE)
        }
        val existing = workoutRepository.getWorkoutDay(date)
        if (existing != null) return existing
        val now = dateTimeProvider.now()
        val entity = WorkoutDayEntity(
            workoutDate = date,
            status = WorkoutStatus.NOT_STARTED,
            notes = "",
            startedAt = null,
            completedAt = null,
            createdAt = now,
            updatedAt = now
        )
        val id = workoutRepository.insertWorkoutDay(entity)
        return entity.copy(id = id)
    }

    private fun createCompletion(
        dayId: Long,
        definition: ExerciseDefinitionEntity,
        now: LocalDateTime
    ): ExerciseCompletionEntity = ExerciseCompletionEntity(
        workoutDayId = dayId,
        exerciseId = definition.exerciseId,
        exerciseNameSnapshot = definition.exerciseName,
        sectionIdSnapshot = definition.sectionId,
        sectionNameSnapshot = definition.sectionName,
        trackingTypeSnapshot = definition.trackingType,
        targetTextSnapshot = TargetTextFormatter.format(definition),
        perSideSnapshot = definition.perSide,
        sectionOrderSnapshot = definition.sectionOrder,
        exerciseOrderSnapshot = definition.exerciseOrder,
        completed = false,
        completedAt = null,
        actualReps = null,
        actualSeconds = null,
        createdAt = now,
        updatedAt = now
    )

    private suspend fun refreshDayStatus(dayId: Long) {
        val day = workoutRepository.getWorkoutDayById(dayId) ?: return
        val allowNonTodayEditing = workoutEditingSettings.getAllowNonTodayEditing()
        if (!workoutDatePolicy.canEdit(day.workoutDate, allowNonTodayEditing)) return
        val completions = workoutRepository.getCompletionsForDay(dayId)
        val (completedCount, total) = if (completions.isNotEmpty() &&
            workoutDatePolicy.dateMode(day.workoutDate) != WorkoutDateMode.TODAY
        ) {
            // Historical / future tracked days: status follows stored snapshot rows.
            completions.count { it.completed } to completions.size
        } else {
            val activeDefinitions = exerciseDefinitionRepository.getActiveDefinitions()
            val completedIds = completions.filter { it.completed }.map { it.exerciseId }.toSet()
            activeDefinitions.count { it.exerciseId in completedIds } to activeDefinitions.size
        }
        val status = ProgressCalculator.status(completedCount, total)
        val now = dateTimeProvider.now()
        val startedAt = when (status) {
            WorkoutStatus.NOT_STARTED -> null
            else -> day.startedAt ?: now
        }
        val completedAt = when (status) {
            WorkoutStatus.COMPLETED -> day.completedAt ?: now
            else -> null
        }
        workoutRepository.updateWorkoutDay(
            day.copy(
                status = status,
                startedAt = startedAt,
                completedAt = completedAt,
                updatedAt = now
            )
        )
    }

    companion object {
        const val MAX_NOTES_LENGTH = 1000
    }
}

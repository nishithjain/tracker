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
import com.example.dailymobilitytracker.domain.GreetingHelper
import com.example.dailymobilitytracker.domain.ProgressCalculator
import com.example.dailymobilitytracker.domain.StreakCalculator
import com.example.dailymobilitytracker.domain.TargetTextFormatter
import com.example.dailymobilitytracker.domain.model.DashboardExercise
import com.example.dailymobilitytracker.domain.model.DashboardSection
import com.example.dailymobilitytracker.domain.model.DashboardUiModel
import com.example.dailymobilitytracker.domain.model.NotesSaveState
import com.example.dailymobilitytracker.domain.model.WorkoutStatus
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
    private val dateTimeProvider: DateTimeProvider
) {
    fun observeDashboard(selectedDate: LocalDate, personName: String): Flow<DashboardUiModel> {
        val definitionsFlow = exerciseDefinitionRepository.getActiveDefinitionsFlow()
        return combine(
            definitionsFlow,
            workoutRepository.getWorkoutDayFlow(selectedDate)
        ) { activeDefinitions, day ->
            activeDefinitions to day
        }.flatMapLatest { (activeDefinitions, day) ->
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
                    completions = completions
                )
            }
        }
    }

    suspend fun loadDashboard(selectedDate: LocalDate, personName: String): DashboardUiModel {
        val day = workoutRepository.getWorkoutDay(selectedDate)
        val activeDefinitions = exerciseDefinitionRepository.getActiveDefinitions()
        val completions = if (day == null) emptyList() else workoutRepository.getCompletionsForDay(day.id)
        return buildDashboard(selectedDate, personName, day, activeDefinitions, completions)
    }

    private suspend fun buildDashboard(
        selectedDate: LocalDate,
        personName: String,
        day: WorkoutDayEntity?,
        activeDefinitions: List<ExerciseDefinitionEntity>,
        completions: List<ExerciseCompletionEntity>
    ): DashboardUiModel {
        val completionMap = completions.associateBy { it.exerciseId }
        val completedCount = activeDefinitions.count { definition ->
            completionMap[definition.exerciseId]?.completed == true
        }
        val totalCount = activeDefinitions.size
        val percentage = ProgressCalculator.percentage(completedCount, totalCount)
        val status = day?.status ?: ProgressCalculator.status(completedCount, totalCount)
        val sections = activeDefinitions
            .groupBy { it.sectionId }
            .map { (sectionId, exercises) ->
                val first = exercises.first()
                DashboardSection(
                    sectionId = sectionId,
                    sectionName = first.sectionName,
                    sectionOrder = first.sectionOrder,
                    exercises = exercises.sortedBy { it.exerciseOrder }.map { definition ->
                        val completion = completionMap[definition.exerciseId]
                        DashboardExercise(
                            exerciseId = definition.exerciseId,
                            name = definition.exerciseName,
                            targetText = TargetTextFormatter.format(definition),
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

        val streak = currentStreak()
        return DashboardUiModel(
            greeting = GreetingHelper.greeting(personName, dateTimeProvider.now()),
            personName = personName,
            selectedDate = selectedDate,
            isToday = selectedDate == dateTimeProvider.today(),
            status = status,
            statusLabel = WorkoutStatus.displayLabel(status),
            completedCount = completedCount,
            totalCount = totalCount,
            remainingCount = ProgressCalculator.remaining(completedCount, totalCount),
            completionPercentage = percentage,
            currentStreak = streak,
            notes = day?.notes.orEmpty(),
            sections = sections,
            notesSaveState = NotesSaveState.Idle
        )
    }

    suspend fun currentStreak(): Int {
        val completedDates = workoutRepository.getDaysByStatus(WorkoutStatus.COMPLETED).map { it.workoutDate }
        return StreakCalculator.currentStreak(completedDates, dateTimeProvider.today())
    }

    suspend fun toggleExercise(date: LocalDate, exerciseId: String): Result<Unit> {
        return try {
            database.withTransaction {
                val definition = exerciseDefinitionRepository.getDefinition(exerciseId)
                    ?: throw IllegalArgumentException("Exercise not found.")
                if (!definition.active) throw IllegalArgumentException("Exercise is inactive.")
                val day = getOrCreateDay(date)
                val now = dateTimeProvider.now()
                val existing = workoutRepository.getCompletion(day.id, exerciseId)
                val completion = existing ?: createCompletion(day.id, definition, now)
                val updated = if (completion.completed) {
                    completion.copy(
                        completed = false,
                        completedAt = null,
                        actualReps = null,
                        actualSeconds = null,
                        updatedAt = now
                    )
                } else {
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
                    workoutRepository.insertCompletion(updated)
                } else {
                    workoutRepository.updateCompletion(updated)
                }
                refreshDayStatus(day.id)
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Unable to update exercise: ${exception.message}")
        }
    }

    suspend fun markAllComplete(date: LocalDate): Result<Unit> {
        return try {
            database.withTransaction {
                val day = getOrCreateDay(date)
                val definitions = exerciseDefinitionRepository.getActiveDefinitions()
                val now = dateTimeProvider.now()
                definitions.forEach { definition ->
                    val existing = workoutRepository.getCompletion(day.id, definition.exerciseId)
                    val base = existing ?: createCompletion(day.id, definition, now)
                    val updated = base.copy(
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
                    if (existing == null) {
                        workoutRepository.insertCompletion(updated)
                    } else {
                        workoutRepository.updateCompletion(updated)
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
        return try {
            database.withTransaction {
                val day = getOrCreateDay(date)
                val now = dateTimeProvider.now()
                workoutRepository.getCompletionsForDay(day.id).forEach { completion ->
                    workoutRepository.updateCompletion(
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
        if (notes.length > MAX_NOTES_LENGTH) {
            return Result.Error("Notes cannot exceed $MAX_NOTES_LENGTH characters.")
        }
        return try {
            database.withTransaction {
                val day = getOrCreateDay(date)
                workoutRepository.updateWorkoutDay(
                    day.copy(notes = notes, updatedAt = dateTimeProvider.now())
                )
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Unable to save notes: ${exception.message}")
        }
    }

    private suspend fun getOrCreateDay(date: LocalDate): WorkoutDayEntity {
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
        val activeDefinitions = exerciseDefinitionRepository.getActiveDefinitions()
        val completions = workoutRepository.getCompletionsForDay(dayId)
        val completedIds = completions.filter { it.completed }.map { it.exerciseId }.toSet()
        val completedCount = activeDefinitions.count { it.exerciseId in completedIds }
        val total = activeDefinitions.size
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

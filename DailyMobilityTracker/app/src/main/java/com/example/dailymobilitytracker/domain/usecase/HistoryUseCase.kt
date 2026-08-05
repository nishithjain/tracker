package com.example.dailymobilitytracker.domain.usecase

import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.data.repository.ExerciseDefinitionRepository
import com.example.dailymobilitytracker.data.repository.WorkoutRepository
import com.example.dailymobilitytracker.domain.ProgressCalculator
import com.example.dailymobilitytracker.domain.model.HistoryEntry
import com.example.dailymobilitytracker.domain.model.HistoryFilter
import com.example.dailymobilitytracker.domain.model.WorkoutStatus
import java.time.LocalDate

class HistoryUseCase(
    private val workoutRepository: WorkoutRepository,
    private val exerciseDefinitionRepository: ExerciseDefinitionRepository,
    private val dateTimeProvider: DateTimeProvider
) {
    suspend fun getHistory(filter: HistoryFilter): List<HistoryEntry> {
        val today = dateTimeProvider.today()
        val (from, to) = dateRangeFor(filter, today)
        val days = if (from == null || to == null) {
            workoutRepository.getAllDays()
        } else {
            workoutRepository.getDaysBetween(from, to)
        }
        val activeIds = exerciseDefinitionRepository.getActiveDefinitions().map { it.exerciseId }.toSet()
        val totalActive = activeIds.size

        return days.map { day ->
            val completions = workoutRepository.getCompletionsForDay(day.id)
            val completed = if (totalActive == 0) {
                completions.count { it.completed }
            } else {
                completions.count { it.completed && it.exerciseId in activeIds }
            }
            HistoryEntry(
                workoutDate = day.workoutDate,
                status = day.status,
                statusLabel = WorkoutStatus.displayLabel(day.status),
                completionPercentage = ProgressCalculator.percentage(completed, totalActive),
                completedExercises = completed,
                totalExercises = totalActive,
                completedAt = day.completedAt,
                hasNotes = day.notes.isNotBlank()
            )
        }
    }

    fun dateRangeFor(filter: HistoryFilter, today: LocalDate): Pair<LocalDate?, LocalDate?> = when (filter) {
        HistoryFilter.LAST_7_DAYS -> today.minusDays(6) to today
        HistoryFilter.LAST_30_DAYS -> today.minusDays(29) to today
        HistoryFilter.CURRENT_MONTH -> today.withDayOfMonth(1) to today
        HistoryFilter.ALL -> null to null
    }
}

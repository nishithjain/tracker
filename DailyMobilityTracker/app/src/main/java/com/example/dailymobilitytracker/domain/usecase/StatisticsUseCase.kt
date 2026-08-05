package com.example.dailymobilitytracker.domain.usecase

import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.data.repository.ExerciseDefinitionRepository
import com.example.dailymobilitytracker.data.repository.WorkoutRepository
import com.example.dailymobilitytracker.domain.ProgressCalculator
import com.example.dailymobilitytracker.domain.StreakCalculator
import com.example.dailymobilitytracker.domain.model.StatisticsUiModel
import com.example.dailymobilitytracker.domain.model.WorkoutStatus

class StatisticsUseCase(
    private val workoutRepository: WorkoutRepository,
    private val exerciseDefinitionRepository: ExerciseDefinitionRepository,
    private val dateTimeProvider: DateTimeProvider
) {
    suspend fun getStatistics(): StatisticsUiModel {
        val today = dateTimeProvider.today()
        val completedDays = workoutRepository.getDaysByStatus(WorkoutStatus.COMPLETED)
        val completedDates = completedDays.map { it.workoutDate }.toSet()
        val allDays = workoutRepository.getAllDays()
        val activeDefinitions = exerciseDefinitionRepository.getActiveDefinitions()
        val activeIds = activeDefinitions.map { it.exerciseId }.toSet()
        val allCompletions = workoutRepository.getAllCompletions()

        val completedLast7 = completedDates.count { it in today.minusDays(6)..today }
        val monthStart = today.withDayOfMonth(1)
        val completedMonth = completedDates.count { it in monthStart..today }

        val totalExercisesCompleted = allCompletions.count { it.completed }
        val expected = allDays.size * activeDefinitions.size
        val overall = ProgressCalculator.percentage(
            allCompletions.count { it.completed && it.exerciseId in activeIds },
            expected
        )

        val mostSkipped = mostFrequentlySkipped(allDays.size, activeDefinitions.map { it.exerciseId to it.exerciseName }, allCompletions)

        return StatisticsUiModel(
            currentStreak = StreakCalculator.currentStreak(completedDates, today),
            longestStreak = StreakCalculator.longestStreak(completedDates),
            completedLast7Days = completedLast7,
            completedCurrentMonth = completedMonth,
            totalCompletedWorkoutDays = completedDays.size,
            totalTrackedDays = allDays.size,
            overallCompletionPercentage = overall,
            totalExercisesCompleted = totalExercisesCompleted,
            mostFrequentlySkipped = mostSkipped
        )
    }

    private fun mostFrequentlySkipped(
        trackedDays: Int,
        activeExercises: List<Pair<String, String>>,
        completions: List<com.example.dailymobilitytracker.data.local.entity.ExerciseCompletionEntity>
    ): String {
        if (trackedDays == 0 || activeExercises.isEmpty()) return "None"
        val completedCounts = completions
            .filter { it.completed }
            .groupingBy { it.exerciseId }
            .eachCount()
        val skipped = activeExercises.map { (id, name) ->
            val times = trackedDays - (completedCounts[id] ?: 0)
            Triple(id, name, times)
        }.sortedWith(compareByDescending<Triple<String, String, Int>> { it.third }.thenBy { it.second })
        val top = skipped.firstOrNull() ?: return "None"
        return if (top.third <= 0) "None" else top.second
    }
}

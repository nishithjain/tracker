package com.example.dailymobilitytracker.domain.usecase

import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.export.CsvExportService
import com.example.dailymobilitytracker.data.repository.ExerciseDefinitionRepository
import com.example.dailymobilitytracker.data.repository.ProfileRepository
import com.example.dailymobilitytracker.data.repository.WorkoutRepository
import com.example.dailymobilitytracker.domain.model.ExportPayload
import java.time.LocalDate

enum class ExportType {
    WORKOUT_HISTORY,
    EXERCISE_DETAILS,
    STATISTICS,
    EXERCISE_DEFINITIONS,
    ALL_ZIP
}

class ExportUseCase(
    private val exportService: CsvExportService,
    private val profileRepository: ProfileRepository,
    private val workoutRepository: WorkoutRepository,
    private val exerciseDefinitionRepository: ExerciseDefinitionRepository,
    private val statisticsUseCase: StatisticsUseCase
) {
    suspend fun export(
        type: ExportType,
        fromDate: LocalDate? = null,
        toDate: LocalDate? = null
    ): Result<ExportPayload> {
        exportService.validateDateRange(fromDate, toDate)?.let { return Result.Error(it) }
        return try {
            val personName = profileRepository.getProfile()?.personName ?: "user"
            val stamp = exportService.fileDateStamp()
            val days = loadDays(fromDate, toDate)
            val completionsByDay = days.associate { day ->
                day.id to workoutRepository.getCompletionsForDay(day.id)
            }
            val activeCount = exerciseDefinitionRepository.getActiveDefinitions().size
            when (type) {
                ExportType.WORKOUT_HISTORY -> {
                    val csv = exportService.workoutHistoryCsv(personName, days, completionsByDay, activeCount)
                    Result.Success(
                        ExportPayload(
                            filename = "workout_history_$stamp.csv",
                            mimeType = "text/csv",
                            bytes = csv.toByteArray(Charsets.UTF_8)
                        )
                    )
                }
                ExportType.EXERCISE_DETAILS -> {
                    val csv = exportService.exerciseDetailsCsv(personName, days, completionsByDay)
                    Result.Success(
                        ExportPayload(
                            filename = "exercise_details_$stamp.csv",
                            mimeType = "text/csv",
                            bytes = csv.toByteArray(Charsets.UTF_8)
                        )
                    )
                }
                ExportType.STATISTICS -> {
                    val profile = profileRepository.getProfile()
                    val stats = statisticsUseCase.getStatistics()
                    val csv = exportService.statisticsCsv(
                        personName = personName,
                        stats = stats,
                        dateOfBirth = profile?.dateOfBirth?.toString(),
                        gender = profile?.gender?.displayLabel(),
                        hasProfilePhoto = !profile?.profilePhotoPath.isNullOrBlank()
                    )
                    Result.Success(
                        ExportPayload(
                            filename = "statistics_$stamp.csv",
                            mimeType = "text/csv",
                            bytes = csv.toByteArray(Charsets.UTF_8)
                        )
                    )
                }
                ExportType.EXERCISE_DEFINITIONS -> {
                    val definitions = exerciseDefinitionRepository.getAllDefinitions()
                    val csv = exportService.exerciseDefinitionsCsv(definitions)
                    Result.Success(
                        ExportPayload(
                            filename = "exercise_definitions_$stamp.csv",
                            mimeType = "text/csv",
                            bytes = csv.toByteArray(Charsets.UTF_8)
                        )
                    )
                }
                ExportType.ALL_ZIP -> {
                    val profile = profileRepository.getProfile()
                    val stats = statisticsUseCase.getStatistics()
                    val definitions = exerciseDefinitionRepository.getAllDefinitions()
                    val files = mapOf(
                        "workout_history_$stamp.csv" to exportService.workoutHistoryCsv(
                            personName, days, completionsByDay, activeCount
                        ),
                        "exercise_details_$stamp.csv" to exportService.exerciseDetailsCsv(
                            personName, days, completionsByDay
                        ),
                        "statistics_$stamp.csv" to exportService.statisticsCsv(
                            personName = personName,
                            stats = stats,
                            dateOfBirth = profile?.dateOfBirth?.toString(),
                            gender = profile?.gender?.displayLabel(),
                            hasProfilePhoto = !profile?.profilePhotoPath.isNullOrBlank()
                        ),
                        "exercise_definitions_$stamp.csv" to exportService.exerciseDefinitionsCsv(definitions)
                    )
                    Result.Success(
                        ExportPayload(
                            filename = "daily_mobility_export_$stamp.zip",
                            mimeType = "application/zip",
                            bytes = exportService.zipAll(files)
                        )
                    )
                }
            }
        } catch (exception: Exception) {
            Result.Error("Export failed: ${exception.message}")
        }
    }

    private suspend fun loadDays(from: LocalDate?, to: LocalDate?) = when {
        from != null && to != null -> workoutRepository.getDaysBetween(from, to)
        else -> workoutRepository.getAllDays()
    }
}

package com.example.dailymobilitytracker.data.export

import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.data.local.entity.ExerciseCompletionEntity
import com.example.dailymobilitytracker.data.local.entity.ExerciseDefinitionEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutDayEntity
import com.example.dailymobilitytracker.domain.ProgressCalculator
import com.example.dailymobilitytracker.domain.model.StatisticsUiModel
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CsvExportService(
    private val dateTimeProvider: DateTimeProvider
) {
    fun workoutHistoryCsv(
        personName: String,
        days: List<WorkoutDayEntity>,
        completionsByDay: Map<Long, List<ExerciseCompletionEntity>>,
        activeExerciseCount: Int
    ): String {
        val headers = listOf(
            "workout_date",
            "person_name",
            "status",
            "completion_percentage",
            "completed_exercises",
            "total_exercises",
            "notes",
            "started_at",
            "completed_at",
            "created_at",
            "updated_at"
        )
        val rows = days.map { day ->
            val completions = completionsByDay[day.id].orEmpty()
            val completed = completions.count { it.completed }
            mapOf(
                "workout_date" to day.workoutDate.toString(),
                "person_name" to personName,
                "status" to day.status,
                "completion_percentage" to ProgressCalculator.percentage(completed, activeExerciseCount),
                "completed_exercises" to completed,
                "total_exercises" to activeExerciseCount,
                "notes" to day.notes,
                "started_at" to formatDateTime(day.startedAt),
                "completed_at" to formatDateTime(day.completedAt),
                "created_at" to formatDateTime(day.createdAt),
                "updated_at" to formatDateTime(day.updatedAt)
            )
        }
        return CsvWriter.encode(headers, rows)
    }

    fun exerciseDetailsCsv(
        personName: String,
        days: List<WorkoutDayEntity>,
        completionsByDay: Map<Long, List<ExerciseCompletionEntity>>
    ): String {
        val headers = listOf(
            "workout_date",
            "person_name",
            "workout_status",
            "section_id",
            "section_name",
            "exercise_id",
            "exercise_name",
            "tracking_type",
            "target",
            "completed",
            "completed_at",
            "actual_reps",
            "actual_seconds",
            "per_side",
            "notes"
        )
        val rows = mutableListOf<Map<String, Any?>>()
        days.forEach { day ->
            completionsByDay[day.id].orEmpty()
                .sortedWith(compareBy({ it.sectionOrderSnapshot }, { it.exerciseOrderSnapshot }))
                .forEach { completion ->
                    rows += mapOf(
                        "workout_date" to day.workoutDate.toString(),
                        "person_name" to personName,
                        "workout_status" to day.status,
                        "section_id" to completion.sectionIdSnapshot,
                        "section_name" to completion.sectionNameSnapshot,
                        "exercise_id" to completion.exerciseId,
                        "exercise_name" to completion.exerciseNameSnapshot,
                        "tracking_type" to completion.trackingTypeSnapshot,
                        "target" to completion.targetTextSnapshot,
                        "completed" to completion.completed,
                        "completed_at" to formatDateTime(completion.completedAt),
                        "actual_reps" to (completion.actualReps?.toString().orEmpty()),
                        "actual_seconds" to (completion.actualSeconds?.toString().orEmpty()),
                        "per_side" to completion.perSideSnapshot,
                        "notes" to day.notes
                    )
                }
        }
        return CsvWriter.encode(headers, rows)
    }

    fun statisticsCsv(
        personName: String,
        stats: StatisticsUiModel,
        dateOfBirth: String? = null,
        gender: String? = null,
        hasProfilePhoto: Boolean = false
    ): String {
        val headers = listOf("metric", "value")
        val rows = listOf(
            mapOf("metric" to "Person Name", "value" to personName),
            mapOf("metric" to "Date of Birth", "value" to (dateOfBirth ?: "")),
            mapOf("metric" to "Gender", "value" to (gender ?: "")),
            mapOf("metric" to "Has Profile Photo", "value" to if (hasProfilePhoto) "Yes" else "No"),
            mapOf("metric" to "Current Streak", "value" to stats.currentStreak),
            mapOf("metric" to "Longest Streak", "value" to stats.longestStreak),
            mapOf("metric" to "Completed Workouts Last 7 Days", "value" to stats.completedLast7Days),
            mapOf("metric" to "Completed Workouts Current Month", "value" to stats.completedCurrentMonth),
            mapOf("metric" to "Total Completed Workout Days", "value" to stats.totalCompletedWorkoutDays),
            mapOf("metric" to "Total Tracked Days", "value" to stats.totalTrackedDays),
            mapOf("metric" to "Overall Exercise Completion Percentage", "value" to stats.overallCompletionPercentage),
            mapOf("metric" to "Total Exercises Completed", "value" to stats.totalExercisesCompleted),
            mapOf("metric" to "Most Frequently Skipped Exercise", "value" to stats.mostFrequentlySkipped),
            mapOf("metric" to "Export Generated At", "value" to dateTimeProvider.formatDateTime(dateTimeProvider.now()))
        )
        return CsvWriter.encode(headers, rows)
    }

    fun exerciseDefinitionsCsv(definitions: List<ExerciseDefinitionEntity>): String {
        val headers = listOf(
            "section_id",
            "section_name",
            "exercise_id",
            "exercise_name",
            "tracking_type",
            "target_reps",
            "target_seconds",
            "minimum_seconds",
            "maximum_seconds",
            "per_side",
            "active",
            "section_order",
            "exercise_order"
        )
        val rows = definitions.sortedWith(compareBy({ it.sectionOrder }, { it.exerciseOrder })).map { definition ->
            mapOf(
                "section_id" to definition.sectionId,
                "section_name" to definition.sectionName,
                "exercise_id" to definition.exerciseId,
                "exercise_name" to definition.exerciseName,
                "tracking_type" to definition.trackingType,
                "target_reps" to (definition.targetReps?.toString().orEmpty()),
                "target_seconds" to (definition.targetSeconds?.toString().orEmpty()),
                "minimum_seconds" to (definition.minimumSeconds?.toString().orEmpty()),
                "maximum_seconds" to (definition.maximumSeconds?.toString().orEmpty()),
                "per_side" to definition.perSide,
                "active" to definition.active,
                "section_order" to definition.sectionOrder,
                "exercise_order" to definition.exerciseOrder
            )
        }
        return CsvWriter.encode(headers, rows)
    }

    fun zipAll(files: Map<String, String>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    fun fileDateStamp(): String = dateTimeProvider.formatFileTimestamp(dateTimeProvider.now())

    fun validateDateRange(from: LocalDate?, to: LocalDate?): String? {
        if (from != null && to != null && from.isAfter(to)) {
            return "From date must not be later than To date."
        }
        return null
    }

    private fun formatDateTime(value: java.time.LocalDateTime?): String =
        value?.let { dateTimeProvider.formatDateTime(it) }.orEmpty()
}

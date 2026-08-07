package com.example.dailymobilitytracker.domain.model

import com.example.dailymobilitytracker.domain.WorkoutDateMode
import java.time.LocalDate
import java.time.LocalDateTime

data class DashboardExercise(
    val exerciseId: String,
    val name: String,
    val targetText: String,
    val trackingType: String,
    val targetSeconds: Int? = null,
    val minimumSeconds: Int? = null,
    val maximumSeconds: Int? = null,
    val perSide: Boolean,
    val perSideText: String?,
    val instructions: String,
    val completed: Boolean,
    val completedAt: LocalDateTime?,
    val sectionId: String,
    val sectionName: String,
    val sectionOrder: Int,
    val exerciseOrder: Int
) {
    val supportsTimer: Boolean
        get() = trackingType == "seconds" || trackingType == "hold_range"
}

data class DashboardSection(
    val sectionId: String,
    val sectionName: String,
    val sectionOrder: Int,
    val exercises: List<DashboardExercise>
)

data class DashboardUiModel(
    val greeting: String,
    val personName: String,
    val selectedDate: LocalDate,
    val isToday: Boolean,
    val allowNonTodayEditing: Boolean,
    val isEditable: Boolean,
    val canRunLiveTimer: Boolean,
    val dateMode: WorkoutDateMode,
    val status: String,
    val statusLabel: String,
    val completedCount: Int,
    val totalCount: Int,
    val remainingCount: Int,
    val completionPercentage: Int,
    val currentStreak: Int,
    val notes: String,
    val sections: List<DashboardSection>,
    val notesSaveState: NotesSaveState = NotesSaveState.Idle,
    val hasRecordedWorkout: Boolean = true
)

enum class NotesSaveState {
    Idle,
    Saving,
    Saved,
    Failed
}

data class HistoryEntry(
    val workoutDate: LocalDate,
    val status: String,
    val statusLabel: String,
    val completionPercentage: Int,
    val completedExercises: Int,
    val totalExercises: Int,
    val completedAt: LocalDateTime?,
    val hasNotes: Boolean
)

enum class HistoryFilter {
    LAST_7_DAYS,
    LAST_30_DAYS,
    CURRENT_MONTH,
    ALL
}

data class StatisticsUiModel(
    val currentStreak: Int,
    val longestStreak: Int,
    val completedLast7Days: Int,
    val completedCurrentMonth: Int,
    val totalCompletedWorkoutDays: Int,
    val totalTrackedDays: Int,
    val overallCompletionPercentage: Int,
    val totalExercisesCompleted: Int,
    val mostFrequentlySkipped: String
)

data class ConfigurationInfo(
    val workoutId: String = "",
    val workoutName: String = "",
    val workoutDescription: String = "",
    val schemaVersion: Int,
    val configurationRevision: Int = 0,
    val source: String = "",
    val sectionCount: Int,
    val activeSectionCount: Int = 0,
    val activeExerciseCount: Int,
    val lastUpdated: LocalDateTime? = null,
    val statusMessage: String
)

data class ExportPayload(
    val filename: String,
    val mimeType: String,
    val bytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExportPayload) return false
        return filename == other.filename && mimeType == other.mimeType && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = filename.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}

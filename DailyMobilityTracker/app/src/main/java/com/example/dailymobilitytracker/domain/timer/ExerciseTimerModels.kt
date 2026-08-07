package com.example.dailymobilitytracker.domain.timer

import java.time.LocalDate
import kotlinx.serialization.Serializable

enum class TimerRunState {
    IDLE,
    PREPARING,
    RUNNING,
    PAUSED,
    SIDE_TRANSITION,
    COMPLETED,
    CANCELLED
}

enum class ExerciseSide {
    NONE,
    LEFT,
    RIGHT
}

enum class PreparationCountdownOption(val seconds: Int) {
    NONE(0),
    THREE(3),
    FIVE(5)
}

data class TimerSettings(
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val preparationCountdown: PreparationCountdownOption = PreparationCountdownOption.THREE,
    val sideTransitionSeconds: Int = 3,
    val keepScreenAwake: Boolean = true
)

data class ExerciseTimerState(
    val exerciseId: String = "",
    val exerciseName: String = "",
    val workoutDate: LocalDate? = null,
    val trackingType: String = "",
    val state: TimerRunState = TimerRunState.IDLE,
    val selectedDurationSeconds: Int = 0,
    val minimumSeconds: Int? = null,
    val maximumSeconds: Int? = null,
    val remainingMillis: Long = 0L,
    val totalMillis: Long = 0L,
    val currentSide: ExerciseSide = ExerciseSide.NONE,
    val completedSides: Set<ExerciseSide> = emptySet(),
    val perSide: Boolean = false,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val preparationRemainingSeconds: Int = 0,
    val transitionRemainingSeconds: Int = 0,
    val message: String? = null
) {
    val isActive: Boolean
        get() = state == TimerRunState.PREPARING ||
            state == TimerRunState.RUNNING ||
            state == TimerRunState.PAUSED ||
            state == TimerRunState.SIDE_TRANSITION

    val progress: Float
        get() = if (totalMillis <= 0L) 0f
        else ((totalMillis - remainingMillis).toFloat() / totalMillis.toFloat()).coerceIn(0f, 1f)

    val remainingWholeSeconds: Int
        get() = ((remainingMillis + 999L) / 1000L).toInt().coerceAtLeast(0)
}

@Serializable
data class PersistedTimerSession(
    val exerciseId: String,
    val exerciseName: String,
    val workoutDate: String,
    val trackingType: String,
    val runState: String,
    val selectedDurationSeconds: Int,
    val remainingMillisWhenPaused: Long,
    val expectedEndElapsedRealtime: Long,
    val currentSide: String,
    val leftCompleted: Boolean,
    val rightCompleted: Boolean,
    val perSide: Boolean,
    val minimumSeconds: Int? = null,
    val maximumSeconds: Int? = null,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val preparationRemainingSeconds: Int = 0,
    val transitionRemainingSeconds: Int = 0,
    val updatedAtEpochMillis: Long
)

interface MonotonicClock {
    fun elapsedRealtime(): Long
}

object SystemMonotonicClock : MonotonicClock {
    override fun elapsedRealtime(): Long = android.os.SystemClock.elapsedRealtime()
}

interface TimerSignalController {
    fun playFinalThreeSecondWarning()
    fun playSideComplete()
    fun playExerciseComplete()
    fun vibrateFinalThreeSecondWarning()
    fun vibrateSideComplete()
    fun vibrateExerciseComplete()
    fun release()
}

object NoOpTimerSignalController : TimerSignalController {
    override fun playFinalThreeSecondWarning() = Unit
    override fun playSideComplete() = Unit
    override fun playExerciseComplete() = Unit
    override fun vibrateFinalThreeSecondWarning() = Unit
    override fun vibrateSideComplete() = Unit
    override fun vibrateExerciseComplete() = Unit
    override fun release() = Unit
}

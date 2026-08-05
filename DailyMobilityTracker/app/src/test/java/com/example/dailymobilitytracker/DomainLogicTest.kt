package com.example.dailymobilitytracker

import com.example.dailymobilitytracker.data.config.WorkoutConfig
import com.example.dailymobilitytracker.data.config.WorkoutConfigValidator
import com.example.dailymobilitytracker.data.config.WorkoutExercise
import com.example.dailymobilitytracker.data.config.WorkoutInfo
import com.example.dailymobilitytracker.data.config.WorkoutSection
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.domain.ProgressCalculator
import com.example.dailymobilitytracker.domain.StreakCalculator
import com.example.dailymobilitytracker.domain.TargetTextFormatter
import com.example.dailymobilitytracker.domain.model.WorkoutStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DomainLogicTest {
    @Test
    fun formatsTargets() {
        assertEquals("10 reps", TargetTextFormatter.format("reps", 10, null, null, null))
        assertEquals("30 seconds", TargetTextFormatter.format("seconds", null, 30, null, null))
        assertEquals("Hold 10–20 seconds", TargetTextFormatter.format("hold_range", null, null, 10, 20))
        assertEquals("Complete", TargetTextFormatter.format("check_only", null, null, null, null))
        assertEquals(
            "10 reps each side",
            TargetTextFormatter.format("reps", 10, null, null, null, perSide = true)
        )
        assertEquals(
            "Custom target",
            TargetTextFormatter.format("reps", 10, null, null, null, customTargetText = "Custom target")
        )
    }

    @Test
    fun calculatesProgressAndStatus() {
        assertEquals(0, ProgressCalculator.percentage(0, 0))
        assertEquals(50, ProgressCalculator.percentage(1, 2))
        assertEquals(WorkoutStatus.NOT_STARTED, ProgressCalculator.status(0, 5))
        assertEquals(WorkoutStatus.IN_PROGRESS, ProgressCalculator.status(2, 5))
        assertEquals(WorkoutStatus.COMPLETED, ProgressCalculator.status(5, 5))
    }

    @Test
    fun currentAndLongestStreak() {
        val today = LocalDate.of(2026, 8, 5)
        val dates = listOf(
            today,
            today.minusDays(1),
            today.minusDays(2),
            today.minusDays(5)
        )
        assertEquals(3, StreakCalculator.currentStreak(dates, today))
        assertEquals(3, StreakCalculator.longestStreak(dates))
        assertEquals(0, StreakCalculator.currentStreak(listOf(today.minusDays(3)), today))
    }
}

class WorkoutConfigValidatorTest {
    private val validator = WorkoutConfigValidator()

    private fun baseConfig(exercises: List<WorkoutExercise>) = WorkoutConfig(
        schemaVersion = 1,
        workout = WorkoutInfo("id", "name", "desc"),
        sections = listOf(
            WorkoutSection("mobility", "Mobility", "desc", 1, true, exercises)
        )
    )

    @Test
    fun rejectsDuplicateExerciseIds() {
        val exercise = WorkoutExercise(
            id = "a",
            name = "A",
            order = 1,
            trackingType = "reps",
            targetReps = 10,
            perSide = false,
            instructions = "do",
            active = true
        )
        val result = validator.validate(baseConfig(listOf(exercise, exercise.copy(order = 2))))
        assertTrue(result is Result.Error)
    }

    @Test
    fun rejectsInvalidTrackingType() {
        val exercise = WorkoutExercise(
            id = "a",
            name = "A",
            order = 1,
            trackingType = "laps",
            targetReps = 10,
            perSide = false,
            instructions = "do",
            active = true
        )
        assertTrue(validator.validate(baseConfig(listOf(exercise))) is Result.Error)
    }

    @Test
    fun rejectsInvalidRepsAndHoldRange() {
        val badReps = WorkoutExercise(
            id = "a", name = "A", order = 1, trackingType = "reps",
            targetReps = 0, perSide = false, instructions = "do", active = true
        )
        assertTrue(validator.validate(baseConfig(listOf(badReps))) is Result.Error)

        val badHold = WorkoutExercise(
            id = "b", name = "B", order = 1, trackingType = "hold_range",
            minimumSeconds = 20, maximumSeconds = 10, perSide = false,
            instructions = "do", active = true
        )
        assertTrue(validator.validate(baseConfig(listOf(badHold))) is Result.Error)
    }

    @Test
    fun acceptsValidConfig() {
        val exercise = WorkoutExercise(
            id = "a", name = "A", order = 1, trackingType = "reps",
            targetReps = 10, perSide = false, instructions = "do", active = true
        )
        assertTrue(validator.validate(baseConfig(listOf(exercise))) is Result.Success)
    }
}

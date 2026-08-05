package com.example.dailymobilitytracker

import com.example.dailymobilitytracker.data.config.WorkoutConfig
import com.example.dailymobilitytracker.data.config.WorkoutConfigValidator
import com.example.dailymobilitytracker.data.config.WorkoutExercise
import com.example.dailymobilitytracker.data.config.WorkoutInfo
import com.example.dailymobilitytracker.data.config.WorkoutSection
import com.example.dailymobilitytracker.domain.ExerciseInput
import com.example.dailymobilitytracker.domain.IdGenerator
import com.example.dailymobilitytracker.domain.SectionInput
import com.example.dailymobilitytracker.domain.WorkoutDetailsInput
import com.example.dailymobilitytracker.domain.WorkoutEditorValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutEditorValidatorTest {
    @Test
    fun rejectsBlankWorkoutName() {
        val result = WorkoutEditorValidator.validateWorkoutDetails(
            WorkoutDetailsInput("   ", "desc")
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun rejectsLongWorkoutName() {
        val result = WorkoutEditorValidator.validateWorkoutDetails(
            WorkoutDetailsInput("x".repeat(101), "desc")
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun acceptsValidWorkoutDetailsAndTrims() {
        val result = WorkoutEditorValidator.validateWorkoutDetails(
            WorkoutDetailsInput("  Mobility  ", "  Daily  ")
        )
        assertTrue(result.isSuccess)
        assertEquals("Mobility", result.getOrThrow().name)
        assertEquals("Daily", result.getOrThrow().description)
    }

    @Test
    fun rejectsBlankSectionName() {
        assertTrue(
            WorkoutEditorValidator.validateSection(SectionInput("", "d")).isFailure
        )
    }

    @Test
    fun rejectsBlankExerciseName() {
        assertTrue(
            WorkoutEditorValidator.validateExercise(
                ExerciseInput(name = " ", sectionId = "mobility", trackingType = "reps", targetReps = 10)
            ).isFailure
        )
    }

    @Test
    fun rejectsInvalidReps() {
        assertTrue(
            WorkoutEditorValidator.validateExercise(
                ExerciseInput(name = "A", sectionId = "mobility", trackingType = "reps", targetReps = 0)
            ).isFailure
        )
    }

    @Test
    fun rejectsInvalidSeconds() {
        assertTrue(
            WorkoutEditorValidator.validateExercise(
                ExerciseInput(name = "A", sectionId = "mobility", trackingType = "seconds", targetSeconds = 0)
            ).isFailure
        )
    }

    @Test
    fun rejectsInvalidHoldRange() {
        assertTrue(
            WorkoutEditorValidator.validateExercise(
                ExerciseInput(
                    name = "A",
                    sectionId = "mobility",
                    trackingType = "hold_range",
                    minimumSeconds = 20,
                    maximumSeconds = 10
                )
            ).isFailure
        )
    }

    @Test
    fun acceptsCustomTargetAndCheckOnly() {
        val custom = WorkoutEditorValidator.validateExercise(
            ExerciseInput(
                name = "TYIs",
                sectionId = "activation",
                trackingType = "reps",
                targetReps = 10,
                customTargetText = "10 reps each for I, Y, T and A"
            )
        )
        assertTrue(custom.isSuccess)
        assertEquals("10 reps each for I, Y, T and A", custom.getOrThrow().customTargetText)

        val checkOnly = WorkoutEditorValidator.validateExercise(
            ExerciseInput(name = "Done", sectionId = "mobility", trackingType = "check_only")
        )
        assertTrue(checkOnly.isSuccess)
        assertEquals(null, checkOnly.getOrThrow().targetReps)
    }

    @Test
    fun clearsIrrelevantValuesWhenTrackingTypeChanges() {
        val cleaned = WorkoutEditorValidator.validateExercise(
            ExerciseInput(
                name = "Hold",
                sectionId = "mobility",
                trackingType = "hold_range",
                targetReps = 10,
                targetSeconds = 30,
                minimumSeconds = 10,
                maximumSeconds = 20
            )
        ).getOrThrow()
        assertEquals(null, cleaned.targetReps)
        assertEquals(null, cleaned.targetSeconds)
        assertEquals(10, cleaned.minimumSeconds)
        assertEquals(20, cleaned.maximumSeconds)
    }

    @Test
    fun generatesUniqueIdsWithUnicodeNames() {
        val base = IdGenerator.normalizeBase("Сила / Strength!")
        assertTrue(base.isNotBlank())
        val first = IdGenerator.uniqueId("Strength Training", emptySet())
        assertEquals("strength_training", first)
        val second = IdGenerator.uniqueId("Strength Training", setOf(first))
        assertEquals("strength_training_2", second)
    }
}

class WorkoutConfigImportValidationTest {
    private val validator = WorkoutConfigValidator()

    private fun sampleExercise(
        id: String = "a",
        order: Int = 1,
        trackingType: String = "reps",
        targetReps: Int? = 10,
        targetSeconds: Int? = null,
        minimumSeconds: Int? = null,
        maximumSeconds: Int? = null
    ) = WorkoutExercise(
        id = id,
        name = "A",
        order = order,
        trackingType = trackingType,
        targetReps = targetReps,
        targetSeconds = targetSeconds,
        minimumSeconds = minimumSeconds,
        maximumSeconds = maximumSeconds,
        perSide = false,
        instructions = "do",
        active = true
    )

    private fun config(
        schemaVersion: Int = 1,
        sections: List<WorkoutSection>
    ) = WorkoutConfig(
        schemaVersion = schemaVersion,
        workout = WorkoutInfo("id", "name", "desc"),
        sections = sections
    )

    @Test
    fun rejectsUnsupportedSchemaVersion() {
        val result = validator.validate(
            config(
                schemaVersion = 99,
                sections = listOf(
                    WorkoutSection("s", "S", "", 1, true, listOf(sampleExercise()))
                )
            )
        )
        assertTrue(result is com.example.dailymobilitytracker.core.Result.Error)
        val message = (result as com.example.dailymobilitytracker.core.Result.Error).message
        assertTrue(message.contains("schema version 99"))
        assertTrue(message.contains("supports up to version"))
    }

    @Test
    fun rejectsDuplicateSectionAndExerciseIds() {
        val exercise = sampleExercise()
        val section = WorkoutSection("s", "S", "", 1, true, listOf(exercise))
        assertTrue(
            validator.validate(config(sections = listOf(section, section.copy(order = 2))))
                is com.example.dailymobilitytracker.core.Result.Error
        )
        assertTrue(
            validator.validate(
                config(
                    sections = listOf(
                        WorkoutSection("s", "S", "", 1, true, listOf(exercise, exercise.copy(order = 2)))
                    )
                )
            ) is com.example.dailymobilitytracker.core.Result.Error
        )
    }

    @Test
    fun rejectsExcessSectionCount() {
        val sections = (1..51).map { index ->
            WorkoutSection(
                id = "s$index",
                name = "S$index",
                description = "",
                order = index,
                active = true,
                exercises = listOf(sampleExercise(id = "e$index"))
            )
        }
        assertTrue(validator.validate(config(sections = sections)) is com.example.dailymobilitytracker.core.Result.Error)
    }
}

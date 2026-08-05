package com.example.dailymobilitytracker.domain

data class WorkoutDetailsInput(
    val name: String,
    val description: String
)

data class SectionInput(
    val name: String,
    val description: String,
    val active: Boolean = true
)

data class ExerciseInput(
    val name: String,
    val sectionId: String,
    val trackingType: String,
    val targetReps: Int? = null,
    val targetSeconds: Int? = null,
    val minimumSeconds: Int? = null,
    val maximumSeconds: Int? = null,
    val perSide: Boolean = false,
    val customTargetText: String? = null,
    val instructions: String = "",
    val active: Boolean = true
)

object WorkoutEditorValidator {
    fun validateWorkoutDetails(input: WorkoutDetailsInput): Result<WorkoutDetailsInput> {
        val name = input.name.trim()
        val description = input.description.trim()
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Workout name is required."))
        if (name.length > 100) return Result.failure(IllegalArgumentException("Workout name must be at most 100 characters."))
        if (description.length > 500) {
            return Result.failure(IllegalArgumentException("Workout description must be at most 500 characters."))
        }
        return Result.success(WorkoutDetailsInput(name, description))
    }

    fun validateSection(input: SectionInput): Result<SectionInput> {
        val name = input.name.trim()
        val description = input.description.trim()
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Section name is required."))
        if (name.length > 100) return Result.failure(IllegalArgumentException("Section name must be at most 100 characters."))
        if (description.length > 500) {
            return Result.failure(IllegalArgumentException("Section description must be at most 500 characters."))
        }
        return Result.success(SectionInput(name, description, input.active))
    }

    fun validateExercise(input: ExerciseInput): Result<ExerciseInput> {
        val name = input.name.trim()
        val instructions = input.instructions.trim()
        val custom = input.customTargetText?.trim()?.ifBlank { null }
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Exercise name is required."))
        if (name.length > 120) return Result.failure(IllegalArgumentException("Exercise name must be at most 120 characters."))
        if (instructions.length > 1000) {
            return Result.failure(IllegalArgumentException("Instructions must be at most 1,000 characters."))
        }
        if ((custom?.length ?: 0) > 200) {
            return Result.failure(IllegalArgumentException("Custom target text must be at most 200 characters."))
        }
        if (input.sectionId.isBlank()) {
            return Result.failure(IllegalArgumentException("Section is required."))
        }
        if (input.trackingType !in listOf("reps", "seconds", "hold_range", "check_only")) {
            return Result.failure(IllegalArgumentException("Unsupported tracking type."))
        }

        val cleaned = when (input.trackingType) {
            "reps" -> {
                val reps = input.targetReps
                if (reps == null || reps <= 0) {
                    return Result.failure(IllegalArgumentException("Target repetitions must be greater than zero."))
                }
                input.copy(
                    name = name,
                    instructions = instructions,
                    customTargetText = custom,
                    targetReps = reps,
                    targetSeconds = null,
                    minimumSeconds = null,
                    maximumSeconds = null
                )
            }
            "seconds" -> {
                val seconds = input.targetSeconds
                if (seconds == null || seconds <= 0) {
                    return Result.failure(IllegalArgumentException("Target seconds must be greater than zero."))
                }
                input.copy(
                    name = name,
                    instructions = instructions,
                    customTargetText = custom,
                    targetReps = null,
                    targetSeconds = seconds,
                    minimumSeconds = null,
                    maximumSeconds = null
                )
            }
            "hold_range" -> {
                val min = input.minimumSeconds
                val max = input.maximumSeconds
                if (min == null || max == null || min <= 0 || max <= 0) {
                    return Result.failure(IllegalArgumentException("Hold range requires positive minimum and maximum seconds."))
                }
                if (min > max) {
                    return Result.failure(IllegalArgumentException("Hold minimum must not exceed maximum."))
                }
                input.copy(
                    name = name,
                    instructions = instructions,
                    customTargetText = custom,
                    targetReps = null,
                    targetSeconds = null,
                    minimumSeconds = min,
                    maximumSeconds = max
                )
            }
            else -> input.copy(
                name = name,
                instructions = instructions,
                customTargetText = custom,
                targetReps = null,
                targetSeconds = null,
                minimumSeconds = null,
                maximumSeconds = null
            )
        }
        return Result.success(cleaned)
    }
}

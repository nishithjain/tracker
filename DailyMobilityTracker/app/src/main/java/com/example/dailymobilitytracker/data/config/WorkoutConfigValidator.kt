package com.example.dailymobilitytracker.data.config

import com.example.dailymobilitytracker.core.Result

class WorkoutConfigValidator(
    private val maxSchemaVersion: Int = SUPPORTED_SCHEMA_VERSION
) {
    fun validate(config: WorkoutConfig): Result<WorkoutConfig> {
        val errors = mutableListOf<String>()

        if (config.schemaVersion < 1) {
            errors += "Schema version must be at least 1."
        }
        if (config.schemaVersion > maxSchemaVersion) {
            return Result.Error(
                "This workout file uses schema version ${config.schemaVersion}, but this app supports up to version $maxSchemaVersion. Update the app or use a compatible workout file."
            )
        }
        if (config.workout.id.isBlank()) errors += "Missing workout ID."
        if (config.workout.name.isBlank()) errors += "Workout name is required."
        if (config.workout.name.length > 100) errors += "Workout name must be at most 100 characters."
        if (config.workout.description.length > 500) errors += "Workout description must be at most 500 characters."
        if (config.sections.isEmpty()) errors += "No workout sections found."
        if (config.sections.size > MAX_SECTIONS) errors += "Too many sections (maximum $MAX_SECTIONS)."

        val sectionIds = mutableSetOf<String>()
        val exerciseIds = mutableSetOf<String>()
        var totalExercises = 0

        config.sections.forEach { section ->
            if (section.id.isBlank()) errors += "Section is missing an ID."
            if (!sectionIds.add(section.id)) errors += "Duplicate section ID: ${section.id}."
            if (section.name.isBlank()) errors += "Section ${section.id} is missing a name."
            if (section.name.length > 100) errors += "Section ${section.id} name is too long."
            if (section.description.length > 500) errors += "Section ${section.id} description is too long."
            if (section.order < 0) errors += "Section ${section.id} has invalid order ${section.order}."
            if (section.exercises.isEmpty() && section.active) {
                errors += "Active section ${section.id} has no exercises."
            }

            section.exercises.forEach { exercise ->
                totalExercises++
                if (exercise.id.isBlank()) errors += "Exercise in section ${section.id} is missing an ID."
                if (!exerciseIds.add(exercise.id)) errors += "Duplicate exercise ID: ${exercise.id}."
                if (exercise.name.isBlank()) errors += "Exercise ${exercise.id} is missing a name."
                if (exercise.name.length > 120) errors += "Exercise ${exercise.id} name is too long."
                if (exercise.instructions.length > 1000) errors += "Exercise ${exercise.id} instructions are too long."
                if ((exercise.customTargetText?.length ?: 0) > 200) {
                    errors += "Exercise ${exercise.id} custom target text is too long."
                }
                if (exercise.order < 0) errors += "Exercise ${exercise.id} has invalid order ${exercise.order}."
                if (exercise.trackingType !in VALID_TRACKING_TYPES) {
                    errors += "Exercise ${exercise.id} has invalid tracking type ${exercise.trackingType}."
                }
                when (exercise.trackingType) {
                    "reps" -> if (exercise.targetReps == null || exercise.targetReps <= 0) {
                        errors += "Exercise ${exercise.id} has invalid target reps: ${exercise.targetReps}."
                    }
                    "seconds" -> if (exercise.targetSeconds == null || exercise.targetSeconds <= 0) {
                        errors += "Exercise ${exercise.id} has invalid target seconds: ${exercise.targetSeconds}."
                    }
                    "hold_range" -> {
                        if (exercise.minimumSeconds == null || exercise.maximumSeconds == null) {
                            errors += "Exercise ${exercise.id} hold range is missing values."
                        } else if (exercise.minimumSeconds <= 0 || exercise.maximumSeconds <= 0) {
                            errors += "Exercise ${exercise.id} has invalid hold range values."
                        } else if (exercise.minimumSeconds > exercise.maximumSeconds) {
                            errors += "Exercise ${exercise.id} hold range minimum is greater than maximum."
                        }
                    }
                }
            }
        }

        if (totalExercises > MAX_EXERCISES) {
            errors += "Too many exercises (maximum $MAX_EXERCISES)."
        }

        return if (errors.isEmpty()) {
            Result.Success(config)
        } else {
            Result.Error(errors.joinToString("\n"))
        }
    }

    companion object {
        const val SUPPORTED_SCHEMA_VERSION = 1
        const val MAX_SECTIONS = 50
        const val MAX_EXERCISES = 500
        val VALID_TRACKING_TYPES = listOf("reps", "seconds", "hold_range", "check_only")
    }
}

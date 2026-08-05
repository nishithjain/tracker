package com.example.dailymobilitytracker.data.config

class WorkoutConfigValidator {
    fun validate(config: WorkoutConfig): Result<WorkoutConfig> {
        val errors = mutableListOf<String>()
        if (config.workout.id.isBlank()) errors += "Missing workout ID."
        if (config.sections.isEmpty()) errors += "No workout sections found."

        val sectionIds = mutableSetOf<String>()
        val exerciseIds = mutableSetOf<String>()

        config.sections.forEach { section ->
            if (section.id.isBlank()) errors += "Section is missing an ID."
            if (!sectionIds.add(section.id)) errors += "Duplicate section ID: ${section.id}."
            if (section.name.isBlank()) errors += "Section ${section.id} is missing a name."
            if (section.order < 0) errors += "Section ${section.id} has invalid order ${section.order}."

            if (section.exercises.isEmpty()) errors += "Section ${section.id} has no exercises."
            section.exercises.forEach { exercise ->
                if (exercise.id.isBlank()) errors += "Exercise in section ${section.id} is missing an ID."
                if (!exerciseIds.add(exercise.id)) errors += "Duplicate exercise ID: ${exercise.id}."
                if (exercise.name.isBlank()) errors += "Exercise ${exercise.id} is missing a name."
                if (exercise.order < 0) errors += "Exercise ${exercise.id} has invalid order ${exercise.order}."
                if (exercise.trackingType !in listOf("reps", "seconds", "hold_range", "check_only")) {
                    errors += "Exercise ${exercise.id} has invalid tracking type ${exercise.trackingType}."
                }
                if (exercise.trackingType == "reps" && (exercise.targetReps == null || exercise.targetReps <= 0)) {
                    errors += "Exercise ${exercise.id} has invalid target reps: ${exercise.targetReps}."
                }
                if (exercise.trackingType == "seconds" && (exercise.targetSeconds == null || exercise.targetSeconds <= 0)) {
                    errors += "Exercise ${exercise.id} has invalid target seconds: ${exercise.targetSeconds}."
                }
                if (exercise.trackingType == "hold_range") {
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

        return if (errors.isEmpty()) {
            Result.Success(config)
        } else {
            Result.Error(errors.joinToString(" "))
        }
    }
}

package com.example.dailymobilitytracker.domain.model

object WorkoutStatus {
    const val NOT_STARTED = "NOT_STARTED"
    const val IN_PROGRESS = "IN_PROGRESS"
    const val COMPLETED = "COMPLETED"

    fun displayLabel(status: String): String = when (status) {
        NOT_STARTED -> "Not started"
        IN_PROGRESS -> "In progress"
        COMPLETED -> "Completed"
        else -> status
    }
}

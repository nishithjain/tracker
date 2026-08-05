package com.example.dailymobilitytracker.domain

import com.example.dailymobilitytracker.domain.model.WorkoutStatus

object ProgressCalculator {
    fun percentage(completedCount: Int, totalActive: Int): Int {
        if (totalActive <= 0) return 0
        return ((completedCount.toDouble() / totalActive.toDouble()) * 100.0).toInt()
    }

    fun status(completedCount: Int, totalActive: Int): String = when {
        completedCount <= 0 -> WorkoutStatus.NOT_STARTED
        totalActive > 0 && completedCount >= totalActive -> WorkoutStatus.COMPLETED
        else -> WorkoutStatus.IN_PROGRESS
    }

    fun remaining(completedCount: Int, totalActive: Int): Int = (totalActive - completedCount).coerceAtLeast(0)
}

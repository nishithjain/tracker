package com.example.dailymobilitytracker.domain.settings

import kotlinx.coroutines.flow.Flow

data class WorkoutEditingPreferences(
    val allowNonTodayEditing: Boolean = false
)

interface WorkoutEditingSettingsRepository {
    val allowNonTodayEditing: Flow<Boolean>
    val preferences: Flow<WorkoutEditingPreferences>

    suspend fun getAllowNonTodayEditing(): Boolean

    suspend fun setAllowNonTodayEditing(enabled: Boolean)
}

package com.example.dailymobilitytracker.testing

import com.example.dailymobilitytracker.domain.settings.WorkoutEditingPreferences
import com.example.dailymobilitytracker.domain.settings.WorkoutEditingSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class FakeWorkoutEditingSettingsRepository(
    initiallyEnabled: Boolean = false
) : WorkoutEditingSettingsRepository {
    private val enabled = MutableStateFlow(initiallyEnabled)

    override val allowNonTodayEditing: Flow<Boolean> = enabled.asStateFlow()

    override val preferences: Flow<WorkoutEditingPreferences> =
        enabled.map { WorkoutEditingPreferences(allowNonTodayEditing = it) }

    override suspend fun getAllowNonTodayEditing(): Boolean = enabled.value

    override suspend fun setAllowNonTodayEditing(enabled: Boolean) {
        this.enabled.value = enabled
    }
}

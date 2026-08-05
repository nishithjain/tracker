package com.example.dailymobilitytracker.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.domain.model.ConfigurationInfo
import com.example.dailymobilitytracker.domain.model.ExportPayload
import com.example.dailymobilitytracker.domain.usecase.ConfigurationSyncUseCase
import com.example.dailymobilitytracker.domain.usecase.ExportType
import com.example.dailymobilitytracker.domain.usecase.ExportUseCase
import com.example.dailymobilitytracker.domain.usecase.ProfileUseCase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val personName: String = "",
    val editName: String = "",
    val nameError: String? = null,
    val isSavingName: Boolean = false,
    val configuration: ConfigurationInfo? = null,
    val appVersion: String = "",
    val databaseVersion: Int = 1,
    val resetCompleted: Boolean = false,
    val isExporting: Boolean = false
)

sealed class SettingsEvent {
    data class Message(val text: String) : SettingsEvent()
    data class ExportReady(val payload: ExportPayload, val share: Boolean) : SettingsEvent()
}

class SettingsViewModel(
    private val profileUseCase: ProfileUseCase,
    private val configurationSyncUseCase: ConfigurationSyncUseCase,
    private val exportUseCase: ExportUseCase,
    private val appVersionName: String,
    private val databaseVersion: Int
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        SettingsUiState(appVersion = appVersionName, databaseVersion = databaseVersion)
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<SettingsEvent>()
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            profileUseCase.observeProfile().collect { profile ->
                _uiState.update {
                    it.copy(
                        personName = profile?.personName.orEmpty(),
                        editName = if (it.editName.isBlank()) profile?.personName.orEmpty() else it.editName
                    )
                }
            }
        }
        viewModelScope.launch {
            when (val info = configurationSyncUseCase.configurationInfo()) {
                is Result.Success -> _uiState.update { it.copy(configuration = info.data) }
                is Result.Error -> _events.emit(SettingsEvent.Message(info.message))
            }
            configurationSyncUseCase.observeEditableWorkout().collect { workout ->
                if (workout == null) return@collect
                _uiState.update { state ->
                    val previous = state.configuration
                    state.copy(
                        configuration = ConfigurationInfo(
                            workoutId = workout.workoutId,
                            workoutName = workout.name,
                            workoutDescription = workout.description,
                            schemaVersion = workout.schemaVersion,
                            configurationRevision = workout.configurationRevision,
                            source = workout.source,
                            sectionCount = workout.sections.size,
                            activeSectionCount = workout.sections.count { it.active },
                            activeExerciseCount = workout.exercises.count { it.active },
                            lastUpdated = workout.updatedAt,
                            statusMessage = previous?.statusMessage
                                ?: "Active configuration loaded from Room."
                        )
                    )
                }
            }
        }
    }

    fun refreshConfiguration() {
        viewModelScope.launch {
            when (val info = configurationSyncUseCase.configurationInfo()) {
                is Result.Success -> _uiState.update { it.copy(configuration = info.data) }
                is Result.Error -> _events.emit(SettingsEvent.Message(info.message))
            }
        }
    }

    fun onEditNameChange(value: String) {
        _uiState.update { it.copy(editName = value, nameError = null) }
    }

    fun saveName() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingName = true, nameError = null) }
            when (val result = profileUseCase.updateName(_uiState.value.editName)) {
                is Result.Success -> {
                    _uiState.update {
                        it.copy(
                            isSavingName = false,
                            personName = result.data.personName,
                            editName = result.data.personName
                        )
                    }
                    _events.emit(SettingsEvent.Message("Name updated."))
                }
                is Result.Error -> _uiState.update {
                    it.copy(isSavingName = false, nameError = result.message)
                }
            }
        }
    }

    fun resetSetup() {
        viewModelScope.launch {
            when (val result = profileUseCase.resetSetup()) {
                is Result.Success -> _uiState.update { it.copy(resetCompleted = true) }
                is Result.Error -> _events.emit(SettingsEvent.Message(result.message))
            }
        }
    }

    fun export(type: ExportType, share: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            when (val result = exportUseCase.export(type)) {
                is Result.Success -> {
                    _uiState.update { it.copy(isExporting = false) }
                    _events.emit(SettingsEvent.ExportReady(result.data, share))
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isExporting = false) }
                    _events.emit(SettingsEvent.Message(result.message))
                }
            }
        }
    }
}

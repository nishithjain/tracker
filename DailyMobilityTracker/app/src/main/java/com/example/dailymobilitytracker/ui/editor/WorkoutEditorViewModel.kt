package com.example.dailymobilitytracker.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.config.WorkoutConfig
import com.example.dailymobilitytracker.domain.ExerciseInput
import com.example.dailymobilitytracker.domain.SectionInput
import com.example.dailymobilitytracker.domain.WorkoutDetailsInput
import com.example.dailymobilitytracker.domain.model.EditableExercise
import com.example.dailymobilitytracker.domain.model.EditableSection
import com.example.dailymobilitytracker.domain.model.EditableWorkout
import com.example.dailymobilitytracker.domain.model.ExportPayload
import com.example.dailymobilitytracker.domain.model.ImportPreview
import com.example.dailymobilitytracker.domain.usecase.ConfigurationSyncUseCase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WorkoutEditorUiState(
    val isLoading: Boolean = true,
    val workout: EditableWorkout? = null,
    val errorMessage: String? = null,
    val saveMessage: String? = null,
    val includeInactiveInExport: Boolean = false,
    val importPreview: ImportPreview? = null,
    val pendingImportConfig: WorkoutConfig? = null,
    val showRestoreConfirm: Boolean = false,
    val isBusy: Boolean = false
)

sealed class WorkoutEditorEvent {
    data class Message(val text: String) : WorkoutEditorEvent()
    data class ExportReady(val payload: ExportPayload) : WorkoutEditorEvent()
    data class RequestImportRead(val ignored: Unit = Unit) : WorkoutEditorEvent()
}

class WorkoutEditorViewModel(
    private val configurationSyncUseCase: ConfigurationSyncUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(WorkoutEditorUiState())
    val uiState: StateFlow<WorkoutEditorUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<WorkoutEditorEvent>()
    val events: SharedFlow<WorkoutEditorEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            when (val init = configurationSyncUseCase.synchronize()) {
                is Result.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = init.message)
                }
                is Result.Success -> {
                    configurationSyncUseCase.observeEditableWorkout().collect { workout ->
                        _uiState.update {
                            it.copy(isLoading = false, workout = workout, errorMessage = null)
                        }
                    }
                }
            }
        }
    }

    fun setIncludeInactive(value: Boolean) {
        _uiState.update { it.copy(includeInactiveInExport = value) }
    }

    fun saveWorkoutDetails(name: String, description: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            when (
                val result = configurationSyncUseCase.updateWorkoutDetails(
                    WorkoutDetailsInput(name, description)
                )
            ) {
                is Result.Success -> {
                    _uiState.update { it.copy(isBusy = false, saveMessage = "Saved") }
                    _events.emit(WorkoutEditorEvent.Message("Workout details saved."))
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isBusy = false) }
                    _events.emit(WorkoutEditorEvent.Message(result.message))
                }
            }
        }
    }

    fun addSection(name: String, description: String) {
        viewModelScope.launch {
            when (
                val result = configurationSyncUseCase.addSection(
                    SectionInput(name = name, description = description, active = true)
                )
            ) {
                is Result.Success -> _events.emit(WorkoutEditorEvent.Message("Section added."))
                is Result.Error -> _events.emit(WorkoutEditorEvent.Message(result.message))
            }
        }
    }

    fun updateSection(section: EditableSection, name: String, description: String, active: Boolean) {
        viewModelScope.launch {
            when (
                val result = configurationSyncUseCase.updateSection(
                    section.sectionId,
                    SectionInput(name, description, active)
                )
            ) {
                is Result.Success -> _events.emit(WorkoutEditorEvent.Message("Section updated."))
                is Result.Error -> _events.emit(WorkoutEditorEvent.Message(result.message))
            }
        }
    }

    fun deactivateSection(section: EditableSection) {
        viewModelScope.launch {
            when (val result = configurationSyncUseCase.deactivateSection(section.sectionId)) {
                is Result.Success -> _events.emit(WorkoutEditorEvent.Message("Section deactivated."))
                is Result.Error -> _events.emit(WorkoutEditorEvent.Message(result.message))
            }
        }
    }

    fun moveSection(sectionId: String, up: Boolean) {
        val workout = _uiState.value.workout ?: return
        val ids = workout.sections.map { it.sectionId }.toMutableList()
        val index = ids.indexOf(sectionId)
        if (index < 0) return
        val target = if (up) index - 1 else index + 1
        if (target !in ids.indices) return
        ids[index] = ids[target].also { ids[target] = ids[index] }
        viewModelScope.launch {
            when (val result = configurationSyncUseCase.reorderSections(ids)) {
                is Result.Success -> Unit
                is Result.Error -> _events.emit(WorkoutEditorEvent.Message(result.message))
            }
        }
    }

    fun saveExercise(exerciseId: String?, input: ExerciseInput) {
        viewModelScope.launch {
            val result = if (exerciseId == null) {
                configurationSyncUseCase.addExercise(input)
            } else {
                configurationSyncUseCase.updateExercise(exerciseId, input)
            }
            when (result) {
                is Result.Success -> _events.emit(
                    WorkoutEditorEvent.Message(if (exerciseId == null) "Exercise added." else "Exercise updated.")
                )
                is Result.Error -> _events.emit(WorkoutEditorEvent.Message(result.message))
            }
        }
    }

    fun duplicateExercise(exercise: EditableExercise) {
        viewModelScope.launch {
            when (val result = configurationSyncUseCase.duplicateExercise(exercise.exerciseId)) {
                is Result.Success -> _events.emit(WorkoutEditorEvent.Message("Exercise duplicated."))
                is Result.Error -> _events.emit(WorkoutEditorEvent.Message(result.message))
            }
        }
    }

    fun deactivateExercise(exercise: EditableExercise) {
        viewModelScope.launch {
            when (val result = configurationSyncUseCase.deactivateExercise(exercise.exerciseId)) {
                is Result.Success -> _events.emit(WorkoutEditorEvent.Message("Exercise deactivated."))
                is Result.Error -> _events.emit(WorkoutEditorEvent.Message(result.message))
            }
        }
    }

    fun moveExercise(exerciseId: String, sectionId: String, up: Boolean) {
        val workout = _uiState.value.workout ?: return
        val ids = workout.exercises.filter { it.sectionId == sectionId }.map { it.exerciseId }.toMutableList()
        val index = ids.indexOf(exerciseId)
        if (index < 0) return
        val target = if (up) index - 1 else index + 1
        if (target !in ids.indices) return
        ids[index] = ids[target].also { ids[target] = ids[index] }
        viewModelScope.launch {
            when (val result = configurationSyncUseCase.reorderExercises(sectionId, ids)) {
                is Result.Success -> Unit
                is Result.Error -> _events.emit(WorkoutEditorEvent.Message(result.message))
            }
        }
    }

    fun exportJson() {
        viewModelScope.launch {
            when (
                val result = configurationSyncUseCase.exportJson(_uiState.value.includeInactiveInExport)
            ) {
                is Result.Success -> _events.emit(WorkoutEditorEvent.ExportReady(result.data))
                is Result.Error -> _events.emit(WorkoutEditorEvent.Message(result.message))
            }
        }
    }

    fun onImportFileText(text: String) {
        viewModelScope.launch {
            when (val result = configurationSyncUseCase.prepareImport(text)) {
                is Result.Success -> _uiState.update {
                    it.copy(
                        pendingImportConfig = result.data.first,
                        importPreview = result.data.second,
                        errorMessage = null
                    )
                }
                is Result.Error -> {
                    _uiState.update { it.copy(importPreview = null, pendingImportConfig = null) }
                    _events.emit(WorkoutEditorEvent.Message(result.message))
                }
            }
        }
    }

    fun confirmImport() {
        val config = _uiState.value.pendingImportConfig ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            when (val result = configurationSyncUseCase.applyImport(config)) {
                is Result.Success -> {
                    _uiState.update {
                        it.copy(isBusy = false, importPreview = null, pendingImportConfig = null)
                    }
                    _events.emit(WorkoutEditorEvent.Message("Workout imported."))
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isBusy = false) }
                    _events.emit(WorkoutEditorEvent.Message(result.message))
                }
            }
        }
    }

    fun cancelImport() {
        _uiState.update { it.copy(importPreview = null, pendingImportConfig = null) }
    }

    fun requestRestoreConfirm() {
        _uiState.update { it.copy(showRestoreConfirm = true) }
    }

    fun dismissRestoreConfirm() {
        _uiState.update { it.copy(showRestoreConfirm = false) }
    }

    fun restoreDefault() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, showRestoreConfirm = false) }
            when (val result = configurationSyncUseCase.restoreDefault()) {
                is Result.Success -> {
                    _uiState.update { it.copy(isBusy = false) }
                    _events.emit(WorkoutEditorEvent.Message("Default workout restored."))
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isBusy = false) }
                    _events.emit(WorkoutEditorEvent.Message(result.message))
                }
            }
        }
    }
}

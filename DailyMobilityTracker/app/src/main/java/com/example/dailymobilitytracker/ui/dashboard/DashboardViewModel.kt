package com.example.dailymobilitytracker.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.domain.model.DashboardUiModel
import com.example.dailymobilitytracker.domain.model.NotesSaveState
import com.example.dailymobilitytracker.domain.usecase.ConfigurationSyncUseCase
import com.example.dailymobilitytracker.domain.usecase.ProfileUseCase
import com.example.dailymobilitytracker.domain.usecase.WorkoutUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DashboardScreenState(
    val isLoading: Boolean = true,
    val configError: String? = null,
    val dashboard: DashboardUiModel? = null,
    val message: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class DashboardViewModel(
    private val profileUseCase: ProfileUseCase,
    private val workoutUseCase: WorkoutUseCase,
    private val configurationSyncUseCase: ConfigurationSyncUseCase
) : ViewModel() {
    private val selectedDate = MutableStateFlow(LocalDate.now())
    private val _uiState = MutableStateFlow(DashboardScreenState())
    val uiState: StateFlow<DashboardScreenState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>()
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var notesJob: Job? = null
    private var observeJob: Job? = null

    init {
        viewModelScope.launch {
            when (val sync = configurationSyncUseCase.synchronize()) {
                is Result.Error -> {
                    _uiState.update { it.copy(isLoading = false, configError = sync.message) }
                }
                is Result.Success -> startObserving()
            }
        }
    }

    private fun startObserving() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            combine(profileUseCase.observeProfile(), selectedDate) { profile, date ->
                profile to date
            }.flatMapLatest { (profile, date) ->
                val name = profile?.personName.orEmpty()
                workoutUseCase.observeDashboard(date, name)
            }.collectLatest { dashboard ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        configError = null,
                        dashboard = dashboard
                    )
                }
            }
        }
    }

    fun selectPreviousDay() {
        selectedDate.update { it.minusDays(1) }
    }

    fun selectNextDay() {
        selectedDate.update { it.plusDays(1) }
    }

    fun selectToday() {
        selectedDate.value = LocalDate.now()
    }

    fun openDate(date: LocalDate) {
        selectedDate.value = date
    }

    fun toggleExercise(exerciseId: String) {
        val date = selectedDate.value
        viewModelScope.launch {
            when (val result = workoutUseCase.toggleExercise(date, exerciseId)) {
                is Result.Error -> _events.emit(result.message)
                is Result.Success -> Unit
            }
        }
    }

    fun markAllComplete() {
        viewModelScope.launch {
            when (val result = workoutUseCase.markAllComplete(selectedDate.value)) {
                is Result.Error -> _events.emit(result.message)
                is Result.Success -> _events.emit("All exercises marked complete.")
            }
        }
    }

    fun resetDay(clearNotes: Boolean) {
        viewModelScope.launch {
            when (val result = workoutUseCase.resetDay(selectedDate.value, clearNotes)) {
                is Result.Error -> _events.emit(result.message)
                is Result.Success -> _events.emit("Day reset.")
            }
        }
    }

    fun onNotesChanged(notes: String) {
        val date = selectedDate.value
        _uiState.update { state ->
            state.copy(
                dashboard = state.dashboard?.copy(
                    notes = notes,
                    notesSaveState = NotesSaveState.Saving
                )
            )
        }
        notesJob?.cancel()
        notesJob = viewModelScope.launch {
            delay(600)
            when (val result = workoutUseCase.saveNotes(date, notes)) {
                is Result.Success -> _uiState.update { state ->
                    state.copy(
                        dashboard = state.dashboard?.copy(notesSaveState = NotesSaveState.Saved)
                    )
                }
                is Result.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            dashboard = state.dashboard?.copy(notesSaveState = NotesSaveState.Failed)
                        )
                    }
                    _events.emit(result.message)
                }
            }
        }
    }

    fun saveNotesNow() {
        val dashboard = _uiState.value.dashboard ?: return
        val date = selectedDate.value
        notesJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(dashboard = dashboard.copy(notesSaveState = NotesSaveState.Saving))
            }
            when (val result = workoutUseCase.saveNotes(date, dashboard.notes)) {
                is Result.Success -> _uiState.update {
                    it.copy(dashboard = it.dashboard?.copy(notesSaveState = NotesSaveState.Saved))
                }
                is Result.Error -> {
                    _uiState.update {
                        it.copy(dashboard = it.dashboard?.copy(notesSaveState = NotesSaveState.Failed))
                    }
                    _events.emit(result.message)
                }
            }
        }
    }
}

package com.example.dailymobilitytracker.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.domain.DefaultWorkoutDatePolicy
import com.example.dailymobilitytracker.domain.WorkoutDatePolicy
import com.example.dailymobilitytracker.domain.model.DashboardExercise
import com.example.dailymobilitytracker.domain.model.DashboardUiModel
import com.example.dailymobilitytracker.domain.model.NotesSaveState
import com.example.dailymobilitytracker.domain.timer.ExerciseTimerCoordinator
import com.example.dailymobilitytracker.domain.timer.ExerciseTimerState
import com.example.dailymobilitytracker.domain.timer.TimerRunState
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DashboardScreenState(
    val isLoading: Boolean = true,
    val configError: String? = null,
    val dashboard: DashboardUiModel? = null,
    val profilePhotoPath: String? = null,
    val timerState: ExerciseTimerState = ExerciseTimerState(),
    val replaceTimerDialog: String? = null,
    val message: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class DashboardViewModel(
    private val profileUseCase: ProfileUseCase,
    private val workoutUseCase: WorkoutUseCase,
    private val configurationSyncUseCase: ConfigurationSyncUseCase,
    private val dateTimeProvider: DateTimeProvider,
    private val workoutDatePolicy: WorkoutDatePolicy,
    private val timerCoordinator: ExerciseTimerCoordinator
) : ViewModel() {
    private val selectedDate = MutableStateFlow(dateTimeProvider.today())
    private val calendarDay = MutableStateFlow(dateTimeProvider.today())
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
                is Result.Success -> {
                    timerCoordinator.restoreIfNeeded(dateTimeProvider.today())
                    startObserving()
                }
            }
        }
        viewModelScope.launch {
            timerCoordinator.state.collectLatest { timer ->
                _uiState.update { it.copy(timerState = timer) }
                if (timer.state == TimerRunState.COMPLETED && timer.message != null) {
                    _events.emit(timer.message)
                    timerCoordinator.clearCompleted()
                }
            }
        }
    }

    private fun startObserving() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            combine(
                profileUseCase.observeProfile(),
                selectedDate,
                calendarDay
            ) { profile, date, _ ->
                Triple(profile?.personName.orEmpty(), profile?.profilePhotoPath, date)
            }.flatMapLatest { (name, photoPath, date) ->
                workoutUseCase.observeDashboard(date, name).map { dashboard ->
                    dashboard to photoPath
                }
            }.collectLatest { (dashboard, photoPath) ->
                if (!dashboard.isEditable) {
                    cancelPendingNotesSave()
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        configError = null,
                        dashboard = dashboard,
                        profilePhotoPath = photoPath
                    )
                }
            }
        }
    }

    fun onForeground() {
        calendarDay.value = dateTimeProvider.today()
        timerCoordinator.onForeground()
        val dashboard = _uiState.value.dashboard
        if (dashboard != null) {
            selectedDate.update { it }
        }
    }

    fun selectPreviousDay() {
        cancelPendingNotesSave()
        selectedDate.update { it.minusDays(1) }
    }

    fun selectNextDay() {
        cancelPendingNotesSave()
        val maxFuture = dateTimeProvider.today().plusYears(1)
        selectedDate.update { current ->
            val next = current.plusDays(1)
            if (next.isAfter(maxFuture)) current else next
        }
    }

    fun selectToday() {
        cancelPendingNotesSave()
        selectedDate.value = dateTimeProvider.today()
        calendarDay.value = dateTimeProvider.today()
    }

    fun openDate(date: LocalDate) {
        cancelPendingNotesSave()
        val maxFuture = dateTimeProvider.today().plusYears(1)
        selectedDate.value = if (date.isAfter(maxFuture)) maxFuture else date
        calendarDay.value = dateTimeProvider.today()
    }

    fun toggleExercise(exerciseId: String) {
        if (!ensureEditable()) return
        val date = selectedDate.value
        viewModelScope.launch {
            timerCoordinator.onManualCompletion(exerciseId)
            when (val result = workoutUseCase.toggleExercise(date, exerciseId)) {
                is Result.Error -> _events.emit(result.message)
                is Result.Success -> Unit
            }
        }
    }

    fun startTimer(exercise: DashboardExercise, selectedDurationSeconds: Int) {
        val date = selectedDate.value
        if (!workoutDatePolicy.canRunLiveTimer(date)) {
            viewModelScope.launch {
                _events.emit(DefaultWorkoutDatePolicy.TIMER_REJECTED_MESSAGE)
            }
            return
        }
        val outcome = timerCoordinator.start(
            ExerciseTimerCoordinator.StartRequest(
                exerciseId = exercise.exerciseId,
                exerciseName = exercise.name,
                workoutDate = date,
                trackingType = exercise.trackingType,
                perSide = exercise.perSide,
                targetSeconds = exercise.targetSeconds,
                minimumSeconds = exercise.minimumSeconds,
                maximumSeconds = exercise.maximumSeconds,
                selectedDurationSeconds = selectedDurationSeconds
            )
        )
        when (outcome) {
            is ExerciseTimerCoordinator.StartOutcome.Started -> Unit
            is ExerciseTimerCoordinator.StartOutcome.RequiresConfirmation -> {
                _uiState.update {
                    it.copy(
                        replaceTimerDialog =
                            "Another exercise timer is running (${outcome.activeExerciseName}).\n\nStop it and start this timer?"
                    )
                }
            }
            is ExerciseTimerCoordinator.StartOutcome.Rejected -> {
                viewModelScope.launch { _events.emit(outcome.message) }
            }
        }
    }

    fun confirmReplaceTimer() {
        _uiState.update { it.copy(replaceTimerDialog = null) }
        when (val outcome = timerCoordinator.confirmReplaceAndStart()) {
            is ExerciseTimerCoordinator.StartOutcome.Rejected -> {
                viewModelScope.launch { _events.emit(outcome.message) }
            }
            else -> Unit
        }
    }

    fun dismissReplaceTimer() {
        timerCoordinator.cancelReplaceRequest()
        _uiState.update { it.copy(replaceTimerDialog = null) }
    }

    fun pauseTimer() = timerCoordinator.pause()
    fun resumeTimer() = timerCoordinator.resume()
    fun restartTimer() = timerCoordinator.restartCurrentSide()
    fun stopTimer() = timerCoordinator.stop()
    fun switchTimerSide() = timerCoordinator.switchSide()

    fun markAllComplete() {
        if (!ensureEditable()) return
        val date = selectedDate.value
        viewModelScope.launch {
            when (val result = workoutUseCase.markAllComplete(date)) {
                is Result.Error -> _events.emit(result.message)
                is Result.Success -> _events.emit("All exercises marked complete.")
            }
        }
    }

    fun resetDay(clearNotes: Boolean) {
        if (!ensureEditable()) return
        val date = selectedDate.value
        viewModelScope.launch {
            when (val result = workoutUseCase.resetDay(date, clearNotes)) {
                is Result.Error -> _events.emit(result.message)
                is Result.Success -> _events.emit("Day reset.")
            }
        }
    }

    fun onNotesChanged(notes: String) {
        if (!ensureEditable()) return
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
            val stillEditable = _uiState.value.dashboard?.isEditable == true
            if (!stillEditable) return@launch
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
        if (!dashboard.isEditable) {
            cancelPendingNotesSave()
            return
        }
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

    private fun ensureEditable(): Boolean {
        val dashboard = _uiState.value.dashboard
        if (dashboard != null && dashboard.isEditable) return true
        viewModelScope.launch {
            _events.emit(DefaultWorkoutDatePolicy.READ_ONLY_MESSAGE)
        }
        return false
    }

    private fun cancelPendingNotesSave() {
        notesJob?.cancel()
        notesJob = null
    }
}

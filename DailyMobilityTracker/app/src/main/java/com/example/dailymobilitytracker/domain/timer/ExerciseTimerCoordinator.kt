package com.example.dailymobilitytracker.domain.timer

import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.preferences.TimerSettingsRepository
import com.example.dailymobilitytracker.domain.DefaultWorkoutDatePolicy
import com.example.dailymobilitytracker.domain.WorkoutDatePolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ExerciseTimerCoordinator(
    private val scope: CoroutineScope,
    private val settingsRepository: TimerSettingsRepository,
    private val workoutDatePolicy: WorkoutDatePolicy,
    private val clock: MonotonicClock = SystemMonotonicClock,
    private val signals: TimerSignalController = NoOpTimerSignalController,
    private val onExerciseCompleted: suspend (LocalDate, String, Int) -> Result<Unit>,
    private val settingsProvider: suspend () -> TimerSettings = { settingsRepository.getSettings() },
    private val persistSessions: Boolean = true
) {
    private val _state = MutableStateFlow(ExerciseTimerState())
    val state: StateFlow<ExerciseTimerState> = _state.asStateFlow()

    private var tickJob: Job? = null
    private var expectedEndElapsed: Long = 0L
    private var remainingWhenPaused: Long = 0L
    private var warnedSeconds: MutableSet<Int> = mutableSetOf()
    private var pendingReplaceRequest: StartRequest? = null

    data class StartRequest(
        val exerciseId: String,
        val exerciseName: String,
        val workoutDate: LocalDate,
        val trackingType: String,
        val perSide: Boolean,
        val targetSeconds: Int?,
        val minimumSeconds: Int?,
        val maximumSeconds: Int?,
        val selectedDurationSeconds: Int
    )

    sealed class StartOutcome {
        data object Started : StartOutcome()
        data class RequiresConfirmation(val activeExerciseName: String) : StartOutcome()
        data class Rejected(val message: String) : StartOutcome()
    }

    fun start(request: StartRequest, forceReplace: Boolean = false): StartOutcome {
        if (!workoutDatePolicy.canRunLiveTimer(request.workoutDate)) {
            return StartOutcome.Rejected(DefaultWorkoutDatePolicy.TIMER_REJECTED_MESSAGE)
        }
        if (request.trackingType != "seconds" && request.trackingType != "hold_range") {
            return StartOutcome.Rejected("This exercise does not support a timer.")
        }
        val duration = resolveDuration(request)
            ?: return StartOutcome.Rejected("Please choose a valid hold duration.")

        val current = _state.value
        if (current.isActive && current.exerciseId != request.exerciseId && !forceReplace) {
            pendingReplaceRequest = request
            return StartOutcome.RequiresConfirmation(current.exerciseName)
        }

        stopInternal(clearPersistence = true, markCancelled = current.isActive)
        pendingReplaceRequest = null

        scope.launch {
            val settings = settingsProvider()
            val side = if (request.perSide) ExerciseSide.LEFT else ExerciseSide.NONE
            val prep = settings.preparationCountdown.seconds
            val totalMillis = duration * 1000L
            warnedSeconds.clear()
            remainingWhenPaused = totalMillis
            expectedEndElapsed = 0L

            val base = ExerciseTimerState(
                exerciseId = request.exerciseId,
                exerciseName = request.exerciseName,
                workoutDate = request.workoutDate,
                trackingType = request.trackingType,
                selectedDurationSeconds = duration,
                minimumSeconds = request.minimumSeconds,
                maximumSeconds = request.maximumSeconds,
                remainingMillis = totalMillis,
                totalMillis = totalMillis,
                currentSide = side,
                completedSides = emptySet(),
                perSide = request.perSide,
                soundEnabled = settings.soundEnabled,
                vibrationEnabled = settings.vibrationEnabled
            )

            if (prep > 0) {
                expectedEndElapsed = clock.elapsedRealtime() + prep * 1000L
                remainingWhenPaused = prep * 1000L
                _state.value = base.copy(
                    state = TimerRunState.PREPARING,
                    preparationRemainingSeconds = prep,
                    remainingMillis = prep * 1000L,
                    totalMillis = prep * 1000L,
                    message = "Get ready"
                )
                persist()
                startTicker()
            } else {
                beginRunningSegment(base)
            }
        }
        return StartOutcome.Started
    }

    fun confirmReplaceAndStart(): StartOutcome {
        val request = pendingReplaceRequest
            ?: return StartOutcome.Rejected("No pending timer request.")
        return start(request, forceReplace = true)
    }

    fun cancelReplaceRequest() {
        pendingReplaceRequest = null
    }

    fun pause() {
        val current = _state.value
        if (current.state != TimerRunState.RUNNING &&
            current.state != TimerRunState.PREPARING &&
            current.state != TimerRunState.SIDE_TRANSITION
        ) {
            return
        }
        tickJob?.cancel()
        tickJob = null
        remainingWhenPaused = current.remainingMillis.coerceAtLeast(0L)
        _state.update {
            it.copy(
                state = TimerRunState.PAUSED,
                remainingMillis = remainingWhenPaused,
                message = "Paused"
            )
        }
        scope.launch { persist() }
    }

    fun resume() {
        val current = _state.value
        if (current.state != TimerRunState.PAUSED) return
        if (current.workoutDate == null || !workoutDatePolicy.canRunLiveTimer(current.workoutDate)) {
            stopInternal(clearPersistence = true, markCancelled = true)
            return
        }
        when {
            current.preparationRemainingSeconds > 0 && current.totalMillis == current.remainingMillis -> {
                _state.update { it.copy(state = TimerRunState.PREPARING, message = "Get ready") }
                startTicker()
            }
            current.transitionRemainingSeconds > 0 -> {
                _state.update { it.copy(state = TimerRunState.SIDE_TRANSITION) }
                expectedEndElapsed = clock.elapsedRealtime() + current.transitionRemainingSeconds * 1000L
                startTicker()
            }
            else -> {
                expectedEndElapsed = clock.elapsedRealtime() + remainingWhenPaused
                _state.update {
                    it.copy(
                        state = TimerRunState.RUNNING,
                        remainingMillis = remainingWhenPaused,
                        message = null
                    )
                }
                persistAsync()
                startTicker()
            }
        }
    }

    fun restartCurrentSide() {
        val current = _state.value
        if (current.exerciseId.isBlank() || current.workoutDate == null) return
        if (!workoutDatePolicy.canRunLiveTimer(current.workoutDate)) return
        warnedSeconds.clear()
        val total = current.selectedDurationSeconds * 1000L
        remainingWhenPaused = total
        beginRunningSegment(
            current.copy(
                remainingMillis = total,
                totalMillis = total,
                preparationRemainingSeconds = 0,
                transitionRemainingSeconds = 0,
                message = null
            )
        )
    }

    fun restartExercise() {
        val current = _state.value
        if (current.exerciseId.isBlank() || current.workoutDate == null) return
        start(
            StartRequest(
                exerciseId = current.exerciseId,
                exerciseName = current.exerciseName,
                workoutDate = current.workoutDate,
                trackingType = current.trackingType,
                perSide = current.perSide,
                targetSeconds = current.selectedDurationSeconds.takeIf { current.trackingType == "seconds" },
                minimumSeconds = current.minimumSeconds,
                maximumSeconds = current.maximumSeconds,
                selectedDurationSeconds = current.selectedDurationSeconds
            ),
            forceReplace = true
        )
    }

    fun switchSide() {
        val current = _state.value
        if (!current.perSide || current.workoutDate == null) return
        if (!workoutDatePolicy.canRunLiveTimer(current.workoutDate)) return
        if (current.currentSide != ExerciseSide.LEFT) return
        if (current.completedSides.contains(ExerciseSide.LEFT)) return
        enterSideTransition(current.copy(completedSides = current.completedSides + ExerciseSide.LEFT))
    }

    fun stop() {
        stopInternal(clearPersistence = true, markCancelled = true)
    }

    fun clearCompleted() {
        if (_state.value.state == TimerRunState.COMPLETED || _state.value.state == TimerRunState.CANCELLED) {
            _state.value = ExerciseTimerState()
        }
    }

    fun onManualCompletion(exerciseId: String) {
        if (_state.value.exerciseId == exerciseId && _state.value.isActive) {
            stopInternal(clearPersistence = true, markCancelled = true)
        }
    }

    fun onForeground() {
        val current = _state.value
        if (!current.isActive) return
        if (current.workoutDate == null || !workoutDatePolicy.canRunLiveTimer(current.workoutDate)) {
            stopInternal(clearPersistence = true, markCancelled = true)
            return
        }
        if (current.state == TimerRunState.PAUSED) return
        advanceFromElapsed()
        if (_state.value.isActive && tickJob?.isActive != true) {
            startTicker()
        }
    }

    suspend fun restoreIfNeeded(today: LocalDate) {
        val session = settingsRepository.loadActiveSession() ?: return
        val date = runCatching { LocalDate.parse(session.workoutDate) }.getOrNull()
        if (date == null || date != today || !workoutDatePolicy.canRunLiveTimer(date)) {
            settingsRepository.saveActiveSession(null)
            return
        }
        val runState = runCatching { TimerRunState.valueOf(session.runState) }.getOrNull()
            ?: TimerRunState.IDLE
        if (runState == TimerRunState.IDLE ||
            runState == TimerRunState.COMPLETED ||
            runState == TimerRunState.CANCELLED
        ) {
            settingsRepository.saveActiveSession(null)
            return
        }
        val side = runCatching { ExerciseSide.valueOf(session.currentSide) }.getOrDefault(ExerciseSide.NONE)
        val completed = buildSet {
            if (session.leftCompleted) add(ExerciseSide.LEFT)
            if (session.rightCompleted) add(ExerciseSide.RIGHT)
        }
        val total = session.selectedDurationSeconds * 1000L
        expectedEndElapsed = session.expectedEndElapsedRealtime
        remainingWhenPaused = session.remainingMillisWhenPaused
        warnedSeconds.clear()
        _state.value = ExerciseTimerState(
            exerciseId = session.exerciseId,
            exerciseName = session.exerciseName,
            workoutDate = date,
            trackingType = session.trackingType,
            state = runState,
            selectedDurationSeconds = session.selectedDurationSeconds,
            minimumSeconds = session.minimumSeconds,
            maximumSeconds = session.maximumSeconds,
            remainingMillis = session.remainingMillisWhenPaused,
            totalMillis = total,
            currentSide = side,
            completedSides = completed,
            perSide = session.perSide,
            soundEnabled = session.soundEnabled,
            vibrationEnabled = session.vibrationEnabled,
            preparationRemainingSeconds = session.preparationRemainingSeconds,
            transitionRemainingSeconds = session.transitionRemainingSeconds,
            message = "Resume timer?"
        )
        if (runState != TimerRunState.PAUSED) {
            advanceFromElapsed()
            if (_state.value.isActive) startTicker()
        }
    }

    fun pauseForBackup() {
        if (_state.value.isActive && _state.value.state != TimerRunState.PAUSED) {
            pause()
        }
    }

    fun clearAllPersistence() {
        stopInternal(clearPersistence = true, markCancelled = true)
        _state.value = ExerciseTimerState()
    }

    private fun resolveDuration(request: StartRequest): Int? {
        return when (request.trackingType) {
            "seconds" -> request.targetSeconds?.takeIf { it > 0 }
            "hold_range" -> {
                val min = request.minimumSeconds ?: return null
                val max = request.maximumSeconds ?: return null
                val selected = request.selectedDurationSeconds
                selected.takeIf { it in min..max }
            }
            else -> null
        }
    }

    private fun beginRunningSegment(base: ExerciseTimerState) {
        val total = base.selectedDurationSeconds * 1000L
        remainingWhenPaused = total
        expectedEndElapsed = clock.elapsedRealtime() + total
        warnedSeconds.clear()
        _state.value = base.copy(
            state = TimerRunState.RUNNING,
            remainingMillis = total,
            totalMillis = total,
            preparationRemainingSeconds = 0,
            transitionRemainingSeconds = 0,
            message = sideLabel(base.currentSide)
        )
        persistAsync()
        startTicker()
    }

    private fun enterSideTransition(current: ExerciseTimerState) {
        scope.launch {
            val settings = settingsProvider()
            val transition = settings.sideTransitionSeconds.coerceIn(1, 10)
            signalSideComplete(current)
            expectedEndElapsed = clock.elapsedRealtime() + transition * 1000L
            remainingWhenPaused = transition * 1000L
            _state.value = current.copy(
                state = TimerRunState.SIDE_TRANSITION,
                currentSide = ExerciseSide.RIGHT,
                remainingMillis = transition * 1000L,
                totalMillis = transition * 1000L,
                transitionRemainingSeconds = transition,
                preparationRemainingSeconds = 0,
                message = "Left side complete. Get ready for Right side"
            )
            persist()
            startTicker()
        }
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (isActive) {
                advanceFromElapsed()
                if (!_state.value.isActive) break
                delay(200L)
            }
        }
    }

    private fun advanceFromElapsed() {
        val current = _state.value
        when (current.state) {
            TimerRunState.PREPARING -> {
                // preparation uses remaining seconds decremented via wall of expected end
                if (expectedEndElapsed == 0L) {
                    expectedEndElapsed = clock.elapsedRealtime() + current.preparationRemainingSeconds * 1000L
                }
                val remaining = (expectedEndElapsed - clock.elapsedRealtime()).coerceAtLeast(0L)
                val seconds = ((remaining + 999L) / 1000L).toInt()
                if (seconds <= 0) {
                    beginRunningSegment(current)
                } else {
                    _state.update {
                        it.copy(
                            preparationRemainingSeconds = seconds,
                            remainingMillis = remaining,
                            message = if (seconds > 0) seconds.toString() else "Start"
                        )
                    }
                }
            }
            TimerRunState.RUNNING -> {
                val remaining = (expectedEndElapsed - clock.elapsedRealtime()).coerceAtLeast(0L)
                remainingWhenPaused = remaining
                val whole = ((remaining + 999L) / 1000L).toInt()
                maybeWarnFinalSeconds(current, whole)
                if (remaining <= 0L) {
                    onSegmentFinished(current)
                } else {
                    _state.update {
                        it.copy(
                            remainingMillis = remaining,
                            message = sideLabel(it.currentSide)
                        )
                    }
                    persistAsync()
                }
            }
            TimerRunState.SIDE_TRANSITION -> {
                val remaining = (expectedEndElapsed - clock.elapsedRealtime()).coerceAtLeast(0L)
                val seconds = ((remaining + 999L) / 1000L).toInt()
                if (remaining <= 0L) {
                    beginRunningSegment(
                        current.copy(
                            currentSide = ExerciseSide.RIGHT,
                            transitionRemainingSeconds = 0
                        )
                    )
                } else {
                    _state.update {
                        it.copy(
                            remainingMillis = remaining,
                            transitionRemainingSeconds = seconds,
                            message = "Get ready for Right side\n$seconds"
                        )
                    }
                }
            }
            else -> Unit
        }
    }

    private fun maybeWarnFinalSeconds(current: ExerciseTimerState, wholeSeconds: Int) {
        if (wholeSeconds in 1..3 && warnedSeconds.add(wholeSeconds)) {
            if (current.soundEnabled) signals.playFinalThreeSecondWarning()
            if (current.vibrationEnabled) signals.vibrateFinalThreeSecondWarning()
        }
    }

    private fun onSegmentFinished(current: ExerciseTimerState) {
        tickJob?.cancel()
        tickJob = null
        if (current.perSide) {
            when (current.currentSide) {
                ExerciseSide.LEFT -> {
                    if (!current.completedSides.contains(ExerciseSide.LEFT)) {
                        enterSideTransition(current.copy(completedSides = current.completedSides + ExerciseSide.LEFT))
                    }
                }
                ExerciseSide.RIGHT -> completeExercise(current.copy(completedSides = current.completedSides + ExerciseSide.RIGHT))
                ExerciseSide.NONE -> completeExercise(current)
            }
        } else {
            completeExercise(current)
        }
    }

    private fun completeExercise(current: ExerciseTimerState) {
        scope.launch {
            if (current.soundEnabled) signals.playExerciseComplete()
            if (current.vibrationEnabled) signals.vibrateExerciseComplete()
            val date = current.workoutDate
            if (date != null) {
                onExerciseCompleted(date, current.exerciseId, current.selectedDurationSeconds)
            }
            if (persistSessions) {
                settingsRepository.saveActiveSession(null)
            }
            _state.value = current.copy(
                state = TimerRunState.COMPLETED,
                remainingMillis = 0L,
                message = "${current.exerciseName} completed"
            )
        }
    }

    private fun signalSideComplete(current: ExerciseTimerState) {
        if (current.soundEnabled) signals.playSideComplete()
        if (current.vibrationEnabled) signals.vibrateSideComplete()
    }

    private fun stopInternal(clearPersistence: Boolean, markCancelled: Boolean) {
        tickJob?.cancel()
        tickJob = null
        expectedEndElapsed = 0L
        remainingWhenPaused = 0L
        warnedSeconds.clear()
        if (clearPersistence && persistSessions) {
            scope.launch { settingsRepository.saveActiveSession(null) }
        }
        if (markCancelled && _state.value.isActive) {
            _state.value = _state.value.copy(
                state = TimerRunState.CANCELLED,
                message = "Timer stopped",
                preparationRemainingSeconds = 0,
                transitionRemainingSeconds = 0
            )
        } else if (!_state.value.isActive) {
            // keep completed message until cleared
        } else {
            _state.value = ExerciseTimerState()
        }
    }

    private fun persistAsync() {
        scope.launch { persist() }
    }

    private suspend fun persist() {
        if (!persistSessions) return
        val current = _state.value
        if (!current.isActive || current.workoutDate == null) {
            settingsRepository.saveActiveSession(null)
            return
        }
        settingsRepository.saveActiveSession(
            PersistedTimerSession(
                exerciseId = current.exerciseId,
                exerciseName = current.exerciseName,
                workoutDate = current.workoutDate.toString(),
                trackingType = current.trackingType,
                runState = current.state.name,
                selectedDurationSeconds = current.selectedDurationSeconds,
                remainingMillisWhenPaused = remainingWhenPaused,
                expectedEndElapsedRealtime = expectedEndElapsed,
                currentSide = current.currentSide.name,
                leftCompleted = current.completedSides.contains(ExerciseSide.LEFT),
                rightCompleted = current.completedSides.contains(ExerciseSide.RIGHT),
                perSide = current.perSide,
                minimumSeconds = current.minimumSeconds,
                maximumSeconds = current.maximumSeconds,
                soundEnabled = current.soundEnabled,
                vibrationEnabled = current.vibrationEnabled,
                preparationRemainingSeconds = current.preparationRemainingSeconds,
                transitionRemainingSeconds = current.transitionRemainingSeconds,
                updatedAtEpochMillis = LocalDateTime.now().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            )
        )
    }

    private fun sideLabel(side: ExerciseSide): String? = when (side) {
        ExerciseSide.LEFT -> "Left side"
        ExerciseSide.RIGHT -> "Right side"
        ExerciseSide.NONE -> null
    }
}

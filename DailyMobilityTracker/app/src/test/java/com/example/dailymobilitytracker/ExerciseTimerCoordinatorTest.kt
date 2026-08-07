package com.example.dailymobilitytracker

import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.preferences.TimerSettingsRepository
import com.example.dailymobilitytracker.domain.DefaultWorkoutDatePolicy
import com.example.dailymobilitytracker.domain.timer.ExerciseSide
import com.example.dailymobilitytracker.domain.timer.ExerciseTimerCoordinator
import com.example.dailymobilitytracker.domain.timer.MonotonicClock
import com.example.dailymobilitytracker.domain.timer.NoOpTimerSignalController
import com.example.dailymobilitytracker.domain.timer.PreparationCountdownOption
import com.example.dailymobilitytracker.domain.timer.TimerRunState
import com.example.dailymobilitytracker.domain.timer.TimerSettings
import com.example.dailymobilitytracker.domain.timer.TimerSignalController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExerciseTimerCoordinatorTest {
    private val today = LocalDate.of(2026, 8, 6)
    private val zone = ZoneId.systemDefault()
    private val fakeClock = AtomicLong(1_000_000L)
    private val completions = AtomicInteger(0)

    private lateinit var coordinator: ExerciseTimerCoordinator
    private var settings = TimerSettings(
        preparationCountdown = PreparationCountdownOption.NONE,
        sideTransitionSeconds = 1
    )

    @Before
    fun setup() {
        val context = RuntimeEnvironment.getApplication()
        val settingsRepository = TimerSettingsRepository(context)
        val dateTimeProvider = DateTimeProvider(Clock.fixed(today.atStartOfDay(zone).toInstant(), zone))
        val policy = DefaultWorkoutDatePolicy(dateTimeProvider)
        val signals = object : TimerSignalController by NoOpTimerSignalController {}
        coordinator = ExerciseTimerCoordinator(
            scope = CoroutineScope(UnconfinedTestDispatcher()),
            settingsRepository = settingsRepository,
            workoutDatePolicy = policy,
            clock = object : MonotonicClock {
                override fun elapsedRealtime(): Long = fakeClock.get()
            },
            signals = signals,
            onExerciseCompleted = { _, _, _ ->
                completions.incrementAndGet()
                Result.Success(Unit)
            },
            settingsProvider = { settings },
            persistSessions = false
        )
    }

    @Test
    fun secondsTimerStartsCorrectly() {
        val outcome = coordinator.start(secondsRequest(30))
        assertTrue(outcome is ExerciseTimerCoordinator.StartOutcome.Started)
        assertEquals(TimerRunState.RUNNING, coordinator.state.value.state)
        assertEquals(30_000L, coordinator.state.value.totalMillis)
    }

    @Test
    fun holdRangeDefaultsToMaximumAndRejectsOutOfRange() {
        val ok = coordinator.start(holdRequest(selected = 20, min = 10, max = 20))
        assertTrue(ok is ExerciseTimerCoordinator.StartOutcome.Started)
        assertEquals(20, coordinator.state.value.selectedDurationSeconds)

        coordinator.stop()
        val bad = coordinator.start(holdRequest(selected = 25, min = 10, max = 20))
        assertTrue(bad is ExerciseTimerCoordinator.StartOutcome.Rejected)
    }

    @Test
    fun pauseAndResumePreserveRemainingTime() {
        coordinator.start(secondsRequest(10))
        fakeClock.addAndGet(4_000L)
        coordinator.onForeground()
        coordinator.pause()
        assertEquals(TimerRunState.PAUSED, coordinator.state.value.state)
        val remaining = coordinator.state.value.remainingMillis
        assertTrue(remaining in 5_500L..6_500L)
        fakeClock.addAndGet(20_000L)
        coordinator.resume()
        assertEquals(TimerRunState.RUNNING, coordinator.state.value.state)
        assertTrue(coordinator.state.value.remainingMillis in 5_500L..6_500L)
    }

    @Test
    fun stopDoesNotCompleteExercise() {
        coordinator.start(secondsRequest(5))
        coordinator.stop()
        assertEquals(0, completions.get())
        assertEquals(TimerRunState.CANCELLED, coordinator.state.value.state)
    }

    @Test
    fun singleSideCompletionMarksExerciseComplete() {
        coordinator.start(secondsRequest(2))
        fakeClock.addAndGet(2_500L)
        coordinator.onForeground()
        assertEquals(1, completions.get())
        assertEquals(TimerRunState.COMPLETED, coordinator.state.value.state)
    }

    @Test
    fun perSideDoesNotCompleteAfterFirstSide() {
        coordinator.start(secondsRequest(2, perSide = true))
        fakeClock.addAndGet(2_500L)
        coordinator.onForeground()
        assertEquals(0, completions.get())
        assertTrue(
            coordinator.state.value.state == TimerRunState.SIDE_TRANSITION ||
                coordinator.state.value.currentSide == ExerciseSide.RIGHT ||
                coordinator.state.value.completedSides.contains(ExerciseSide.LEFT)
        )
    }

    @Test
    fun nonTodayTimerStartIsRejected() {
        val yesterday = today.minusDays(1)
        val outcome = coordinator.start(secondsRequest(10).copy(workoutDate = yesterday))
        assertTrue(outcome is ExerciseTimerCoordinator.StartOutcome.Rejected)
        assertEquals(
            DefaultWorkoutDatePolicy.TIMER_REJECTED_MESSAGE,
            (outcome as ExerciseTimerCoordinator.StartOutcome.Rejected).message
        )
    }

    @Test
    fun futureTimerStartIsRejected() {
        val tomorrow = today.plusDays(1)
        val outcome = coordinator.start(secondsRequest(10).copy(workoutDate = tomorrow))
        assertTrue(outcome is ExerciseTimerCoordinator.StartOutcome.Rejected)
        assertEquals(
            DefaultWorkoutDatePolicy.TIMER_REJECTED_MESSAGE,
            (outcome as ExerciseTimerCoordinator.StartOutcome.Rejected).message
        )
    }

    @Test
    fun todayTimerAllowed() {
        val outcome = coordinator.start(secondsRequest(10))
        assertTrue(outcome is ExerciseTimerCoordinator.StartOutcome.Started)
    }

    @Test
    fun onlyOneActiveTimerAllowedWithoutForce() {
        coordinator.start(secondsRequest(30, id = "a", name = "A"))
        val second = coordinator.start(secondsRequest(30, id = "b", name = "B"))
        assertTrue(second is ExerciseTimerCoordinator.StartOutcome.RequiresConfirmation)
    }

    private fun secondsRequest(
        seconds: Int,
        perSide: Boolean = false,
        id: String = "wall-sit",
        name: String = "Wall Sit"
    ) = ExerciseTimerCoordinator.StartRequest(
        exerciseId = id,
        exerciseName = name,
        workoutDate = today,
        trackingType = "seconds",
        perSide = perSide,
        targetSeconds = seconds,
        minimumSeconds = null,
        maximumSeconds = null,
        selectedDurationSeconds = seconds
    )

    private fun holdRequest(selected: Int, min: Int, max: Int) =
        ExerciseTimerCoordinator.StartRequest(
            exerciseId = "child-pose",
            exerciseName = "Child's Pose",
            workoutDate = today,
            trackingType = "hold_range",
            perSide = false,
            targetSeconds = null,
            minimumSeconds = min,
            maximumSeconds = max,
            selectedDurationSeconds = selected
        )
}

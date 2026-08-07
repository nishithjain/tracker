package com.example.dailymobilitytracker

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.local.AppDatabase
import com.example.dailymobilitytracker.data.local.entity.ConfigurationSource
import com.example.dailymobilitytracker.data.local.entity.ExerciseCompletionEntity
import com.example.dailymobilitytracker.data.local.entity.ExerciseDefinitionEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutConfigurationEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutDayEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutSectionEntity
import com.example.dailymobilitytracker.data.repository.ExerciseDefinitionRepository
import com.example.dailymobilitytracker.data.repository.WorkoutRepository
import com.example.dailymobilitytracker.domain.DefaultWorkoutDatePolicy
import com.example.dailymobilitytracker.domain.WorkoutDateMode
import com.example.dailymobilitytracker.domain.model.WorkoutStatus
import com.example.dailymobilitytracker.domain.usecase.WorkoutUseCase
import com.example.dailymobilitytracker.testing.FakeWorkoutEditingSettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class WorkoutDatePolicyTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 8, 7)
    private val provider = DateTimeProvider(
        Clock.fixed(today.atStartOfDay(zone).toInstant(), zone)
    )
    private val policy = DefaultWorkoutDatePolicy(provider)

    @Test
    fun settingOff_onlyTodayEditable() {
        assertTrue(policy.canEdit(today, allowNonTodayEditing = false))
        assertFalse(policy.canEdit(today.minusDays(1), allowNonTodayEditing = false))
        assertFalse(policy.canEdit(LocalDate.of(2026, 7, 1), allowNonTodayEditing = false))
        assertFalse(policy.canEdit(today.plusDays(1), allowNonTodayEditing = false))
        assertFalse(policy.canEdit(LocalDate.of(2026, 12, 1), allowNonTodayEditing = false))
    }

    @Test
    fun settingOn_allDatesEditable() {
        assertTrue(policy.canEdit(today, allowNonTodayEditing = true))
        assertTrue(policy.canEdit(today.minusDays(1), allowNonTodayEditing = true))
        assertTrue(policy.canEdit(LocalDate.of(2026, 7, 1), allowNonTodayEditing = true))
        assertTrue(policy.canEdit(today.plusDays(1), allowNonTodayEditing = true))
        assertTrue(policy.canEdit(LocalDate.of(2026, 12, 1), allowNonTodayEditing = true))
    }

    @Test
    fun dateModeIndependentOfEditingPreference() {
        assertEquals(WorkoutDateMode.TODAY, policy.dateMode(today))
        assertEquals(WorkoutDateMode.PAST, policy.dateMode(today.minusDays(1)))
        assertEquals(WorkoutDateMode.FUTURE, policy.dateMode(today.plusDays(1)))
        assertTrue(policy.canEdit(today.minusDays(1), true))
        assertEquals(WorkoutDateMode.PAST, policy.dateMode(today.minusDays(1)))
    }

    @Test
    fun liveTimerRemainsTodayOnly() {
        assertTrue(policy.canRunLiveTimer(today))
        assertFalse(policy.canRunLiveTimer(today.minusDays(1)))
        assertFalse(policy.canRunLiveTimer(today.plusDays(1)))
    }

    @Test
    fun timezoneUsesSuppliedLocalZone() {
        assertEquals(zone, provider.zoneId())
        assertEquals(today, provider.today())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkoutDateEditabilityTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 8, 7)
    private lateinit var database: AppDatabase
    private lateinit var workoutUseCase: WorkoutUseCase
    private lateinit var workoutRepository: WorkoutRepository
    private lateinit var editingSettings: FakeWorkoutEditingSettingsRepository
    private lateinit var mutableClock: MutableClock
    private lateinit var dateTimeProvider: DateTimeProvider
    private lateinit var policy: DefaultWorkoutDatePolicy

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        mutableClock = MutableClock(today.atStartOfDay(zone).toInstant(), zone)
        dateTimeProvider = DateTimeProvider(mutableClock)
        policy = DefaultWorkoutDatePolicy(dateTimeProvider)
        editingSettings = FakeWorkoutEditingSettingsRepository(initiallyEnabled = false)
        val exerciseDefinitionRepository = ExerciseDefinitionRepository(database.exerciseDefinitionDao())
        workoutRepository = WorkoutRepository(
            database.workoutDayDao(),
            database.exerciseCompletionDao(),
            exerciseDefinitionRepository,
            policy,
            editingSettings
        )
        workoutUseCase = WorkoutUseCase(
            database,
            workoutRepository,
            exerciseDefinitionRepository,
            dateTimeProvider,
            policy,
            editingSettings
        )
        runBlocking { seed() }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun seed() {
        val now = LocalDateTime.now()
        database.workoutConfigurationDao().upsert(
            WorkoutConfigurationEntity(
                workoutId = "daily_mobility_routine",
                name = "Routine",
                description = "",
                schemaVersion = 1,
                configurationRevision = 1,
                source = ConfigurationSource.ASSET_DEFAULT,
                createdAt = now,
                updatedAt = now
            )
        )
        database.workoutSectionDao().upsert(
            WorkoutSectionEntity(
                sectionId = "mobility",
                workoutId = "daily_mobility_routine",
                name = "Mobility",
                description = "",
                displayOrder = 1,
                active = true,
                createdAt = now,
                updatedAt = now
            )
        )
        ExerciseDefinitionRepository(database.exerciseDefinitionDao()).insertDefinition(
            ExerciseDefinitionEntity(
                exerciseId = "cat_cow",
                workoutId = "daily_mobility_routine",
                sectionId = "mobility",
                sectionName = "Mobility",
                exerciseName = "Cat–Cow",
                trackingType = "reps",
                targetReps = 10,
                targetSeconds = null,
                minimumSeconds = null,
                maximumSeconds = null,
                perSide = false,
                customTargetText = null,
                exerciseOrder = 1,
                sectionOrder = 1,
                instructions = "Do it",
                active = true,
                configurationVersion = 1,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    @Test
    fun defaultSettingIsOff() = runBlocking {
        assertFalse(editingSettings.getAllowNonTodayEditing())
    }

    @Test
    fun settingOff_todayEditableOthersRejected() = runBlocking {
        assertTrue(workoutUseCase.toggleExercise(today, "cat_cow") is Result.Success)
        val yesterday = today.minusDays(1)
        val tomorrow = today.plusDays(1)
        assertTrue(workoutUseCase.toggleExercise(yesterday, "cat_cow") is Result.Error)
        assertTrue(workoutUseCase.toggleExercise(tomorrow, "cat_cow") is Result.Error)
        assertTrue(workoutUseCase.saveNotes(yesterday, "nope") is Result.Error)
        assertTrue(workoutUseCase.saveNotes(tomorrow, "nope") is Result.Error)
        assertTrue(workoutUseCase.markAllComplete(yesterday) is Result.Error)
        assertTrue(workoutUseCase.resetDay(tomorrow, false) is Result.Error)
        assertNull(database.workoutDayDao().getDay(yesterday))
        assertNull(database.workoutDayDao().getDay(tomorrow))
    }

    @Test
    fun settingOn_pastAndFutureEditable() = runBlocking {
        editingSettings.setAllowNonTodayEditing(true)
        val yesterday = today.minusDays(1)
        val tomorrow = today.plusDays(1)
        assertTrue(workoutUseCase.toggleExercise(yesterday, "cat_cow") is Result.Success)
        assertTrue(workoutUseCase.toggleExercise(tomorrow, "cat_cow") is Result.Success)
        assertTrue(workoutUseCase.saveNotes(yesterday, "past note") is Result.Success)
        assertTrue(workoutUseCase.saveNotes(tomorrow, "future note") is Result.Success)
        assertTrue(workoutUseCase.markAllComplete(yesterday) is Result.Success)
        assertTrue(workoutUseCase.markAllComplete(tomorrow) is Result.Success)
        assertTrue(workoutUseCase.resetDay(yesterday, false) is Result.Success)
        assertTrue(workoutUseCase.resetDay(tomorrow, false) is Result.Success)
        assertNotNull(database.workoutDayDao().getDay(yesterday))
        assertNotNull(database.workoutDayDao().getDay(tomorrow))
        assertEquals(yesterday, database.workoutDayDao().getDay(yesterday)!!.workoutDate)
        assertEquals(tomorrow, database.workoutDayDao().getDay(tomorrow)!!.workoutDate)
    }

    @Test
    fun viewingNeverCreatesRows_regardlessOfSetting() = runBlocking {
        val past = today.minusDays(2)
        val future = today.plusDays(2)
        workoutUseCase.loadDashboard(past, "Tester")
        workoutUseCase.loadDashboard(future, "Tester")
        assertNull(database.workoutDayDao().getDay(past))
        assertNull(database.workoutDayDao().getDay(future))

        editingSettings.setAllowNonTodayEditing(true)
        workoutUseCase.loadDashboard(past, "Tester")
        workoutUseCase.loadDashboard(future, "Tester")
        assertNull(database.workoutDayDao().getDay(past))
        assertNull(database.workoutDayDao().getDay(future))
        assertTrue(database.exerciseCompletionDao().getAllCompletions().isEmpty())
    }

    @Test
    fun observeDashboardReflectsPreferenceChange() = runBlocking {
        val yesterday = today.minusDays(1)
        val before = workoutUseCase.observeDashboard(yesterday, "Tester").first()
        assertFalse(before.isEditable)
        assertEquals(WorkoutDateMode.PAST, before.dateMode)

        editingSettings.setAllowNonTodayEditing(true)
        val after = workoutUseCase.observeDashboard(yesterday, "Tester").first()
        assertTrue(after.isEditable)
        assertTrue(after.allowNonTodayEditing)
        assertEquals(WorkoutDateMode.PAST, after.dateMode)
        assertFalse(after.canRunLiveTimer)

        editingSettings.setAllowNonTodayEditing(false)
        val locked = workoutUseCase.observeDashboard(yesterday, "Tester").first()
        assertFalse(locked.isEditable)
    }

    @Test
    fun historicalSnapshotsPreservedWhenEditingEnabled() = runBlocking {
        editingSettings.setAllowNonTodayEditing(true)
        val past = today.minusDays(3)
        val now = dateTimeProvider.now()
        val dayId = database.workoutDayDao().insertDay(
            WorkoutDayEntity(
                workoutDate = past,
                status = WorkoutStatus.IN_PROGRESS,
                notes = "legacy",
                startedAt = now,
                completedAt = null,
                createdAt = now,
                updatedAt = now
            )
        )
        // Bypass repository gate for seed by writing via DAO above, then enable edits via use case.
        database.exerciseCompletionDao().insertCompletion(
            ExerciseCompletionEntity(
                workoutDayId = dayId,
                exerciseId = "cat_cow",
                exerciseNameSnapshot = "Legacy Cat",
                sectionIdSnapshot = "mobility",
                sectionNameSnapshot = "Mobility",
                trackingTypeSnapshot = "reps",
                targetTextSnapshot = "10 reps",
                perSideSnapshot = false,
                sectionOrderSnapshot = 1,
                exerciseOrderSnapshot = 1,
                completed = false,
                completedAt = null,
                actualReps = null,
                actualSeconds = null,
                createdAt = now,
                updatedAt = now
            )
        )
        assertTrue(workoutUseCase.toggleExercise(past, "cat_cow") is Result.Success)
        val completion = database.exerciseCompletionDao().getCompletionsForDay(dayId).first()
        assertTrue(completion.completed)
        assertEquals("Legacy Cat", completion.exerciseNameSnapshot)
        val dashboard = workoutUseCase.loadDashboard(past, "Tester")
        assertEquals("Legacy Cat", dashboard.sections.first().exercises.first().name)
    }

    @Test
    fun settingOff_legacyFutureRemainsReadOnly() = runBlocking {
        val future = today.plusDays(3)
        val now = LocalDateTime.now()
        val dayId = database.workoutDayDao().insertDay(
            WorkoutDayEntity(
                workoutDate = future,
                status = WorkoutStatus.IN_PROGRESS,
                notes = "legacy",
                startedAt = now,
                completedAt = null,
                createdAt = now,
                updatedAt = now
            )
        )
        database.exerciseCompletionDao().insertCompletion(
            ExerciseCompletionEntity(
                workoutDayId = dayId,
                exerciseId = "cat_cow",
                exerciseNameSnapshot = "Legacy Cat",
                sectionIdSnapshot = "mobility",
                sectionNameSnapshot = "Mobility",
                trackingTypeSnapshot = "reps",
                targetTextSnapshot = "10 reps",
                perSideSnapshot = false,
                sectionOrderSnapshot = 1,
                exerciseOrderSnapshot = 1,
                completed = true,
                completedAt = now,
                actualReps = 10,
                actualSeconds = null,
                createdAt = now,
                updatedAt = now
            )
        )
        assertTrue(workoutUseCase.toggleExercise(future, "cat_cow") is Result.Error)
        val day = database.workoutDayDao().getDay(future)!!
        assertEquals("legacy", day.notes)
        val dashboard = workoutUseCase.loadDashboard(future, "Tester")
        assertFalse(dashboard.isEditable)
    }

    @Test
    fun repositoryRejectsPastInsertWhenSettingOff() = runBlocking {
        val past = today.minusDays(1)
        val now = LocalDateTime.now()
        try {
            workoutRepository.insertWorkoutDay(
                WorkoutDayEntity(
                    workoutDate = past,
                    status = WorkoutStatus.NOT_STARTED,
                    notes = "",
                    startedAt = null,
                    completedAt = null,
                    createdAt = now,
                    updatedAt = now
                )
            )
            assertTrue("Expected repository rejection", false)
        } catch (ex: IllegalStateException) {
            assertEquals(DefaultWorkoutDatePolicy.WRITE_REJECTED_MESSAGE, ex.message)
        }
        assertNull(database.workoutDayDao().getDay(past))
    }

    @Test
    fun repositoryAllowsPastInsertWhenSettingOn() = runBlocking {
        editingSettings.setAllowNonTodayEditing(true)
        val past = today.minusDays(1)
        val now = dateTimeProvider.now()
        val id = workoutRepository.insertWorkoutDay(
            WorkoutDayEntity(
                workoutDate = past,
                status = WorkoutStatus.NOT_STARTED,
                notes = "",
                startedAt = null,
                completedAt = null,
                createdAt = now,
                updatedAt = now
            )
        )
        assertTrue(id > 0)
        assertEquals(past, database.workoutDayDao().getDay(past)!!.workoutDate)
    }

    @Test
    fun backdatedEditUsesActualUpdatedAt() = runBlocking {
        editingSettings.setAllowNonTodayEditing(true)
        val yesterday = today.minusDays(1)
        val beforeWrite = dateTimeProvider.now()
        assertTrue(workoutUseCase.toggleExercise(yesterday, "cat_cow") is Result.Success)
        val day = database.workoutDayDao().getDay(yesterday)!!
        assertEquals(yesterday, day.workoutDate)
        assertFalse(day.updatedAt.isBefore(beforeWrite))
        val completion = database.exerciseCompletionDao().getCompletionsForDay(day.id).first()
        assertNotNull(completion.completedAt)
        assertFalse(completion.completedAt!!.toLocalDate().isBefore(today))
    }

    @Test
    fun timerCompletionRejectedForNonTodayEvenWhenEditingOn() = runBlocking {
        editingSettings.setAllowNonTodayEditing(true)
        val yesterday = today.minusDays(1)
        val result = workoutUseCase.completeExerciseWithTimer(yesterday, "cat_cow", 30)
        assertTrue(result is Result.Error)
        assertEquals(
            DefaultWorkoutDatePolicy.TIMER_REJECTED_MESSAGE,
            (result as Result.Error).message
        )
    }

    @Test
    fun midnightMakesPreviousTodayReadOnlyWhenSettingOff() = runBlocking {
        assertTrue(workoutUseCase.toggleExercise(today, "cat_cow") is Result.Success)
        val nextDay = today.plusDays(1)
        mutableClock.advanceTo(nextDay.atStartOfDay(zone).toInstant())
        assertFalse(policy.canEdit(today, allowNonTodayEditing = false))
        assertTrue(policy.canEdit(nextDay, allowNonTodayEditing = false))
        assertTrue(workoutUseCase.toggleExercise(today, "cat_cow") is Result.Error)
        assertTrue(workoutUseCase.toggleExercise(nextDay, "cat_cow") is Result.Success)
    }
}

/** Mutable clock for midnight transition tests. */
class MutableClock(
    private var instant: java.time.Instant,
    private val zone: ZoneId
) : Clock() {
    override fun getZone(): ZoneId = zone
    override fun withZone(zone: ZoneId): Clock = MutableClock(instant, zone)
    override fun instant(): java.time.Instant = instant
    fun advanceTo(newInstant: java.time.Instant) {
        instant = newInstant
    }
}

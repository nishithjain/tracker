package com.example.dailymobilitytracker

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.local.AppDatabase
import com.example.dailymobilitytracker.data.local.entity.ConfigurationSource
import com.example.dailymobilitytracker.data.local.entity.ExerciseDefinitionEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutConfigurationEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutSectionEntity
import com.example.dailymobilitytracker.data.repository.ExerciseDefinitionRepository
import com.example.dailymobilitytracker.data.repository.ProfileRepository
import com.example.dailymobilitytracker.data.repository.WorkoutRepository
import com.example.dailymobilitytracker.domain.DefaultWorkoutDatePolicy
import com.example.dailymobilitytracker.domain.model.WorkoutStatus
import com.example.dailymobilitytracker.domain.usecase.ProfileUseCase
import com.example.dailymobilitytracker.domain.usecase.WorkoutUseCase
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomDatabaseTest {
    private val fixedToday: LocalDate = LocalDate.of(2026, 8, 6)
    private lateinit var database: AppDatabase
    private lateinit var profileUseCase: ProfileUseCase
    private lateinit var workoutUseCase: WorkoutUseCase
    private lateinit var exerciseDefinitionRepository: ExerciseDefinitionRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val zone = ZoneId.systemDefault()
        val clock = Clock.fixed(fixedToday.atStartOfDay(zone).toInstant(), zone)
        val dateTimeProvider = DateTimeProvider(clock)
        val workoutDatePolicy = DefaultWorkoutDatePolicy(dateTimeProvider)
        val editingSettings = com.example.dailymobilitytracker.testing.FakeWorkoutEditingSettingsRepository()
        val profileRepository = ProfileRepository(database.profileDao())
        exerciseDefinitionRepository = ExerciseDefinitionRepository(database.exerciseDefinitionDao())
        val workoutRepository = WorkoutRepository(
            database.workoutDayDao(),
            database.exerciseCompletionDao(),
            exerciseDefinitionRepository,
            workoutDatePolicy,
            editingSettings
        )
        val photoStorage = com.example.dailymobilitytracker.data.profile.ProfilePhotoStorage(context)
        profileUseCase = ProfileUseCase(profileRepository, dateTimeProvider, photoStorage)
        workoutUseCase = WorkoutUseCase(
            database,
            workoutRepository,
            exerciseDefinitionRepository,
            dateTimeProvider,
            workoutDatePolicy,
            editingSettings
        )
        runBlocking { seedDefinitions() }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun seedDefinitions() {
        val now = LocalDateTime.now()
        val workoutId = "daily_mobility_routine"
        database.workoutConfigurationDao().upsert(
            WorkoutConfigurationEntity(
                workoutId = workoutId,
                name = "Daily Mobility Routine",
                description = "Test",
                schemaVersion = 1,
                configurationRevision = 1,
                source = ConfigurationSource.ASSET_DEFAULT,
                createdAt = now,
                updatedAt = now
            )
        )
        listOf(
            WorkoutSectionEntity(
                sectionId = "mobility",
                workoutId = workoutId,
                name = "Mobility",
                description = "",
                displayOrder = 1,
                active = true,
                createdAt = now,
                updatedAt = now
            ),
            WorkoutSectionEntity(
                sectionId = "activation",
                workoutId = workoutId,
                name = "Activation",
                description = "",
                displayOrder = 2,
                active = true,
                createdAt = now,
                updatedAt = now
            )
        ).forEach { database.workoutSectionDao().upsert(it) }

        listOf(
            ExerciseDefinitionEntity(
                exerciseId = "cat_cow",
                workoutId = workoutId,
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
            ),
            ExerciseDefinitionEntity(
                exerciseId = "wall_sit",
                workoutId = workoutId,
                sectionId = "activation",
                sectionName = "Activation",
                exerciseName = "Wall Sit",
                trackingType = "seconds",
                targetReps = null,
                targetSeconds = 30,
                minimumSeconds = null,
                maximumSeconds = null,
                perSide = false,
                customTargetText = null,
                exerciseOrder = 1,
                sectionOrder = 2,
                instructions = "Hold",
                active = true,
                configurationVersion = 1,
                createdAt = now,
                updatedAt = now
            )
        ).forEach { exerciseDefinitionRepository.insertDefinition(it) }
    }

    @Test
    fun profileCreateAndUpdate() = runBlocking {
        val created = profileUseCase.completeSetup("Deepak")
        assertTrue(created is Result.Success)
        val updated = profileUseCase.updateName("Deepak K V")
        assertTrue(updated is Result.Success)
        assertEquals("Deepak K V", (updated as Result.Success).data.personName)
    }

    @Test
    fun uniqueWorkoutDateAndToggle() = runBlocking {
        val date = fixedToday
        assertTrue(workoutUseCase.toggleExercise(date, "cat_cow") is Result.Success)
        val day = database.workoutDayDao().getDay(date)
        assertNotNull(day)
        assertEquals(WorkoutStatus.IN_PROGRESS, day!!.status)
        assertNotNull(day.startedAt)
        assertNull(day.completedAt)

        assertTrue(workoutUseCase.toggleExercise(date, "wall_sit") is Result.Success)
        val completed = database.workoutDayDao().getDay(date)
        assertEquals(WorkoutStatus.COMPLETED, completed!!.status)
        assertNotNull(completed.completedAt)

        assertTrue(workoutUseCase.toggleExercise(date, "wall_sit") is Result.Success)
        val unfinished = database.workoutDayDao().getDay(date)
        assertEquals(WorkoutStatus.IN_PROGRESS, unfinished!!.status)
        assertNull(unfinished.completedAt)
    }

    @Test
    fun markAllCompleteAndResetPreservesNotes() = runBlocking {
        val date = fixedToday
        assertTrue(workoutUseCase.saveNotes(date, "Felt good") is Result.Success)
        assertTrue(workoutUseCase.markAllComplete(date) is Result.Success)
        val completed = database.workoutDayDao().getDay(date)
        assertEquals(WorkoutStatus.COMPLETED, completed!!.status)
        assertEquals("Felt good", completed.notes)

        assertTrue(workoutUseCase.resetDay(date, clearNotes = false) is Result.Success)
        val reset = database.workoutDayDao().getDay(date)
        assertEquals(WorkoutStatus.NOT_STARTED, reset!!.status)
        assertEquals("Felt good", reset.notes)
        assertNull(reset.startedAt)
        assertNull(reset.completedAt)
        val completions = database.exerciseCompletionDao().getCompletionsForDay(reset.id)
        assertTrue(completions.all { !it.completed })
    }

    @Test
    fun inactiveExerciseDoesNotBlockCompletion() = runBlocking {
        val now = LocalDateTime.now()
        exerciseDefinitionRepository.insertDefinition(
            ExerciseDefinitionEntity(
                exerciseId = "inactive_one",
                workoutId = "daily_mobility_routine",
                sectionId = "mobility",
                sectionName = "Mobility",
                exerciseName = "Old",
                trackingType = "reps",
                targetReps = 5,
                targetSeconds = null,
                minimumSeconds = null,
                maximumSeconds = null,
                perSide = false,
                customTargetText = null,
                exerciseOrder = 9,
                sectionOrder = 1,
                instructions = "old",
                active = false,
                configurationVersion = 1,
                createdAt = now,
                updatedAt = now
            )
        )
        val date = fixedToday
        assertTrue(workoutUseCase.markAllComplete(date) is Result.Success)
        val day = database.workoutDayDao().getDay(date)
        assertEquals(WorkoutStatus.COMPLETED, day!!.status)
        assertFalse(
            database.exerciseCompletionDao().getCompletionsForDay(day.id)
                .any { it.exerciseId == "inactive_one" && it.completed }
        )
    }
}

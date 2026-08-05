package com.example.dailymobilitytracker

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.config.WorkoutConfig
import com.example.dailymobilitytracker.data.config.WorkoutConfigJson
import com.example.dailymobilitytracker.data.config.WorkoutConfigLoader
import com.example.dailymobilitytracker.data.config.WorkoutConfigValidator
import com.example.dailymobilitytracker.data.config.WorkoutExercise
import com.example.dailymobilitytracker.data.config.WorkoutInfo
import com.example.dailymobilitytracker.data.config.WorkoutSection
import com.example.dailymobilitytracker.data.local.AppDatabase
import com.example.dailymobilitytracker.data.local.MIGRATION_1_2
import com.example.dailymobilitytracker.data.local.entity.ConfigurationSource
import com.example.dailymobilitytracker.data.local.entity.ExerciseCompletionEntity
import com.example.dailymobilitytracker.data.local.entity.ExerciseDefinitionEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutConfigurationEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutDayEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutSectionEntity
import com.example.dailymobilitytracker.data.repository.ConfigurationRepository
import com.example.dailymobilitytracker.data.repository.ExerciseDefinitionRepository
import com.example.dailymobilitytracker.domain.ExerciseInput
import com.example.dailymobilitytracker.domain.SectionInput
import com.example.dailymobilitytracker.domain.WorkoutDetailsInput
import com.example.dailymobilitytracker.domain.model.WorkoutStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConfigurationEditorRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: ConfigurationRepository
    private lateinit var exerciseDefinitionRepository: ExerciseDefinitionRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        exerciseDefinitionRepository = ExerciseDefinitionRepository(database.exerciseDefinitionDao())
        repository = ConfigurationRepository(
            database = database,
            configurationDao = database.workoutConfigurationDao(),
            sectionDao = database.workoutSectionDao(),
            exerciseDefinitionRepository = exerciseDefinitionRepository,
            configLoader = WorkoutConfigLoader(context.assets),
            configValidator = WorkoutConfigValidator(),
            dateTimeProvider = DateTimeProvider()
        )
        runBlocking { seedBaseConfig() }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun seedBaseConfig() {
        val now = LocalDateTime.now()
        val workoutId = "daily_mobility_routine"
        database.workoutConfigurationDao().upsert(
            WorkoutConfigurationEntity(
                workoutId = workoutId,
                name = "Daily Mobility Routine",
                description = "Base",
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
                workoutId = workoutId,
                name = "Mobility",
                description = "",
                displayOrder = 1,
                active = true,
                createdAt = now,
                updatedAt = now
            )
        )
        exerciseDefinitionRepository.insertDefinition(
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
            )
        )
    }

    @Test
    fun addUpdateReorderAndDeactivateSectionAndExercise() = runBlocking {
        assertTrue(repository.addSection(SectionInput("Activation", "desc")) is Result.Success)
        val sections = database.workoutSectionDao().getAllSections().sortedBy { it.displayOrder }
        assertEquals(2, sections.size)

        val activationId = sections.first { it.name == "Activation" }.sectionId
        assertTrue(
            repository.addExercise(
                ExerciseInput(
                    name = "Wall Sit",
                    sectionId = activationId,
                    trackingType = "seconds",
                    targetSeconds = 30
                )
            ) is Result.Success
        )

        val ordered = listOf(activationId, "mobility")
        assertTrue(repository.reorderSections(ordered) is Result.Success)
        assertEquals(
            listOf(activationId, "mobility"),
            database.workoutSectionDao().getAllSections().sortedBy { it.displayOrder }.map { it.sectionId }
        )

        val wallSit = exerciseDefinitionRepository.getAllDefinitions().first { it.exerciseName == "Wall Sit" }
        assertTrue(
            repository.updateExercise(
                wallSit.exerciseId,
                ExerciseInput(
                    name = "Wall Sit Updated",
                    sectionId = activationId,
                    trackingType = "seconds",
                    targetSeconds = 45,
                    active = true
                )
            ) is Result.Success
        )
        assertEquals(
            "Wall Sit Updated",
            exerciseDefinitionRepository.getDefinition(wallSit.exerciseId)!!.exerciseName
        )

        assertTrue(repository.deactivateExercise(wallSit.exerciseId) is Result.Success)
        assertFalse(exerciseDefinitionRepository.getDefinition(wallSit.exerciseId)!!.active)

        assertTrue(repository.deactivateSection(activationId) is Result.Success)
        assertFalse(database.workoutSectionDao().getSection(activationId)!!.active)
    }

    @Test
    fun duplicateAndMoveExercise() = runBlocking {
        val duplicated = repository.duplicateExercise("cat_cow")
        assertTrue(duplicated is Result.Success)
        val newId = (duplicated as Result.Success).data
        assertTrue(newId != "cat_cow")

        assertTrue(repository.addSection(SectionInput("Cool-down", "")) is Result.Success)
        val coolDown = database.workoutSectionDao().getAllSections().first { it.name == "Cool-down" }
        assertTrue(repository.moveExercise(newId, coolDown.sectionId) is Result.Success)
        assertEquals(coolDown.sectionId, exerciseDefinitionRepository.getDefinition(newId)!!.sectionId)
    }

    @Test
    fun exportImportRoundTripAndHistoryPreserved() = runBlocking {
        val now = LocalDateTime.now()
        val dayId = database.workoutDayDao().insertDay(
            WorkoutDayEntity(
                workoutDate = LocalDate.of(2026, 8, 1),
                status = WorkoutStatus.COMPLETED,
                notes = "kept",
                startedAt = now,
                completedAt = now,
                createdAt = now,
                updatedAt = now
            )
        )
        database.exerciseCompletionDao().insertCompletion(
            ExerciseCompletionEntity(
                workoutDayId = dayId,
                exerciseId = "cat_cow",
                exerciseNameSnapshot = "Old Cat Name",
                sectionIdSnapshot = "mobility",
                sectionNameSnapshot = "Old Section",
                trackingTypeSnapshot = "reps",
                targetTextSnapshot = "10 reps",
                perSideSnapshot = false,
                sectionOrderSnapshot = 1,
                exerciseOrderSnapshot = 1,
                completed = true,
                completedAt = now,
                actualReps = null,
                actualSeconds = null,
                createdAt = now,
                updatedAt = now
            )
        )

        assertTrue(
            repository.updateWorkoutDetails(WorkoutDetailsInput("Custom Routine", "Edited"))
                is Result.Success
        )
        val exported = repository.exportJson(includeInactive = false)
        assertTrue(exported is Result.Success)
        val payload = (exported as Result.Success).data
        assertTrue(payload.bytes.isNotEmpty())
        val text = payload.bytes.toString(Charsets.UTF_8)
        assertTrue(text.contains("Custom Routine"))

        val importConfig = WorkoutConfig(
            schemaVersion = 1,
            workout = WorkoutInfo("daily_mobility_routine", "Imported Routine", "from json"),
            sections = listOf(
                WorkoutSection(
                    id = "mobility",
                    name = "Mobility",
                    description = "",
                    order = 1,
                    active = true,
                    exercises = listOf(
                        WorkoutExercise(
                            id = "cat_cow",
                            name = "Cat–Cow Imported",
                            order = 1,
                            trackingType = "reps",
                            targetReps = 12,
                            perSide = false,
                            instructions = "updated",
                            active = true
                        ),
                        WorkoutExercise(
                            id = "new_move",
                            name = "New Move",
                            order = 2,
                            trackingType = "check_only",
                            perSide = false,
                            instructions = "done",
                            active = true
                        )
                    )
                )
            )
        )
        val preview = repository.prepareImport(WorkoutConfigJson.encode(importConfig))
        assertTrue(preview is Result.Success)
        assertEquals(1, (preview as Result.Success).data.second.addedExercises)

        assertTrue(repository.applyImport(importConfig) is Result.Success)
        assertEquals(
            "Cat–Cow Imported",
            exerciseDefinitionRepository.getDefinition("cat_cow")!!.exerciseName
        )
        assertNotNull(exerciseDefinitionRepository.getDefinition("new_move"))
        assertEquals(ConfigurationSource.IMPORTED, database.workoutConfigurationDao().getConfiguration()!!.source)

        val history = database.exerciseCompletionDao().getCompletionsForDay(dayId).first()
        assertEquals("Old Cat Name", history.exerciseNameSnapshot)
        assertEquals("Old Section", history.sectionNameSnapshot)
        assertEquals("10 reps", history.targetTextSnapshot)
        assertEquals("kept", database.workoutDayDao().getDay(LocalDate.of(2026, 8, 1))!!.notes)
    }

    @Test
    fun oversizedAndMalformedImportRejected() = runBlocking {
        assertTrue(repository.prepareImport("") is Result.Error)
        assertTrue(repository.prepareImport("{not-json") is Result.Error)
        val huge = "x".repeat(1_100_000)
        assertTrue(repository.prepareImport(huge) is Result.Error)
    }

    @Test
    fun ensureInitializedDoesNotOverwriteUserEdits() = runBlocking {
        assertTrue(
            repository.updateWorkoutDetails(WorkoutDetailsInput("User Edited", "keep me"))
                is Result.Success
        )
        val before = database.workoutConfigurationDao().getConfiguration()!!
        assertTrue(repository.ensureInitialized() is Result.Success)
        val after = database.workoutConfigurationDao().getConfiguration()!!
        assertEquals("User Edited", after.name)
        assertEquals(before.configurationRevision, after.configurationRevision)
        assertEquals(ConfigurationSource.USER_EDITED, after.source)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration1To2Test {
    @Test
    fun migratesFromVersion1To2() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val configuration = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name("migration-manual.db")
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS exercise_definitions (
                            exerciseId TEXT NOT NULL PRIMARY KEY,
                            sectionId TEXT NOT NULL,
                            sectionName TEXT NOT NULL,
                            exerciseName TEXT NOT NULL,
                            trackingType TEXT NOT NULL,
                            targetReps INTEGER,
                            targetSeconds INTEGER,
                            minimumSeconds INTEGER,
                            maximumSeconds INTEGER,
                            perSide INTEGER NOT NULL,
                            exerciseOrder INTEGER NOT NULL,
                            sectionOrder INTEGER NOT NULL,
                            instructions TEXT NOT NULL,
                            active INTEGER NOT NULL,
                            configurationVersion INTEGER NOT NULL,
                            createdAt TEXT NOT NULL,
                            updatedAt TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO exercise_definitions(
                            exerciseId, sectionId, sectionName, exerciseName, trackingType,
                            targetReps, targetSeconds, minimumSeconds, maximumSeconds, perSide,
                            exerciseOrder, sectionOrder, instructions, active, configurationVersion,
                            createdAt, updatedAt
                        ) VALUES (
                            'cat_cow', 'mobility', 'Mobility', 'Cat–Cow', 'reps',
                            10, NULL, NULL, NULL, 0,
                            1, 1, 'Do it', 1, 1,
                            '2026-08-01T00:00:00', '2026-08-01T00:00:00'
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(configuration)
        helper.writableDatabase.close()

        val upgraded = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name("migration-manual.db")
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        if (oldVersion == 1 && newVersion == 2) {
                            MIGRATION_1_2.migrate(db)
                        }
                    }
                })
                .build()
        )

        upgraded.writableDatabase.use { db ->
            db.query("SELECT workoutId, customTargetText FROM exercise_definitions WHERE exerciseId='cat_cow'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("daily_mobility_routine", cursor.getString(0))
                assertTrue(cursor.isNull(1))
            }
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='workout_configuration'").use { cursor ->
                assertTrue(cursor.moveToFirst())
            }
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='workout_sections'").use { cursor ->
                assertTrue(cursor.moveToFirst())
            }
        }
        context.deleteDatabase("migration-manual.db")
    }
}

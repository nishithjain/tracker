package com.example.dailymobilitytracker.core

import android.content.Context
import android.os.Build
import androidx.room.Room
import com.example.dailymobilitytracker.data.backup.BackupCoordinator
import com.example.dailymobilitytracker.data.backup.RestoreCoordinator
import com.example.dailymobilitytracker.data.config.WorkoutConfigLoader
import com.example.dailymobilitytracker.data.config.WorkoutConfigValidator
import com.example.dailymobilitytracker.data.export.CsvExportService
import com.example.dailymobilitytracker.data.local.AppDatabase
import com.example.dailymobilitytracker.data.local.MIGRATION_1_2
import com.example.dailymobilitytracker.data.local.MIGRATION_2_3
import com.example.dailymobilitytracker.data.preferences.TimerSettingsRepository
import com.example.dailymobilitytracker.data.profile.ProfilePhotoStorage
import com.example.dailymobilitytracker.data.repository.ConfigurationRepository
import com.example.dailymobilitytracker.data.repository.ExerciseDefinitionRepository
import com.example.dailymobilitytracker.data.repository.ProfileRepository
import com.example.dailymobilitytracker.data.repository.WorkoutRepository
import com.example.dailymobilitytracker.data.timer.AndroidTimerSignalController
import com.example.dailymobilitytracker.domain.DefaultWorkoutDatePolicy
import com.example.dailymobilitytracker.domain.timer.ExerciseTimerCoordinator
import com.example.dailymobilitytracker.domain.usecase.ConfigurationSyncUseCase
import com.example.dailymobilitytracker.domain.usecase.ExportUseCase
import com.example.dailymobilitytracker.domain.usecase.HistoryUseCase
import com.example.dailymobilitytracker.domain.usecase.ProfileUseCase
import com.example.dailymobilitytracker.domain.usecase.StatisticsUseCase
import com.example.dailymobilitytracker.domain.usecase.WorkoutUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val databaseName = "daily_mobility_tracker.db"
    private val maintenanceMutex = Mutex()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var database: AppDatabase = buildDatabase()

    val dateTimeProvider = DateTimeProvider()
    val workoutDatePolicy = DefaultWorkoutDatePolicy(dateTimeProvider)
    private val configLoader = WorkoutConfigLoader(appContext.assets)
    private val configValidator = WorkoutConfigValidator()
    val profilePhotoStorage = ProfilePhotoStorage(appContext)
    val timerSettingsRepository = TimerSettingsRepository(appContext)
    private val timerSignals = AndroidTimerSignalController(appContext)

    private lateinit var profileRepository: ProfileRepository
    private lateinit var exerciseDefinitionRepository: ExerciseDefinitionRepository
    private lateinit var workoutRepository: WorkoutRepository
    private lateinit var configurationRepository: ConfigurationRepository
    private lateinit var exportService: CsvExportService

    lateinit var profileUseCase: ProfileUseCase
        private set
    lateinit var workoutUseCase: WorkoutUseCase
        private set
    lateinit var statisticsUseCase: StatisticsUseCase
        private set
    lateinit var historyUseCase: HistoryUseCase
        private set
    lateinit var exportUseCase: ExportUseCase
        private set
    lateinit var configurationSyncUseCase: ConfigurationSyncUseCase
        private set
    lateinit var timerCoordinator: ExerciseTimerCoordinator
        private set
    lateinit var backupCoordinator: BackupCoordinator
        private set
    lateinit var restoreCoordinator: RestoreCoordinator
        private set

    val appVersionName: String = try {
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName ?: "1.0"
    } catch (_: Exception) {
        "1.0"
    }

    val appVersionCode: Int = try {
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            info.versionCode
        }
    } catch (_: Exception) {
        1
    }

    val databaseVersion: Int = 3

    init {
        wireGraph()
    }

    fun currentDatabase(): AppDatabase = database

    suspend fun closeDatabase() = withContext(Dispatchers.IO) {
        maintenanceMutex.withLock {
            if (database.isOpen) {
                database.close()
            }
        }
    }

    suspend fun reopenDatabase() = withContext(Dispatchers.IO) {
        maintenanceMutex.withLock {
            if (!database.isOpen) {
                database = buildDatabase()
            }
            wireGraph()
        }
    }

    fun release() {
        runCatching { timerSignals.release() }
        runCatching { if (database.isOpen) database.close() }
    }

    private fun buildDatabase(): AppDatabase =
        Room.databaseBuilder(
            appContext,
            AppDatabase::class.java,
            databaseName
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()

    private fun wireGraph() {
        profileRepository = ProfileRepository(database.profileDao())
        exerciseDefinitionRepository = ExerciseDefinitionRepository(database.exerciseDefinitionDao())
        workoutRepository = WorkoutRepository(
            database.workoutDayDao(),
            database.exerciseCompletionDao(),
            exerciseDefinitionRepository,
            workoutDatePolicy,
            timerSettingsRepository
        )
        configurationRepository = ConfigurationRepository(
            database = database,
            configurationDao = database.workoutConfigurationDao(),
            sectionDao = database.workoutSectionDao(),
            exerciseDefinitionRepository = exerciseDefinitionRepository,
            configLoader = configLoader,
            configValidator = configValidator,
            dateTimeProvider = dateTimeProvider
        )
        exportService = CsvExportService(dateTimeProvider)

        profileUseCase = ProfileUseCase(profileRepository, dateTimeProvider, profilePhotoStorage)
        workoutUseCase = WorkoutUseCase(
            database,
            workoutRepository,
            exerciseDefinitionRepository,
            dateTimeProvider,
            workoutDatePolicy,
            timerSettingsRepository
        )
        statisticsUseCase = StatisticsUseCase(
            workoutRepository,
            exerciseDefinitionRepository,
            dateTimeProvider
        )
        historyUseCase = HistoryUseCase(
            workoutRepository,
            exerciseDefinitionRepository,
            dateTimeProvider
        )
        exportUseCase = ExportUseCase(
            exportService,
            profileRepository,
            workoutRepository,
            exerciseDefinitionRepository,
            statisticsUseCase
        )
        configurationSyncUseCase = ConfigurationSyncUseCase(configurationRepository)

        timerCoordinator = ExerciseTimerCoordinator(
            scope = applicationScope,
            settingsRepository = timerSettingsRepository,
            workoutDatePolicy = workoutDatePolicy,
            signals = timerSignals,
            onExerciseCompleted = { date, exerciseId, seconds ->
                workoutUseCase.completeExerciseWithTimer(date, exerciseId, seconds)
            }
        )

        backupCoordinator = BackupCoordinator(
            context = appContext,
            databaseAccessor = { database },
            closeDatabase = { closeDatabase() },
            reopenDatabase = { reopenDatabase() },
            profileUseCase = profileUseCase,
            profilePhotoStorage = profilePhotoStorage,
            configurationSyncUseCase = configurationSyncUseCase,
            dateTimeProvider = dateTimeProvider,
            appVersionName = appVersionName,
            appVersionCode = appVersionCode,
            databaseVersion = databaseVersion,
            databaseName = databaseName,
            pauseTimer = {
                timerCoordinator.pauseForBackup()
            }
        )

        restoreCoordinator = RestoreCoordinator(
            context = appContext,
            databaseAccessor = { database },
            closeDatabase = { closeDatabase() },
            reopenDatabase = { reopenDatabase() },
            profilePhotoStorage = profilePhotoStorage,
            currentDatabaseVersion = databaseVersion,
            databaseName = databaseName,
            pauseTimer = {
                timerCoordinator.clearAllPersistence()
            },
            verifyRestoredData = {
                profileUseCase.getProfile()
                configurationSyncUseCase.synchronize()
            }
        )
    }
}

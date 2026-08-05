package com.example.dailymobilitytracker.core

import android.content.Context
import androidx.room.Room
import com.example.dailymobilitytracker.data.config.WorkoutConfigLoader
import com.example.dailymobilitytracker.data.config.WorkoutConfigValidator
import com.example.dailymobilitytracker.data.export.CsvExportService
import com.example.dailymobilitytracker.data.local.AppDatabase
import com.example.dailymobilitytracker.data.repository.ConfigurationRepository
import com.example.dailymobilitytracker.data.repository.ExerciseDefinitionRepository
import com.example.dailymobilitytracker.data.repository.ProfileRepository
import com.example.dailymobilitytracker.data.repository.WorkoutRepository
import com.example.dailymobilitytracker.domain.usecase.ConfigurationSyncUseCase
import com.example.dailymobilitytracker.domain.usecase.ExportUseCase
import com.example.dailymobilitytracker.domain.usecase.HistoryUseCase
import com.example.dailymobilitytracker.domain.usecase.ProfileUseCase
import com.example.dailymobilitytracker.domain.usecase.StatisticsUseCase
import com.example.dailymobilitytracker.domain.usecase.WorkoutUseCase

class AppContainer(context: Context) {
    private val database = Room.databaseBuilder(context, AppDatabase::class.java, "daily_mobility_tracker.db").build()
    private val assetManager = context.assets
    private val dateTimeProvider = DateTimeProvider()
    private val configLoader = WorkoutConfigLoader(assetManager)
    private val configValidator = WorkoutConfigValidator()
    private val profileRepository = ProfileRepository(database.profileDao())
    private val exerciseDefinitionRepository = ExerciseDefinitionRepository(database.exerciseDefinitionDao())
    private val workoutRepository = WorkoutRepository(
        database.workoutDayDao(),
        database.exerciseCompletionDao(),
        exerciseDefinitionRepository
    )
    private val configurationRepository = ConfigurationRepository(
        exerciseDefinitionRepository,
        configLoader,
        configValidator
    )
    private val exportService = CsvExportService(dateTimeProvider)

    val profileUseCase = ProfileUseCase(profileRepository, dateTimeProvider)
    val workoutUseCase = WorkoutUseCase(workoutRepository, exerciseDefinitionRepository, dateTimeProvider)
    val statisticsUseCase = StatisticsUseCase(workoutRepository, exerciseDefinitionRepository)
    val historyUseCase = HistoryUseCase(workoutRepository, exerciseDefinitionRepository)
    val exportUseCase = ExportUseCase(exportService, profileRepository, workoutRepository, exerciseDefinitionRepository, statisticsUseCase)
    val configurationSyncUseCase = ConfigurationSyncUseCase(configurationRepository)
}

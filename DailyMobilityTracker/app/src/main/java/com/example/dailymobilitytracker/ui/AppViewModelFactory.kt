package com.example.dailymobilitytracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.dailymobilitytracker.core.AppContainer
import com.example.dailymobilitytracker.ui.dashboard.DashboardViewModel
import com.example.dailymobilitytracker.ui.editor.WorkoutEditorViewModel
import com.example.dailymobilitytracker.ui.history.HistoryViewModel
import com.example.dailymobilitytracker.ui.settings.SettingsViewModel
import com.example.dailymobilitytracker.ui.setup.SetupViewModel
import com.example.dailymobilitytracker.ui.statistics.StatisticsViewModel

class AppViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(SetupViewModel::class.java) ->
                SetupViewModel(container.profileUseCase) as T
            modelClass.isAssignableFrom(DashboardViewModel::class.java) ->
                DashboardViewModel(
                    container.profileUseCase,
                    container.workoutUseCase,
                    container.configurationSyncUseCase,
                    container.dateTimeProvider,
                    container.workoutDatePolicy,
                    container.timerCoordinator
                ) as T
            modelClass.isAssignableFrom(HistoryViewModel::class.java) ->
                HistoryViewModel(container.historyUseCase) as T
            modelClass.isAssignableFrom(StatisticsViewModel::class.java) ->
                StatisticsViewModel(container.statisticsUseCase) as T
            modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
                SettingsViewModel(
                    container.profileUseCase,
                    container.configurationSyncUseCase,
                    container.exportUseCase,
                    container.timerSettingsRepository,
                    container.backupCoordinator,
                    container.restoreCoordinator,
                    container.appVersionName,
                    container.databaseVersion
                ) as T
            modelClass.isAssignableFrom(WorkoutEditorViewModel::class.java) ->
                WorkoutEditorViewModel(container.configurationSyncUseCase) as T
            else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
        }
    }
}

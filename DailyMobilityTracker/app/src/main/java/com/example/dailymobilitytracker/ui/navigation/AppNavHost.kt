package com.example.dailymobilitytracker.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.dailymobilitytracker.core.AppContainer
import com.example.dailymobilitytracker.domain.model.ExportPayload
import com.example.dailymobilitytracker.ui.AppViewModelFactory
import com.example.dailymobilitytracker.ui.configerror.ConfigErrorScreen
import com.example.dailymobilitytracker.ui.dashboard.DashboardScreen
import com.example.dailymobilitytracker.ui.dashboard.DashboardViewModel
import com.example.dailymobilitytracker.ui.editor.WorkoutEditorScreen
import com.example.dailymobilitytracker.ui.editor.WorkoutEditorViewModel
import com.example.dailymobilitytracker.ui.history.HistoryScreen
import com.example.dailymobilitytracker.ui.history.HistoryViewModel
import com.example.dailymobilitytracker.ui.settings.SettingsScreen
import com.example.dailymobilitytracker.ui.settings.SettingsViewModel
import com.example.dailymobilitytracker.ui.setup.SetupScreen
import com.example.dailymobilitytracker.ui.setup.SetupViewModel
import com.example.dailymobilitytracker.ui.statistics.StatisticsScreen
import com.example.dailymobilitytracker.ui.statistics.StatisticsViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate

private data class BottomDest(
    val route: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
fun AppNavHost(
    container: AppContainer,
    onExportRequested: (filename: String, bytes: ByteArray, mimeType: String, share: Boolean) -> Unit,
    onImportJsonRequested: (onText: (String) -> Unit) -> Unit,
    snackbarHostState: SnackbarHostState
) {
    val navController = rememberNavController()
    val factory = remember(container) { AppViewModelFactory(container) }
    val scope = rememberCoroutineScope()
    var startRoute by remember { mutableStateOf<String?>(null) }
    var configError by remember { mutableStateOf<String?>(null) }
    var pendingDashboardDate by remember { mutableStateOf<LocalDate?>(null) }

    fun showMessage(text: String) {
        scope.launch { snackbarHostState.showSnackbar(text) }
    }

    LaunchedEffect(Unit) {
        val setupDone = container.profileUseCase.isSetupCompleted()
        startRoute = if (setupDone) Routes.DASHBOARD else Routes.SETUP
    }

    val bottomItems = listOf(
        BottomDest(Routes.DASHBOARD, "Today", Icons.Default.Today),
        BottomDest(Routes.HISTORY, "History", Icons.Default.History),
        BottomDest(Routes.STATISTICS, "Statistics", Icons.Default.BarChart),
        BottomDest(Routes.SETTINGS, "Settings", Icons.Default.Settings)
    )

    if (startRoute == null) {
        return
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in bottomItems.map { it.route }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomItems.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startRoute!!,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.SETUP) {
                val setupViewModel: SetupViewModel = viewModel(factory = factory)
                SetupScreen(
                    viewModel = setupViewModel,
                    onSetupComplete = {
                        navController.navigate(Routes.DASHBOARD) {
                            popUpTo(Routes.SETUP) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(Routes.CONFIG_ERROR) {
                ConfigErrorScreen(message = configError ?: "Unknown configuration error.")
            }
            composable(Routes.DASHBOARD) {
                val dashboardViewModel: DashboardViewModel = viewModel(factory = factory)
                LaunchedEffect(pendingDashboardDate) {
                    pendingDashboardDate?.let {
                        dashboardViewModel.openDate(it)
                        pendingDashboardDate = null
                    }
                }
                DashboardScreen(
                    viewModel = dashboardViewModel,
                    onConfigError = { message ->
                        configError = message
                        navController.navigate(Routes.CONFIG_ERROR) {
                            launchSingleTop = true
                        }
                    },
                    onMessage = ::showMessage,
                    onOpenProfileSettings = {
                        navController.navigate(Routes.SETTINGS) {
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable(Routes.HISTORY) {
                val historyViewModel: HistoryViewModel = viewModel(factory = factory)
                HistoryScreen(
                    viewModel = historyViewModel,
                    onOpenDate = { date ->
                        pendingDashboardDate = date
                        navController.navigate(Routes.DASHBOARD) {
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable(Routes.STATISTICS) {
                val statisticsViewModel: StatisticsViewModel = viewModel(factory = factory)
                StatisticsScreen(viewModel = statisticsViewModel)
            }
            composable(Routes.SETTINGS) {
                val settingsViewModel: SettingsViewModel = viewModel(factory = factory)
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onExport = { payload: ExportPayload, share ->
                        onExportRequested(payload.filename, payload.bytes, payload.mimeType, share)
                    },
                    onManageWorkout = {
                        navController.navigate(Routes.WORKOUT_EDITOR) {
                            launchSingleTop = true
                        }
                    },
                    onResetSetup = {
                        navController.navigate(Routes.SETUP) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onMessage = ::showMessage
                )
            }
            composable(Routes.WORKOUT_EDITOR) {
                val editorViewModel: WorkoutEditorViewModel = viewModel(factory = factory)
                WorkoutEditorScreen(
                    viewModel = editorViewModel,
                    onBack = { navController.popBackStack() },
                    onExportJson = { payload ->
                        onExportRequested(payload.filename, payload.bytes, payload.mimeType, false)
                    },
                    onImportRequested = {
                        onImportJsonRequested { text ->
                            editorViewModel.onImportFileText(text)
                        }
                    },
                    onMessage = ::showMessage
                )
            }
        }
    }
}

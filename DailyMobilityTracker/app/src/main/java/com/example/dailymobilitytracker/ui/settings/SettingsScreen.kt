package com.example.dailymobilitytracker.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailymobilitytracker.domain.model.ExportPayload
import com.example.dailymobilitytracker.domain.usecase.ExportType
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onExport: (ExportPayload, Boolean) -> Unit,
    onManageWorkout: () -> Unit,
    onResetSetup: () -> Unit,
    onMessage: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showResetDialog by remember { mutableStateOf(false) }
    val updatedFormatter = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm") }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is SettingsEvent.Message -> onMessage(event.text)
                is SettingsEvent.ExportReady -> onExport(event.payload, event.share)
            }
        }
    }

    LaunchedEffect(state.resetCompleted) {
        if (state.resetCompleted) onResetSetup()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)

        Text("Personal details", style = MaterialTheme.typography.titleLarge)
        Text("Current name: ${state.personName.ifBlank { "Not set" }}")
        OutlinedTextField(
            value = state.editName,
            onValueChange = viewModel::onEditNameChange,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Edit person name" },
            label = { Text("Name") },
            isError = state.nameError != null,
            supportingText = { state.nameError?.let { Text(it) } },
            singleLine = true
        )
        Button(
            onClick = viewModel::saveName,
            enabled = !state.isSavingName,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (state.isSavingName) "Saving…" else "Save name")
        }

        Text("Workout Configuration", style = MaterialTheme.typography.titleLarge)
        val config = state.configuration
        if (config != null) {
            Text("Workout: ${config.workoutName.ifBlank { "—" }}")
            Text("Source: ${formatSource(config.source)}")
            Text("Configuration revision: ${config.configurationRevision}")
            Text("Schema version: ${config.schemaVersion}")
            Text("Active sections: ${config.activeSectionCount}")
            Text("Active exercises: ${config.activeExerciseCount}")
            Text(
                "Last updated: ${
                    config.lastUpdated?.format(updatedFormatter) ?: "—"
                }"
            )
            Text(config.statusMessage)
        } else {
            Text("Loading configuration…")
        }
        Button(
            onClick = onManageWorkout,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Manage Workout" }
        ) {
            Text("Manage Workout")
        }
        Text(
            "Import and export workouts.json, edit sections and exercises, or restore the factory default from Manage Workout.",
            style = MaterialTheme.typography.bodySmall
        )

        Text("Progress Data", style = MaterialTheme.typography.titleLarge)
        Text(
            "Export workout history as CSV. This is separate from workouts.json configuration export.",
            style = MaterialTheme.typography.bodySmall
        )
        ExportButton("Export workout history", enabled = !state.isExporting) {
            viewModel.export(ExportType.WORKOUT_HISTORY, share = false)
        }
        ExportButton("Share workout history", enabled = !state.isExporting) {
            viewModel.export(ExportType.WORKOUT_HISTORY, share = true)
        }
        ExportButton("Export exercise details", enabled = !state.isExporting) {
            viewModel.export(ExportType.EXERCISE_DETAILS, share = false)
        }
        ExportButton("Export statistics", enabled = !state.isExporting) {
            viewModel.export(ExportType.STATISTICS, share = false)
        }
        ExportButton("Export exercise definitions", enabled = !state.isExporting) {
            viewModel.export(ExportType.EXERCISE_DEFINITIONS, share = false)
        }
        ExportButton("Export all data (ZIP)", enabled = !state.isExporting) {
            viewModel.export(ExportType.ALL_ZIP, share = false)
        }
        ExportButton("Share all data (ZIP)", enabled = !state.isExporting) {
            viewModel.export(ExportType.ALL_ZIP, share = true)
        }

        Text("App information", style = MaterialTheme.typography.titleLarge)
        Text("App version: ${state.appVersion}")
        Text("Room database version: ${state.databaseVersion}")
        Text("Offline status: Works fully offline")
        Text("All workout data is stored locally on this device. The app does not upload your data to any server.")
        Text("Exported files may contain your name, workout history, and personal notes. Store them securely.")

        Text("Reset profile setup", style = MaterialTheme.typography.titleLarge)
        OutlinedButton(
            onClick = { showResetDialog = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Reset setup")
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset profile setup?") },
            text = {
                Text("This will ask for the person's name again. Your workout history will not be deleted.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    viewModel.resetSetup()
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            }
        )
    }
}

private fun formatSource(source: String): String = when (source) {
    "ASSET_DEFAULT" -> "Factory default"
    "USER_EDITED" -> "User edited"
    "IMPORTED" -> "Imported"
    else -> source.ifBlank { "Unknown" }
}

@Composable
private fun ExportButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label)
    }
}

package com.example.dailymobilitytracker.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailymobilitytracker.DailyMobilityApplication
import com.example.dailymobilitytracker.MainActivity
import com.example.dailymobilitytracker.domain.backup.RestorePreview
import com.example.dailymobilitytracker.domain.model.ExportPayload
import com.example.dailymobilitytracker.domain.timer.PreparationCountdownOption
import com.example.dailymobilitytracker.domain.usecase.ExportType
import com.example.dailymobilitytracker.ui.components.DateOfBirthField
import com.example.dailymobilitytracker.ui.components.GenderField
import com.example.dailymobilitytracker.ui.components.UserAvatar
import com.example.dailymobilitytracker.ui.components.formatDateOfBirth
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
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showRemovePhotoDialog by remember { mutableStateOf(false) }
    var pendingLeaveAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val updatedFormatter = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm") }
    val context = LocalContext.current
    val filesDir = context.filesDir
    val timer = state.timerSettings
    val actionsEnabled = !state.backupBusy && !state.isExporting

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) viewModel.onPhotoPicked(uri)
    }
    val fallbackPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) viewModel.onPhotoPicked(uri)
    }
    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) viewModel.createBackup(uri)
    }
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.prepareRestore(uri)
    }

    fun requestLeave(action: () -> Unit) {
        if (state.hasUnsavedChanges) {
            pendingLeaveAction = action
            showDiscardDialog = true
        } else {
            action()
        }
    }

    BackHandler(enabled = state.hasUnsavedChanges) {
        showDiscardDialog = true
        pendingLeaveAction = null
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is SettingsEvent.Message -> onMessage(event.text)
                is SettingsEvent.ExportReady -> onExport(event.payload, event.share)
                is SettingsEvent.RestoreCompleted -> {
                    val app = context.applicationContext as DailyMobilityApplication
                    app.recreateContainer()
                    val intent = Intent(context, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    context.startActivity(intent)
                }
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

        Text("Personal Details", style = MaterialTheme.typography.titleLarge)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UserAvatar(
                personName = state.editName.ifBlank { state.personName },
                profilePhotoPath = if (state.removePhoto) null else state.editPhotoPath,
                filesDir = filesDir,
                size = 88.dp
            )
            if (state.isProcessingPhoto) {
                CircularProgressIndicator()
                Text("Processing photo…")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        } else {
                            fallbackPicker.launch("image/*")
                        }
                    },
                    enabled = !state.isSavingProfile && !state.isProcessingPhoto,
                    modifier = Modifier.semantics {
                        contentDescription = if (state.editPhotoPath != null && !state.removePhoto) {
                            "Change Photo"
                        } else {
                            "Add Photo"
                        }
                    }
                ) {
                    Text(
                        if (state.editPhotoPath != null && !state.removePhoto) {
                            "Change Photo"
                        } else {
                            "Add Photo"
                        }
                    )
                }
                if (state.editPhotoPath != null && !state.removePhoto) {
                    OutlinedButton(
                        onClick = { showRemovePhotoDialog = true },
                        enabled = !state.isSavingProfile && !state.isProcessingPhoto,
                        modifier = Modifier.semantics { contentDescription = "Remove Photo" }
                    ) {
                        Text("Remove")
                    }
                }
            }
        }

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

        DateOfBirthField(
            dateOfBirth = state.editDateOfBirth,
            error = state.dobError,
            onDateSelected = viewModel::onDateOfBirthChange
        )
        Text(
            "Stored date: ${formatDateOfBirth(state.editDateOfBirth)}",
            style = MaterialTheme.typography.bodySmall
        )

        GenderField(
            gender = state.editGender,
            onGenderSelected = viewModel::onGenderChange
        )

        Button(
            onClick = viewModel::saveProfile,
            enabled = state.hasUnsavedChanges &&
                !state.isSavingProfile &&
                !state.isProcessingPhoto &&
                state.nameError == null &&
                state.dobError == null,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Save profile changes" }
        ) {
            Text(
                when {
                    state.isSavingProfile -> "Saving…"
                    state.profileSaved -> "Saved"
                    else -> "Save Changes"
                }
            )
        }
        if (state.hasUnsavedChanges) {
            OutlinedButton(
                onClick = {
                    pendingLeaveAction = null
                    showDiscardDialog = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Discard changes")
            }
        }

        Text(
            "Your profile details and photo are stored only on this device.",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "The app does not upload your profile photo or personal information.",
            style = MaterialTheme.typography.bodySmall
        )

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
            onClick = { requestLeave(onManageWorkout) },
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
            "Export workout history as CSV. This is separate from workouts.json configuration export. Exports may include your name, date of birth, and gender.",
            style = MaterialTheme.typography.bodySmall
        )
        ExportButton("Export workout history", enabled = actionsEnabled) {
            viewModel.export(ExportType.WORKOUT_HISTORY, share = false)
        }
        ExportButton("Share workout history", enabled = actionsEnabled) {
            viewModel.export(ExportType.WORKOUT_HISTORY, share = true)
        }
        ExportButton("Export exercise details", enabled = actionsEnabled) {
            viewModel.export(ExportType.EXERCISE_DETAILS, share = false)
        }
        ExportButton("Export statistics", enabled = actionsEnabled) {
            viewModel.export(ExportType.STATISTICS, share = false)
        }
        ExportButton("Export exercise definitions", enabled = actionsEnabled) {
            viewModel.export(ExportType.EXERCISE_DEFINITIONS, share = false)
        }
        ExportButton("Export all data (ZIP)", enabled = actionsEnabled) {
            viewModel.export(ExportType.ALL_ZIP, share = false)
        }
        ExportButton("Share all data (ZIP)", enabled = actionsEnabled) {
            viewModel.export(ExportType.ALL_ZIP, share = true)
        }

        Text("Workout Editing", style = MaterialTheme.typography.titleLarge)
        SettingsSwitchRow(
            label = "Allow editing past and future workouts",
            checked = state.allowNonTodayEditing,
            onCheckedChange = viewModel::onAllowNonTodayEditingChange
        )
        Text(
            if (state.allowNonTodayEditing) {
                "Past and future workout records can also be changed."
            } else {
                "Only today's workout can be changed."
            },
            style = MaterialTheme.typography.bodyMedium
        )
        if (state.allowNonTodayEditing) {
            Text(
                "Changes to past or future workouts may affect your history, completion percentages, streaks, and statistics.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        Text("Exercise Timer", style = MaterialTheme.typography.titleLarge)
        SettingsSwitchRow(
            label = "Sound",
            checked = timer.soundEnabled,
            onCheckedChange = viewModel::setTimerSound
        )
        SettingsSwitchRow(
            label = "Vibration",
            checked = timer.vibrationEnabled,
            onCheckedChange = viewModel::setTimerVibration
        )
        Text("Preparation countdown", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PreparationCountdownOption.entries.forEach { option ->
                val selected = timer.preparationCountdown == option
                val label = when (option) {
                    PreparationCountdownOption.NONE -> "None"
                    PreparationCountdownOption.THREE -> "3"
                    PreparationCountdownOption.FIVE -> "5"
                }
                if (selected) {
                    Button(
                        onClick = { viewModel.setPreparationCountdown(option) },
                        modifier = Modifier.weight(1f)
                    ) { Text(label) }
                } else {
                    OutlinedButton(
                        onClick = { viewModel.setPreparationCountdown(option) },
                        modifier = Modifier.weight(1f)
                    ) { Text(label) }
                }
            }
        }
        Text(
            "Side transition: ${timer.sideTransitionSeconds} seconds",
            style = MaterialTheme.typography.titleMedium
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(2, 3, 5).forEach { seconds ->
                val selected = timer.sideTransitionSeconds == seconds
                if (selected) {
                    Button(
                        onClick = { viewModel.setSideTransitionSeconds(seconds) },
                        modifier = Modifier.weight(1f)
                    ) { Text("$seconds") }
                } else {
                    OutlinedButton(
                        onClick = { viewModel.setSideTransitionSeconds(seconds) },
                        modifier = Modifier.weight(1f)
                    ) { Text("$seconds") }
                }
            }
        }
        SettingsSwitchRow(
            label = "Keep screen awake",
            checked = timer.keepScreenAwake,
            onCheckedChange = viewModel::setKeepScreenAwake
        )

        Text("Backup and Restore", style = MaterialTheme.typography.titleLarge)
        Text(
            "A complete backup includes your workout history, profile, profile photo, workout configuration, notes, and statistics. Timer and workout-editing preferences stored in DataStore are not included.",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "The backup may contain your name, date of birth, gender, profile photo, workout history, and personal notes. Store it securely.",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "Complete backups are created locally and are not uploaded by the app.",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "Anyone with access to a backup file may be able to view your profile information, profile photo, notes, and workout history.",
            style = MaterialTheme.typography.bodySmall
        )
        Button(
            onClick = { createBackupLauncher.launch(viewModel.suggestedBackupFilename()) },
            enabled = !state.backupBusy,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Create Complete Backup" }
        ) {
            Text("Create Complete Backup")
        }
        OutlinedButton(
            onClick = {
                restoreBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
            },
            enabled = !state.backupBusy,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Restore from Backup" }
        ) {
            Text("Restore from Backup")
        }
        if (state.backupBusy) {
            state.backupProgressLabel?.let { label ->
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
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

    state.restorePreview?.let { preview ->
        RestorePreviewDialog(
            preview = preview,
            busy = state.backupBusy,
            onCancel = viewModel::cancelRestorePreview,
            onConfirm = viewModel::confirmRestore
        )
    }

    if (state.showEnableNonTodayEditingConfirm) {
        AlertDialog(
            onDismissRequest = viewModel::dismissEnableNonTodayEditingConfirm,
            title = { Text("Enable editing for past and future workouts?") },
            text = {
                Text(
                    "Changes to previous workout records may affect your history, streaks, and statistics. Future workout progress can also be entered manually."
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmEnableNonTodayEditing) { Text("Enable") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissEnableNonTodayEditingConfirm) { Text("Cancel") }
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset profile setup?") },
            text = {
                Text(
                    "This will ask for profile details again. Your name, photo, date of birth, and gender are kept and prefilled. Workout history will not be deleted."
                )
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

    if (showRemovePhotoDialog) {
        AlertDialog(
            onDismissRequest = { showRemovePhotoDialog = false },
            title = { Text("Remove your profile photo?") },
            text = { Text("The photo will be removed when you save profile changes.") },
            confirmButton = {
                TextButton(onClick = {
                    showRemovePhotoDialog = false
                    viewModel.markPhotoForRemoval()
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { showRemovePhotoDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard unsaved profile changes?") },
            text = { Text("Your edits will be lost.") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    viewModel.discardChanges()
                    pendingLeaveAction?.invoke()
                    pendingLeaveAction = null
                }) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    pendingLeaveAction = null
                }) { Text("Keep Editing") }
            }
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = label }
        )
    }
}

@Composable
private fun RestorePreviewDialog(
    preview: RestorePreview,
    busy: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { Text("Restore from backup?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Created: ${preview.createdAt}")
                Text("App version: ${preview.appVersionName}")
                Text("Database version: ${preview.roomDatabaseVersion}")
                Text("Profile: ${preview.profileName ?: "—"}")
                Text("Sections: ${preview.sectionCount}")
                Text("Exercises: ${preview.exerciseCount}")
                Text("Profile photo: ${if (preview.hasProfilePhoto) "Yes" else "No"}")
                Text("Workout history: ${if (preview.hasWorkoutHistory) "Yes" else "No"}")
                Text("Workout schema: ${preview.workoutSchemaVersion}")
                if (preview.willUpgradeDatabase) {
                    Text("This backup will upgrade the local database after restore.")
                }
                Text(
                    "Restoring replaces your current workout history, profile, photo, and configuration on this device."
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !busy
            ) { Text("Restore") }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                enabled = !busy
            ) { Text("Cancel") }
        }
    )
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

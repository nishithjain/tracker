package com.example.dailymobilitytracker.ui.editor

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailymobilitytracker.domain.ExerciseInput
import com.example.dailymobilitytracker.domain.model.EditableExercise
import com.example.dailymobilitytracker.domain.model.EditableSection
import com.example.dailymobilitytracker.domain.model.ExportPayload
import com.example.dailymobilitytracker.domain.model.ImportPreview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutEditorScreen(
    viewModel: WorkoutEditorViewModel,
    onBack: () -> Unit,
    onExportJson: (ExportPayload) -> Unit,
    onImportRequested: () -> Unit,
    onMessage: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDetailsEditor by remember { mutableStateOf(false) }
    var showAddSection by remember { mutableStateOf(false) }
    var editingSection by remember { mutableStateOf<EditableSection?>(null) }
    var deactivateSection by remember { mutableStateOf<EditableSection?>(null) }
    var editingExercise by remember { mutableStateOf<EditableExercise?>(null) }
    var addingExerciseForSection by remember { mutableStateOf<String?>(null) }
    var expandedSectionId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is WorkoutEditorEvent.Message -> onMessage(event.text)
                is WorkoutEditorEvent.ExportReady -> onExportJson(event.payload)
                is WorkoutEditorEvent.RequestImportRead -> onImportRequested()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Manage Workout") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics { contentDescription = "Back" }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        when {
            state.isLoading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) { CircularProgressIndicator() }
            }
            state.workout == null -> {
                Text(
                    state.errorMessage ?: "Workout configuration unavailable.",
                    modifier = Modifier.padding(padding).padding(16.dp)
                )
            }
            else -> {
                val workout = state.workout!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(workout.name, style = MaterialTheme.typography.headlineSmall)
                    Text(workout.description, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Schema ${workout.schemaVersion} · Rev ${workout.configurationRevision} · ${workout.source}"
                    )
                    Text(
                        "${workout.sections.count { it.active }} sections · " +
                            "${workout.exercises.count { it.active }} active exercises"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showDetailsEditor = true }) { Text("Edit details") }
                        Button(onClick = { showAddSection = true }) { Text("Add Section") }
                    }

                    workout.sections.forEach { section ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(section.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${section.activeExerciseCount} active / ${section.exerciseCount} exercises" +
                                    if (!section.active) " · Inactive" else ""
                            )
                            Row {
                                TextButton(onClick = { editingSection = section }) { Text("Edit") }
                                IconButton(
                                    onClick = { viewModel.moveSection(section.sectionId, up = true) },
                                    modifier = Modifier.semantics { contentDescription = "Move section up" }
                                ) {
                                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null)
                                }
                                IconButton(
                                    onClick = { viewModel.moveSection(section.sectionId, up = false) },
                                    modifier = Modifier.semantics { contentDescription = "Move section down" }
                                ) {
                                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                                }
                                TextButton(onClick = {
                                    expandedSectionId =
                                        if (expandedSectionId == section.sectionId) null else section.sectionId
                                }) {
                                    Text(if (expandedSectionId == section.sectionId) "Hide" else "Exercises")
                                }
                            }
                            if (expandedSectionId == section.sectionId) {
                                OutlinedButton(onClick = { addingExerciseForSection = section.sectionId }) {
                                    Text("Add exercise")
                                }
                                workout.exercises.filter { it.sectionId == section.sectionId }.forEach { exercise ->
                                    Column(modifier = Modifier.padding(start = 8.dp, top = 8.dp)) {
                                        Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                                        Text(exercise.targetText)
                                        if (!exercise.active) Text("Inactive")
                                        Row {
                                            TextButton(onClick = { editingExercise = exercise }) { Text("Edit") }
                                            TextButton(onClick = { viewModel.duplicateExercise(exercise) }) {
                                                Text("Duplicate")
                                            }
                                            IconButton(
                                                onClick = {
                                                    viewModel.moveExercise(exercise.exerciseId, section.sectionId, true)
                                                },
                                                modifier = Modifier.semantics {
                                                    contentDescription = "Move exercise up"
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Filled.KeyboardArrowUp,
                                                    contentDescription = null
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    viewModel.moveExercise(exercise.exerciseId, section.sectionId, false)
                                                },
                                                modifier = Modifier.semantics {
                                                    contentDescription = "Move exercise down"
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Filled.KeyboardArrowDown,
                                                    contentDescription = null
                                                )
                                            }
                                            if (exercise.active) {
                                                TextButton(onClick = { viewModel.deactivateExercise(exercise) }) {
                                                    Text("Deactivate")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (section.active) {
                                TextButton(onClick = { deactivateSection = section }) {
                                    Text("Deactivate section")
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = state.includeInactiveInExport,
                            onCheckedChange = viewModel::setIncludeInactive
                        )
                        Text("Include inactive sections and exercises")
                    }
                    OutlinedButton(
                        onClick = viewModel::exportJson,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Export workouts.json") }
                    OutlinedButton(
                        onClick = onImportRequested,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Import workouts.json") }
                    OutlinedButton(
                        onClick = viewModel::requestRestoreConfirm,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Restore Default Workout") }
                    Text(
                        "You can export your current workouts.json first as a backup before import or restore.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }

    if (showDetailsEditor && state.workout != null) {
        WorkoutDetailsDialog(
            initialName = state.workout!!.name,
            initialDescription = state.workout!!.description,
            onDismiss = { showDetailsEditor = false },
            onSave = { name, description ->
                showDetailsEditor = false
                viewModel.saveWorkoutDetails(name, description)
            }
        )
    }

    if (showAddSection) {
        SectionDialog(
            title = "Add section",
            initialName = "",
            initialDescription = "",
            initialActive = true,
            onDismiss = { showAddSection = false },
            onSave = { name, description, _ ->
                showAddSection = false
                viewModel.addSection(name, description)
            }
        )
    }

    editingSection?.let { section ->
        SectionDialog(
            title = "Edit section",
            initialName = section.name,
            initialDescription = section.description,
            initialActive = section.active,
            onDismiss = { editingSection = null },
            onSave = { name, description, active ->
                viewModel.updateSection(section, name, description, active)
                editingSection = null
            }
        )
    }

    deactivateSection?.let { section ->
        AlertDialog(
            onDismissRequest = { deactivateSection = null },
            title = { Text("Deactivate section?") },
            text = {
                Text(
                    "This section contains ${section.exerciseCount} exercises. Removing it will hide it from future workouts. Existing workout history will not be deleted."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deactivateSection(section)
                    deactivateSection = null
                }) { Text("Deactivate") }
            },
            dismissButton = {
                TextButton(onClick = { deactivateSection = null }) { Text("Cancel") }
            }
        )
    }

    val exerciseEditorSectionId = addingExerciseForSection ?: editingExercise?.sectionId
    if (exerciseEditorSectionId != null) {
        ExerciseDialog(
            sections = state.workout?.sections.orEmpty(),
            initial = editingExercise,
            defaultSectionId = exerciseEditorSectionId,
            onDismiss = {
                editingExercise = null
                addingExerciseForSection = null
            },
            onSave = { input ->
                viewModel.saveExercise(editingExercise?.exerciseId, input)
                editingExercise = null
                addingExerciseForSection = null
            }
        )
    }

    state.importPreview?.let { preview ->
        ImportPreviewDialog(
            preview = preview,
            onCancel = viewModel::cancelImport,
            onConfirm = viewModel::confirmImport
        )
    }

    if (state.showRestoreConfirm) {
        AlertDialog(
            onDismissRequest = viewModel::dismissRestoreConfirm,
            title = { Text("Restore default workout?") },
            text = {
                Text(
                    "Restore the original workout supplied with the app?\n\n" +
                        "Your custom workout configuration will be replaced. Existing workout history and notes will not be deleted.\n\n" +
                        "You can export your current workouts.json first as a backup."
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::restoreDefault) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissRestoreConfirm) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun WorkoutDetailsDialog(
    initialName: String,
    initialDescription: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit workout details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { if (it.length <= 100) name = it }, label = { Text("Name") })
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 500) description = it },
                    label = { Text("Description") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, description) }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SectionDialog(
    title: String,
    initialName: String,
    initialDescription: String,
    initialActive: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    var active by remember { mutableStateOf(initialActive) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { if (it.length <= 100) name = it }, label = { Text("Name") })
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 500) description = it },
                    label = { Text("Description") }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = active, onCheckedChange = { active = it })
                    Text("Active")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, description, active) }, enabled = name.isNotBlank()) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseDialog(
    sections: List<EditableSection>,
    initial: EditableExercise?,
    defaultSectionId: String,
    onDismiss: () -> Unit,
    onSave: (ExerciseInput) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var sectionId by remember { mutableStateOf(initial?.sectionId ?: defaultSectionId) }
    var trackingType by remember { mutableStateOf(initial?.trackingType ?: "reps") }
    var targetReps by remember { mutableStateOf(initial?.targetReps?.toString().orEmpty()) }
    var targetSeconds by remember { mutableStateOf(initial?.targetSeconds?.toString().orEmpty()) }
    var minSeconds by remember { mutableStateOf(initial?.minimumSeconds?.toString().orEmpty()) }
    var maxSeconds by remember { mutableStateOf(initial?.maximumSeconds?.toString().orEmpty()) }
    var perSide by remember { mutableStateOf(initial?.perSide ?: false) }
    var customTarget by remember { mutableStateOf(initial?.customTargetText.orEmpty()) }
    var instructions by remember { mutableStateOf(initial?.instructions.orEmpty()) }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var sectionExpanded by remember { mutableStateOf(false) }
    var typeExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add exercise" else "Edit exercise") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { if (it.length <= 120) name = it }, label = { Text("Name") })
                ExposedDropdownMenuBox(expanded = sectionExpanded, onExpandedChange = { sectionExpanded = it }) {
                    OutlinedTextField(
                        value = sections.firstOrNull { it.sectionId == sectionId }?.name ?: sectionId,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Section") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sectionExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = sectionExpanded, onDismissRequest = { sectionExpanded = false }) {
                        sections.forEach { section ->
                            DropdownMenuItem(
                                text = { Text(section.name) },
                                onClick = {
                                    sectionId = section.sectionId
                                    sectionExpanded = false
                                }
                            )
                        }
                    }
                }
                ExposedDropdownMenuBox(expanded = typeExpanded, onExpandedChange = { typeExpanded = it }) {
                    OutlinedTextField(
                        value = trackingType,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Tracking type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
                        listOf("reps", "seconds", "hold_range", "check_only").forEach { type ->
                            DropdownMenuItem(
                                text = { Text(type) },
                                onClick = {
                                    trackingType = type
                                    typeExpanded = false
                                }
                            )
                        }
                    }
                }
                when (trackingType) {
                    "reps" -> OutlinedTextField(
                        value = targetReps,
                        onValueChange = { targetReps = it.filter(Char::isDigit).take(4) },
                        label = { Text("Target repetitions") }
                    )
                    "seconds" -> OutlinedTextField(
                        value = targetSeconds,
                        onValueChange = { targetSeconds = it.filter(Char::isDigit).take(4) },
                        label = { Text("Target seconds") }
                    )
                    "hold_range" -> {
                        OutlinedTextField(
                            value = minSeconds,
                            onValueChange = { minSeconds = it.filter(Char::isDigit).take(4) },
                            label = { Text("Minimum seconds") }
                        )
                        OutlinedTextField(
                            value = maxSeconds,
                            onValueChange = { maxSeconds = it.filter(Char::isDigit).take(4) },
                            label = { Text("Maximum seconds") }
                        )
                    }
                }
                if (trackingType != "check_only") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = perSide, onCheckedChange = { perSide = it })
                        Text("Per side")
                    }
                }
                OutlinedTextField(
                    value = customTarget,
                    onValueChange = { if (it.length <= 200) customTarget = it },
                    label = { Text("Custom target text (optional)") }
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { if (it.length <= 1000) instructions = it },
                    label = { Text("Instructions") }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = active, onCheckedChange = { active = it })
                    Text("Active")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        ExerciseInput(
                            name = name,
                            sectionId = sectionId,
                            trackingType = trackingType,
                            targetReps = targetReps.toIntOrNull(),
                            targetSeconds = targetSeconds.toIntOrNull(),
                            minimumSeconds = minSeconds.toIntOrNull(),
                            maximumSeconds = maxSeconds.toIntOrNull(),
                            perSide = perSide,
                            customTargetText = customTarget,
                            instructions = instructions,
                            active = active
                        )
                    )
                },
                enabled = name.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ImportPreviewDialog(
    preview: ImportPreview,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Import Workout Configuration") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Workout: ${preview.workoutName}")
                Text("Schema: ${preview.schemaVersion}")
                Text("Sections: ${preview.sectionCount}")
                Text("Exercises: ${preview.exerciseCount} (${preview.activeExerciseCount} active)")
                Text("Changes:")
                Text("• ${preview.addedSections} section(s) will be added")
                Text("• ${preview.updatedSections} section(s) will be updated")
                Text("• ${preview.deactivatedSections} existing section(s) will be deactivated")
                Text("• ${preview.addedExercises} exercise(s) will be added")
                Text("• ${preview.updatedExercises} exercise(s) will be updated")
                Text("• ${preview.deactivatedExercises} existing exercise(s) will be deactivated")
                Text("Existing workout history will not be deleted.")
                Text("You can export your current workouts.json first as a backup.")
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Import") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } }
    )
}

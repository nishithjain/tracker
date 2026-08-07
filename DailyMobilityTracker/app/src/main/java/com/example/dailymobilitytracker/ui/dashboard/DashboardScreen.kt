package com.example.dailymobilitytracker.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailymobilitytracker.domain.WorkoutDateMode
import com.example.dailymobilitytracker.domain.model.DashboardExercise
import com.example.dailymobilitytracker.domain.model.NotesSaveState
import com.example.dailymobilitytracker.domain.timer.ExerciseTimerState
import com.example.dailymobilitytracker.domain.usecase.WorkoutUseCase
import com.example.dailymobilitytracker.ui.components.UserAvatar
import com.example.dailymobilitytracker.ui.timer.ExerciseTimerPanel
import java.time.format.DateTimeFormatter

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onConfigError: (String) -> Unit,
    onMessage: (String) -> Unit,
    onOpenProfileSettings: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showMarkAll by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    var clearNotesOnReset by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onForeground()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { onMessage(it) }
    }

    LaunchedEffect(state.configError) {
        state.configError?.let(onConfigError)
    }

    when {
        state.isLoading -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Loading workout…")
            }
        }
        state.dashboard != null -> {
            val dashboard = state.dashboard!!
            val editable = dashboard.isEditable
            val dateLabel = dashboard.selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy"))
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dashboard.greeting, style = MaterialTheme.typography.headlineMedium)
                        Text(
                            if (dashboard.isToday) {
                                "Ready for today's mobility routine?"
                            } else {
                                "Viewing workout details"
                            },
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    UserAvatar(
                        personName = dashboard.personName,
                        profilePhotoPath = state.profilePhotoPath,
                        filesDir = context.filesDir,
                        size = 52.dp,
                        onClick = onOpenProfileSettings,
                        contentDescriptionOverride = "Open profile settings"
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = viewModel::selectPreviousDay,
                        modifier = Modifier.semantics { contentDescription = "Previous day" }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = null)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(dateLabel, style = MaterialTheme.typography.titleMedium)
                        DateRelativeLabel(dashboard.dateMode)
                        if (!dashboard.isToday) {
                            TextButton(onClick = viewModel::selectToday) {
                                Text("Today")
                            }
                        }
                    }
                    IconButton(
                        onClick = viewModel::selectNextDay,
                        modifier = Modifier.semantics { contentDescription = "Next day" }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null)
                    }
                }

                if (!editable) {
                    ReadOnlyBanner(dateMode = dashboard.dateMode)
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "${dashboard.completionPercentage}% complete",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics {
                        contentDescription = "Completion ${dashboard.completionPercentage} percent"
                    }
                )
                LinearProgressIndicator(
                    progress = { dashboard.completionPercentage / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
                Text("Completed ${dashboard.completedCount} · Remaining ${dashboard.remainingCount}")
                Text("Status: ${dashboard.statusLabel}")
                Text("Current streak: ${dashboard.currentStreak} day${if (dashboard.currentStreak == 1) "" else "s"}")
                Spacer(modifier = Modifier.height(12.dp))
                if (editable) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { showMarkAll = true }) { Text("Mark All Complete") }
                        OutlinedButton(onClick = { showReset = true }) {
                            Text(
                                if (dashboard.isToday) {
                                    "Reset Today's Progress"
                                } else {
                                    "Reset This Day"
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
                dashboard.sections.forEach { section ->
                    Text(section.sectionName, style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(8.dp))
                    section.exercises.forEach { exercise ->
                        ExerciseRow(
                            exercise = exercise,
                            editable = editable,
                            timerAvailable = dashboard.canRunLiveTimer,
                            timerState = state.timerState,
                            onToggle = { viewModel.toggleExercise(exercise.exerciseId) },
                            onStartTimer = { duration -> viewModel.startTimer(exercise, duration) },
                            onPauseTimer = viewModel::pauseTimer,
                            onResumeTimer = viewModel::resumeTimer,
                            onRestartTimer = viewModel::restartTimer,
                            onStopTimer = viewModel::stopTimer,
                            onSwitchSide = viewModel::switchTimerSide
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text("Daily Notes", style = MaterialTheme.typography.titleMedium)
                if (editable) {
                    OutlinedTextField(
                        value = dashboard.notes,
                        onValueChange = {
                            if (it.length <= WorkoutUseCase.MAX_NOTES_LENGTH) {
                                viewModel.onNotesChanged(it)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .onFocusChanged { focus ->
                                if (!focus.isFocused) viewModel.saveNotesNow()
                            }
                            .semantics { contentDescription = "Daily notes" },
                        supportingText = {
                            val status = when (dashboard.notesSaveState) {
                                NotesSaveState.Saving -> "Saving…"
                                NotesSaveState.Saved -> "Saved"
                                NotesSaveState.Failed -> "Save failed"
                                NotesSaveState.Idle ->
                                    "${dashboard.notes.length}/${WorkoutUseCase.MAX_NOTES_LENGTH}"
                            }
                            Text(status)
                        }
                    )
                } else {
                    Text(
                        dashboard.notes.ifBlank { "No notes recorded." },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Daily notes read only" }
                    )
                }
            }
        }
    }

    if (showMarkAll && state.dashboard?.isEditable == true) {
        AlertDialog(
            onDismissRequest = { showMarkAll = false },
            title = { Text("Mark all complete?") },
            text = {
                Text(
                    if (state.dashboard?.isToday == true) {
                        "This will mark every active exercise complete for today."
                    } else {
                        "This will mark every exercise complete for the selected day."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showMarkAll = false
                    viewModel.markAllComplete()
                }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { showMarkAll = false }) { Text("Cancel") }
            }
        )
    }

    if (showReset && state.dashboard?.isEditable == true) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            title = { Text("Reset progress?") },
            text = {
                Column {
                    Text("Exercise completions will be cleared. Notes are kept unless you choose otherwise.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = clearNotesOnReset,
                            onCheckedChange = { clearNotesOnReset = it }
                        )
                        Text("Also clear notes")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showReset = false
                    viewModel.resetDay(clearNotesOnReset)
                    clearNotesOnReset = false
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showReset = false }) { Text("Cancel") }
            }
        )
    }

    state.replaceTimerDialog?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissReplaceTimer,
            title = { Text("Another exercise timer is running.") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmReplaceTimer) { Text("Stop and Start") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissReplaceTimer) { Text("Cancel") }
            }
        )
    }

    val keepAwake = state.timerState.isActive
    DisposableEffect(keepAwake) {
        val window = (context as? android.app.Activity)?.window
        if (keepAwake) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

@Composable
private fun DateRelativeLabel(dateMode: WorkoutDateMode) {
    val label = when (dateMode) {
        WorkoutDateMode.TODAY -> "Today"
        WorkoutDateMode.PAST -> "Past workout"
        WorkoutDateMode.FUTURE -> "Future workout"
    }
    Text(label, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun ReadOnlyBanner(dateMode: WorkoutDateMode) {
    val title = when (dateMode) {
        WorkoutDateMode.PAST -> "Past workout — view only"
        WorkoutDateMode.FUTURE -> "Future workout — view only"
        WorkoutDateMode.TODAY -> return
    }
    val supporting = "Enable past and future editing in Settings to make changes."
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp)
            .semantics {
                contentDescription = "$title. $supporting"
            }
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(supporting, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ExerciseRow(
    exercise: DashboardExercise,
    editable: Boolean,
    timerAvailable: Boolean,
    timerState: ExerciseTimerState,
    onToggle: () -> Unit,
    onStartTimer: (Int) -> Unit,
    onPauseTimer: () -> Unit,
    onResumeTimer: () -> Unit,
    onRestartTimer: () -> Unit,
    onStopTimer: () -> Unit,
    onSwitchSide: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Checkbox(
                checked = exercise.completed,
                onCheckedChange = if (editable) {
                    { onToggle() }
                } else {
                    null
                },
                enabled = editable,
                modifier = Modifier.semantics {
                    contentDescription = when {
                        !editable && exercise.completed ->
                            "${exercise.name} completed, read only"
                        !editable ->
                            "${exercise.name} not completed, read only"
                        exercise.completed ->
                            "${exercise.name} completed"
                        else ->
                            "${exercise.name} not completed"
                    }
                }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                Text(exercise.targetText, style = MaterialTheme.typography.bodyMedium)
                exercise.perSideText?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
                if (exercise.completed && exercise.completedAt != null) {
                    Text(
                        "Recorded at ${exercise.completedAt.toLocalTime().withNano(0)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            IconButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.semantics {
                    contentDescription = if (expanded) "Hide instructions" else "Show instructions"
                }
            ) {
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            Text(
                exercise.instructions.ifBlank { "No instructions saved for this exercise." },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 48.dp, end = 8.dp, bottom = 4.dp)
            )
        }
        if (exercise.supportsTimer) {
            ExerciseTimerPanel(
                exercise = exercise,
                timerState = timerState,
                timerAvailable = timerAvailable,
                onStart = onStartTimer,
                onPause = onPauseTimer,
                onResume = onResumeTimer,
                onRestart = onRestartTimer,
                onStop = onStopTimer,
                onSwitchSide = onSwitchSide
            )
        }
    }
}

package com.example.dailymobilitytracker.ui.timer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.dailymobilitytracker.domain.model.DashboardExercise
import com.example.dailymobilitytracker.domain.timer.ExerciseSide
import com.example.dailymobilitytracker.domain.timer.ExerciseTimerState
import com.example.dailymobilitytracker.domain.timer.TimerRunState

@Composable
fun ExerciseTimerPanel(
    exercise: DashboardExercise,
    timerState: ExerciseTimerState,
    timerAvailable: Boolean,
    onStart: (selectedDurationSeconds: Int) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onStop: () -> Unit,
    onSwitchSide: () -> Unit
) {
    if (!exercise.supportsTimer) return

    val isThisTimer = timerState.exerciseId == exercise.exerciseId && timerState.isActive
    val defaultHold = exercise.maximumSeconds ?: exercise.minimumSeconds ?: 0
    var holdSeconds by remember(exercise.exerciseId, defaultHold) {
        mutableIntStateOf(defaultHold)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 48.dp, end = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!timerAvailable) {
            Text(
                "Live timers are available only for today's workout.",
                style = MaterialTheme.typography.bodyMedium
            )
            return
        }

        if (!isThisTimer && !exercise.completed) {
            if (exercise.trackingType == "hold_range") {
                val min = exercise.minimumSeconds ?: return
                val max = exercise.maximumSeconds ?: return
                Text("Hold duration: $holdSeconds seconds", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { holdSeconds = min }) { Text("Min $min") }
                    OutlinedButton(onClick = { holdSeconds = max }) { Text("Max $max") }
                }
                if (max > min) {
                    Slider(
                        value = holdSeconds.toFloat(),
                        onValueChange = { holdSeconds = it.toInt().coerceIn(min, max) },
                        valueRange = min.toFloat()..max.toFloat(),
                        steps = (max - min - 1).coerceAtLeast(0),
                        modifier = Modifier.semantics { contentDescription = "Hold duration slider" }
                    )
                }
            }
            Button(
                onClick = {
                    val duration = when (exercise.trackingType) {
                        "seconds" -> exercise.targetSeconds ?: return@Button
                        else -> holdSeconds
                    }
                    onStart(duration)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .semantics { contentDescription = "Start timer for ${exercise.name}" }
            ) {
                Text("Start Timer")
            }
        }

        if (isThisTimer) {
            ActiveTimerControls(
                state = timerState,
                onPause = onPause,
                onResume = onResume,
                onRestart = onRestart,
                onStop = onStop,
                onSwitchSide = onSwitchSide
            )
        }
    }
}

@Composable
private fun ActiveTimerControls(
    state: ExerciseTimerState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onStop: () -> Unit,
    onSwitchSide: () -> Unit
) {
    val statusText = when (state.state) {
        TimerRunState.PREPARING -> "Preparation: ${state.preparationRemainingSeconds}"
        TimerRunState.PAUSED -> "Paused"
        TimerRunState.SIDE_TRANSITION -> state.message ?: "Switching sides"
        TimerRunState.RUNNING -> formatRemaining(state.remainingWholeSeconds)
        else -> state.message.orEmpty()
    }
    val sideText = when (state.currentSide) {
        ExerciseSide.LEFT -> "Left side"
        ExerciseSide.RIGHT -> "Right side"
        ExerciseSide.NONE -> null
    }

    Text(state.exerciseName, style = MaterialTheme.typography.titleMedium)
    sideText?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
    Text(
        statusText,
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { contentDescription = "Timer remaining $statusText" }
    )
    LinearProgressIndicator(
        progress = { state.progress },
        modifier = Modifier.fillMaxWidth()
    )
    Text(
        "Sound: ${if (state.soundEnabled) "On" else "Off"} · Vibration: ${if (state.vibrationEnabled) "On" else "Off"}",
        style = MaterialTheme.typography.bodySmall
    )
    state.message?.takeIf { state.state == TimerRunState.SIDE_TRANSITION }?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (state.state) {
            TimerRunState.PAUSED -> {
                Button(onClick = onResume, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Resume")
                }
            }
            TimerRunState.RUNNING, TimerRunState.PREPARING, TimerRunState.SIDE_TRANSITION -> {
                Button(onClick = onPause, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Pause")
                }
            }
            else -> Unit
        }
        OutlinedButton(onClick = onRestart, modifier = Modifier.weight(1f).height(48.dp)) {
            Text("Restart")
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (state.perSide && state.currentSide == ExerciseSide.LEFT && state.state == TimerRunState.RUNNING) {
            OutlinedButton(onClick = onSwitchSide, modifier = Modifier.weight(1f).height(48.dp)) {
                Text("Switch Side")
            }
        }
        OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f).height(48.dp)) {
            Text("Stop")
        }
    }
}

private fun formatRemaining(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d remaining".format(minutes, seconds)
}

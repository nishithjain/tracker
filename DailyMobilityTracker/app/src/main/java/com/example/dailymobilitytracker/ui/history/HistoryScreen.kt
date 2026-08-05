package com.example.dailymobilitytracker.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailymobilitytracker.domain.model.HistoryEntry
import com.example.dailymobilitytracker.domain.model.HistoryFilter
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onOpenDate: (LocalDate) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text("History", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilterChip(
                selected = state.filter == HistoryFilter.LAST_7_DAYS,
                onClick = { viewModel.setFilter(HistoryFilter.LAST_7_DAYS) },
                label = { Text("7 days") }
            )
            FilterChip(
                selected = state.filter == HistoryFilter.LAST_30_DAYS,
                onClick = { viewModel.setFilter(HistoryFilter.LAST_30_DAYS) },
                label = { Text("30 days") }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.filter == HistoryFilter.CURRENT_MONTH,
                onClick = { viewModel.setFilter(HistoryFilter.CURRENT_MONTH) },
                label = { Text("This month") }
            )
            FilterChip(
                selected = state.filter == HistoryFilter.ALL,
                onClick = { viewModel.setFilter(HistoryFilter.ALL) },
                label = { Text("All") }
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        when {
            state.isLoading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) { CircularProgressIndicator() }
            }
            state.errorMessage != null -> Text(state.errorMessage!!)
            state.entries.isEmpty() -> Text("No workout history for this filter yet.")
            else -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.entries, key = { it.workoutDate.toString() }) { entry ->
                        HistoryRow(entry = entry, onClick = { onOpenDate(entry.workoutDate) })
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry, onClick: () -> Unit) {
    val formatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .semantics {
                contentDescription = "Open workout for ${entry.workoutDate}"
            }
    ) {
        Text(entry.workoutDate.format(formatter), style = MaterialTheme.typography.titleMedium)
        Text("${entry.statusLabel} · ${entry.completionPercentage}%")
        Text("${entry.completedExercises}/${entry.totalExercises} exercises")
        entry.completedAt?.let {
            Text("Completed at ${it.toLocalTime().withNano(0)}")
        }
        if (entry.hasNotes) {
            Text("Notes available")
        }
    }
}

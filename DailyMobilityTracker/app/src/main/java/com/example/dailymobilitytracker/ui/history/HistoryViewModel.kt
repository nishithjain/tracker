package com.example.dailymobilitytracker.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailymobilitytracker.domain.model.HistoryEntry
import com.example.dailymobilitytracker.domain.model.HistoryFilter
import com.example.dailymobilitytracker.domain.usecase.HistoryUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryUiState(
    val filter: HistoryFilter = HistoryFilter.LAST_7_DAYS,
    val entries: List<HistoryEntry> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

class HistoryViewModel(
    private val historyUseCase: HistoryUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun setFilter(filter: HistoryFilter) {
        _uiState.update { it.copy(filter = filter) }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val entries = historyUseCase.getHistory(_uiState.value.filter)
                _uiState.update { it.copy(isLoading = false, entries = entries) }
            } catch (exception: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = exception.message ?: "Unable to load history.")
                }
            }
        }
    }
}

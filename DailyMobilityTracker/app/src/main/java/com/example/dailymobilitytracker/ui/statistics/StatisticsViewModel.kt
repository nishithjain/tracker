package com.example.dailymobilitytracker.ui.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailymobilitytracker.domain.model.StatisticsUiModel
import com.example.dailymobilitytracker.domain.usecase.StatisticsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StatisticsScreenState(
    val isLoading: Boolean = true,
    val stats: StatisticsUiModel? = null,
    val errorMessage: String? = null
)

class StatisticsViewModel(
    private val statisticsUseCase: StatisticsUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(StatisticsScreenState())
    val uiState: StateFlow<StatisticsScreenState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val stats = statisticsUseCase.getStatistics()
                _uiState.update { it.copy(isLoading = false, stats = stats) }
            } catch (exception: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = exception.message ?: "Unable to load statistics."
                    )
                }
            }
        }
    }
}

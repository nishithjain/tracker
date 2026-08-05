package com.example.dailymobilitytracker.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.domain.usecase.ProfileUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SetupUiState(
    val name: String = "",
    val errorMessage: String? = null,
    val isSaving: Boolean = false,
    val setupCompleted: Boolean = false
)

class SetupViewModel(
    private val profileUseCase: ProfileUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(SetupUiState())
    val uiState: StateFlow<SetupUiState> = _uiState.asStateFlow()

    fun onNameChange(value: String) {
        _uiState.update { it.copy(name = value, errorMessage = null) }
    }

    fun submit() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            when (val result = profileUseCase.completeSetup(_uiState.value.name)) {
                is Result.Success -> _uiState.update {
                    it.copy(isSaving = false, setupCompleted = true)
                }
                is Result.Error -> _uiState.update {
                    it.copy(isSaving = false, errorMessage = result.message)
                }
            }
        }
    }
}

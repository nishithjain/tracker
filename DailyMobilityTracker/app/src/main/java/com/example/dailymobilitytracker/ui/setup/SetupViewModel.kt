package com.example.dailymobilitytracker.ui.setup

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.domain.model.Gender
import com.example.dailymobilitytracker.domain.usecase.ProfileInput
import com.example.dailymobilitytracker.domain.usecase.ProfileUseCase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class SetupUiState(
    val name: String = "",
    val nameError: String? = null,
    val dateOfBirth: LocalDate? = null,
    val dobError: String? = null,
    val gender: Gender? = null,
    val photoPath: String? = null,
    val removePhoto: Boolean = false,
    val isProcessingPhoto: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val setupCompleted: Boolean = false
)

class SetupViewModel(
    private val profileUseCase: ProfileUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(SetupUiState())
    val uiState: StateFlow<SetupUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>()
    val events: SharedFlow<String> = _events.asSharedFlow()
    private var photoProcessingJob: Job? = null

    init {
        viewModelScope.launch {
            val existing = profileUseCase.getProfile()
            if (existing != null) {
                _uiState.update {
                    it.copy(
                        name = existing.personName,
                        dateOfBirth = existing.dateOfBirth,
                        gender = existing.gender,
                        photoPath = existing.profilePhotoPath,
                        removePhoto = false
                    )
                }
            }
        }
    }

    fun onNameChange(value: String) {
        _uiState.update { it.copy(name = value, nameError = null, errorMessage = null) }
    }

    fun onDateOfBirthChange(value: LocalDate?) {
        _uiState.update { it.copy(dateOfBirth = value, dobError = null, errorMessage = null) }
    }

    fun onGenderChange(value: Gender?) {
        _uiState.update { it.copy(gender = value, errorMessage = null) }
    }

    fun skipPhoto() {
        _uiState.update { it.copy(removePhoto = true, errorMessage = null) }
    }

    fun removePhoto() {
        _uiState.update { it.copy(removePhoto = true, errorMessage = null) }
    }

    fun onPhotoPicked(uri: Uri) {
        photoProcessingJob?.cancel()
        photoProcessingJob = viewModelScope.launch {
            _uiState.update { it.copy(isProcessingPhoto = true, errorMessage = null) }
            when (val result = profileUseCase.savePhotoFromUri(uri)) {
                is Result.Success -> _uiState.update {
                    it.copy(
                        isProcessingPhoto = false,
                        photoPath = result.data,
                        removePhoto = false
                    )
                }
                is Result.Error -> {
                    _uiState.update {
                        it.copy(isProcessingPhoto = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun submit() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isSaving = true, nameError = null, dobError = null, errorMessage = null)
            }
            val state = _uiState.value
            when (
                val result = profileUseCase.completeSetup(
                    ProfileInput(
                        personName = state.name,
                        dateOfBirth = state.dateOfBirth,
                        gender = state.gender,
                        profilePhotoPath = if (state.removePhoto) null else state.photoPath,
                        clearPhoto = state.removePhoto
                    )
                )
            ) {
                is Result.Success -> _uiState.update {
                    it.copy(isSaving = false, setupCompleted = true)
                }
                is Result.Error -> {
                    val message = result.message
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            nameError = if (message.contains("name", ignoreCase = true)) message else null,
                            dobError = if (message.contains("date of birth", ignoreCase = true)) message else null,
                            errorMessage = message
                        )
                    }
                }
            }
        }
    }
}

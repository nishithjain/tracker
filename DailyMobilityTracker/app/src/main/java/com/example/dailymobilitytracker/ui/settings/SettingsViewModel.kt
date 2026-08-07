package com.example.dailymobilitytracker.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.backup.BackupCoordinator
import com.example.dailymobilitytracker.data.backup.RestoreCoordinator
import com.example.dailymobilitytracker.data.preferences.TimerSettingsRepository
import com.example.dailymobilitytracker.domain.backup.BackupProgress
import com.example.dailymobilitytracker.domain.backup.BackupResult
import com.example.dailymobilitytracker.domain.backup.RestorePrepareResult
import com.example.dailymobilitytracker.domain.backup.RestorePreview
import com.example.dailymobilitytracker.domain.backup.RestoreResult
import com.example.dailymobilitytracker.domain.model.ConfigurationInfo
import com.example.dailymobilitytracker.domain.model.ExportPayload
import com.example.dailymobilitytracker.domain.model.Gender
import com.example.dailymobilitytracker.domain.timer.PreparationCountdownOption
import com.example.dailymobilitytracker.domain.timer.TimerSettings
import com.example.dailymobilitytracker.domain.usecase.ConfigurationSyncUseCase
import com.example.dailymobilitytracker.domain.usecase.ExportType
import com.example.dailymobilitytracker.domain.usecase.ExportUseCase
import com.example.dailymobilitytracker.domain.usecase.ProfileInput
import com.example.dailymobilitytracker.domain.usecase.ProfileUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class SettingsUiState(
    val personName: String = "",
    val editName: String = "",
    val nameError: String? = null,
    val dateOfBirth: LocalDate? = null,
    val editDateOfBirth: LocalDate? = null,
    val dobError: String? = null,
    val gender: Gender? = null,
    val editGender: Gender? = null,
    val photoPath: String? = null,
    val editPhotoPath: String? = null,
    val removePhoto: Boolean = false,
    val isProcessingPhoto: Boolean = false,
    val isSavingProfile: Boolean = false,
    val profileSaved: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val configuration: ConfigurationInfo? = null,
    val appVersion: String = "",
    val databaseVersion: Int = 1,
    val resetCompleted: Boolean = false,
    val isExporting: Boolean = false,
    val timerSettings: TimerSettings = TimerSettings(),
    val allowNonTodayEditing: Boolean = false,
    val showEnableNonTodayEditingConfirm: Boolean = false,
    val backupBusy: Boolean = false,
    val backupProgressLabel: String? = null,
    val restorePreview: RestorePreview? = null
)

sealed class SettingsEvent {
    data class Message(val text: String) : SettingsEvent()
    data class ExportReady(val payload: ExportPayload, val share: Boolean) : SettingsEvent()
    data object RestoreCompleted : SettingsEvent()
}

class SettingsViewModel(
    private val profileUseCase: ProfileUseCase,
    private val configurationSyncUseCase: ConfigurationSyncUseCase,
    private val exportUseCase: ExportUseCase,
    private val timerSettingsRepository: TimerSettingsRepository,
    private val backupCoordinator: BackupCoordinator,
    private val restoreCoordinator: RestoreCoordinator,
    private val appVersionName: String,
    private val databaseVersion: Int
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        SettingsUiState(appVersion = appVersionName, databaseVersion = databaseVersion)
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<SettingsEvent>()
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    private var baselineName: String = ""
    private var baselineDob: LocalDate? = null
    private var baselineGender: Gender? = null
    private var baselinePhoto: String? = null
    private var photoProcessingJob: Job? = null

    init {
        viewModelScope.launch {
            profileUseCase.observeProfile().collect { profile ->
                if (profile == null) return@collect
                val dirty = _uiState.value.hasUnsavedChanges
                if (!dirty) {
                    baselineName = profile.personName
                    baselineDob = profile.dateOfBirth
                    baselineGender = profile.gender
                    baselinePhoto = profile.profilePhotoPath
                    _uiState.update {
                        it.copy(
                            personName = profile.personName,
                            editName = profile.personName,
                            dateOfBirth = profile.dateOfBirth,
                            editDateOfBirth = profile.dateOfBirth,
                            gender = profile.gender,
                            editGender = profile.gender,
                            photoPath = profile.profilePhotoPath,
                            editPhotoPath = profile.profilePhotoPath,
                            removePhoto = false,
                            hasUnsavedChanges = false,
                            profileSaved = false
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            personName = profile.personName,
                            dateOfBirth = profile.dateOfBirth,
                            gender = profile.gender,
                            photoPath = profile.profilePhotoPath
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            when (val info = configurationSyncUseCase.configurationInfo()) {
                is Result.Success -> _uiState.update { it.copy(configuration = info.data) }
                is Result.Error -> _events.emit(SettingsEvent.Message(info.message))
            }
            configurationSyncUseCase.observeEditableWorkout().collect { workout ->
                if (workout == null) return@collect
                _uiState.update { state ->
                    val previous = state.configuration
                    state.copy(
                        configuration = ConfigurationInfo(
                            workoutId = workout.workoutId,
                            workoutName = workout.name,
                            workoutDescription = workout.description,
                            schemaVersion = workout.schemaVersion,
                            configurationRevision = workout.configurationRevision,
                            source = workout.source,
                            sectionCount = workout.sections.size,
                            activeSectionCount = workout.sections.count { it.active },
                            activeExerciseCount = workout.exercises.count { it.active },
                            lastUpdated = workout.updatedAt,
                            statusMessage = previous?.statusMessage
                                ?: "Active configuration loaded from Room."
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            timerSettingsRepository.settingsFlow.collect { settings ->
                _uiState.update { it.copy(timerSettings = settings) }
            }
        }
        viewModelScope.launch {
            timerSettingsRepository.allowNonTodayEditing.collect { enabled ->
                _uiState.update { it.copy(allowNonTodayEditing = enabled) }
            }
        }
        viewModelScope.launch {
            backupCoordinator.progress.collect { progress ->
                _uiState.update {
                    it.copy(backupProgressLabel = progressLabel(progress))
                }
            }
        }
    }

    fun onEditNameChange(value: String) {
        _uiState.update {
            it.copy(editName = value, nameError = null, profileSaved = false).withDirtyFlag()
        }
    }

    fun onDateOfBirthChange(value: LocalDate?) {
        _uiState.update {
            it.copy(editDateOfBirth = value, dobError = null, profileSaved = false).withDirtyFlag()
        }
    }

    fun onGenderChange(value: Gender?) {
        _uiState.update {
            it.copy(editGender = value, profileSaved = false).withDirtyFlag()
        }
    }

    fun onPhotoPicked(uri: Uri) {
        photoProcessingJob?.cancel()
        photoProcessingJob = viewModelScope.launch {
            _uiState.update { it.copy(isProcessingPhoto = true) }
            when (val result = profileUseCase.savePhotoFromUri(uri)) {
                is Result.Success -> _uiState.update {
                    it.copy(
                        isProcessingPhoto = false,
                        editPhotoPath = result.data,
                        removePhoto = false,
                        profileSaved = false
                    ).withDirtyFlag()
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isProcessingPhoto = false) }
                    _events.emit(SettingsEvent.Message(result.message))
                }
            }
        }
    }

    fun markPhotoForRemoval() {
        _uiState.update {
            it.copy(removePhoto = true, profileSaved = false).withDirtyFlag()
        }
    }

    fun discardChanges() {
        viewModelScope.launch {
            profileUseCase.discardPendingPhoto()
            _uiState.update {
                it.copy(
                    editName = baselineName,
                    editDateOfBirth = baselineDob,
                    editGender = baselineGender,
                    editPhotoPath = baselinePhoto,
                    removePhoto = false,
                    nameError = null,
                    dobError = null,
                    hasUnsavedChanges = false,
                    profileSaved = false
                )
            }
        }
    }

    fun saveProfile() {
        viewModelScope.launch {
            val state = _uiState.value
            _uiState.update {
                it.copy(isSavingProfile = true, nameError = null, dobError = null, profileSaved = false)
            }
            when (
                val result = profileUseCase.updateProfile(
                    ProfileInput(
                        personName = state.editName,
                        dateOfBirth = state.editDateOfBirth,
                        gender = state.editGender,
                        profilePhotoPath = if (state.removePhoto) null else state.editPhotoPath,
                        clearPhoto = state.removePhoto
                    )
                )
            ) {
                is Result.Success -> {
                    baselineName = result.data.personName
                    baselineDob = result.data.dateOfBirth
                    baselineGender = result.data.gender
                    baselinePhoto = result.data.profilePhotoPath
                    _uiState.update {
                        it.copy(
                            isSavingProfile = false,
                            personName = result.data.personName,
                            editName = result.data.personName,
                            dateOfBirth = result.data.dateOfBirth,
                            editDateOfBirth = result.data.dateOfBirth,
                            gender = result.data.gender,
                            editGender = result.data.gender,
                            photoPath = result.data.profilePhotoPath,
                            editPhotoPath = result.data.profilePhotoPath,
                            removePhoto = false,
                            hasUnsavedChanges = false,
                            profileSaved = true
                        )
                    }
                    _events.emit(SettingsEvent.Message("Profile saved."))
                }
                is Result.Error -> {
                    val message = result.message
                    _uiState.update {
                        it.copy(
                            isSavingProfile = false,
                            nameError = if (message.contains("name", ignoreCase = true)) message else null,
                            dobError = if (message.contains("date of birth", ignoreCase = true)) message else null
                        )
                    }
                    _events.emit(SettingsEvent.Message(message))
                }
            }
        }
    }

    fun resetSetup() {
        viewModelScope.launch {
            when (val result = profileUseCase.resetSetup()) {
                is Result.Success -> _uiState.update { it.copy(resetCompleted = true) }
                is Result.Error -> _events.emit(SettingsEvent.Message(result.message))
            }
        }
    }

    fun export(type: ExportType, share: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            when (val result = exportUseCase.export(type)) {
                is Result.Success -> {
                    _uiState.update { it.copy(isExporting = false) }
                    _events.emit(SettingsEvent.ExportReady(result.data, share))
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isExporting = false) }
                    _events.emit(SettingsEvent.Message(result.message))
                }
            }
        }
    }

    fun setTimerSound(enabled: Boolean) {
        viewModelScope.launch {
            timerSettingsRepository.setSoundEnabled(enabled)
        }
    }

    fun setTimerVibration(enabled: Boolean) {
        viewModelScope.launch {
            timerSettingsRepository.setVibrationEnabled(enabled)
        }
    }

    fun setPreparationCountdown(option: PreparationCountdownOption) {
        viewModelScope.launch {
            timerSettingsRepository.setPreparationCountdown(option)
        }
    }

    fun setSideTransitionSeconds(seconds: Int) {
        viewModelScope.launch {
            timerSettingsRepository.setSideTransitionSeconds(seconds)
        }
    }

    fun setKeepScreenAwake(enabled: Boolean) {
        viewModelScope.launch {
            timerSettingsRepository.setKeepScreenAwake(enabled)
        }
    }

    fun onAllowNonTodayEditingChange(enabled: Boolean) {
        if (enabled) {
            if (_uiState.value.allowNonTodayEditing) return
            _uiState.update { it.copy(showEnableNonTodayEditingConfirm = true) }
        } else {
            viewModelScope.launch {
                timerSettingsRepository.setAllowNonTodayEditing(false)
            }
        }
    }

    fun confirmEnableNonTodayEditing() {
        viewModelScope.launch {
            timerSettingsRepository.setAllowNonTodayEditing(true)
            _uiState.update { it.copy(showEnableNonTodayEditingConfirm = false) }
        }
    }

    fun dismissEnableNonTodayEditingConfirm() {
        _uiState.update { it.copy(showEnableNonTodayEditingConfirm = false) }
    }

    fun suggestedBackupFilename(): String = BackupCoordinator.suggestedFilename()

    fun createBackup(uri: Uri) {
        if (_uiState.value.backupBusy) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(backupBusy = true, backupProgressLabel = "Preparing backup…")
            }
            when (val result = backupCoordinator.createBackup(uri)) {
                is BackupResult.Success -> {
                    _uiState.update {
                        it.copy(backupBusy = false, backupProgressLabel = null)
                    }
                    _events.emit(SettingsEvent.Message("Backup created successfully."))
                }
                is BackupResult.Cancelled -> {
                    _uiState.update {
                        it.copy(backupBusy = false, backupProgressLabel = null)
                    }
                    _events.emit(SettingsEvent.Message("Backup cancelled."))
                }
                is BackupResult.Failure -> {
                    _uiState.update {
                        it.copy(backupBusy = false, backupProgressLabel = null)
                    }
                    _events.emit(SettingsEvent.Message(result.message))
                }
            }
        }
    }

    fun prepareRestore(uri: Uri) {
        if (_uiState.value.backupBusy) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(backupBusy = true, backupProgressLabel = "Reading backup…", restorePreview = null)
            }
            when (val result = restoreCoordinator.preparePreview(uri)) {
                is RestorePrepareResult.Ready -> {
                    _uiState.update {
                        it.copy(
                            backupBusy = false,
                            backupProgressLabel = null,
                            restorePreview = result.preview
                        )
                    }
                }
                is RestorePrepareResult.Failure -> {
                    _uiState.update {
                        it.copy(backupBusy = false, backupProgressLabel = null, restorePreview = null)
                    }
                    _events.emit(SettingsEvent.Message(result.message))
                }
            }
        }
    }

    fun confirmRestore() {
        val preview = _uiState.value.restorePreview ?: return
        if (_uiState.value.backupBusy) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(backupBusy = true, backupProgressLabel = "Restoring backup…")
            }
            when (val result = restoreCoordinator.confirmRestore(preview)) {
                is RestoreResult.Success -> {
                    _uiState.update {
                        it.copy(
                            backupBusy = false,
                            backupProgressLabel = null,
                            restorePreview = null
                        )
                    }
                    _events.emit(SettingsEvent.RestoreCompleted)
                }
                is RestoreResult.Cancelled -> {
                    _uiState.update {
                        it.copy(backupBusy = false, backupProgressLabel = null, restorePreview = null)
                    }
                    _events.emit(SettingsEvent.Message("Restore cancelled."))
                }
                is RestoreResult.Failure -> {
                    _uiState.update {
                        it.copy(backupBusy = false, backupProgressLabel = null, restorePreview = null)
                    }
                    _events.emit(SettingsEvent.Message(result.message))
                }
            }
        }
    }

    fun cancelRestorePreview() {
        viewModelScope.launch {
            restoreCoordinator.discardPrepare()
            _uiState.update { it.copy(restorePreview = null) }
        }
    }

    private fun progressLabel(progress: BackupProgress): String? = when (progress) {
        BackupProgress.Preparing -> "Preparing backup…"
        BackupProgress.SavingProfile -> "Saving profile…"
        BackupProgress.SavingConfiguration -> "Saving workout configuration…"
        BackupProgress.SavingDatabase -> "Saving database…"
        BackupProgress.CreatingZip -> "Creating archive…"
        BackupProgress.WritingFile -> "Writing backup file…"
        BackupProgress.Complete -> null
        is BackupProgress.Failed -> null
    }

    private fun SettingsUiState.withDirtyFlag(): SettingsUiState {
        val dirty = editName != baselineName ||
            editDateOfBirth != baselineDob ||
            editGender != baselineGender ||
            removePhoto ||
            (editPhotoPath != baselinePhoto && !removePhoto)
        return copy(hasUnsavedChanges = dirty)
    }
}

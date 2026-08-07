package com.example.dailymobilitytracker.ui.setup

import android.net.Uri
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailymobilitytracker.ui.components.DateOfBirthField
import com.example.dailymobilitytracker.ui.components.GenderField
import com.example.dailymobilitytracker.ui.components.UserAvatar

@Composable
fun SetupScreen(
    viewModel: SetupViewModel,
    onSetupComplete: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val filesDir = context.filesDir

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

    LaunchedEffect(state.setupCompleted) {
        if (state.setupCompleted) onSetupComplete()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Welcome to Daily Mobility Tracker",
            style = MaterialTheme.typography.headlineLarge
        )
        Text(
            text = "Add your profile details",
            style = MaterialTheme.typography.bodyLarge
        )

        UserAvatar(
            personName = state.name.ifBlank { "Guest" },
            profilePhotoPath = if (state.removePhoto) null else state.photoPath,
            filesDir = filesDir,
            size = 96.dp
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
                enabled = !state.isSaving && !state.isProcessingPhoto,
                modifier = Modifier.semantics { contentDescription = "Choose photo" }
            ) {
                Text(if (state.photoPath != null && !state.removePhoto) "Change Photo" else "Choose Photo")
            }
            if (state.photoPath != null && !state.removePhoto) {
                OutlinedButton(
                    onClick = viewModel::removePhoto,
                    enabled = !state.isSaving && !state.isProcessingPhoto,
                    modifier = Modifier.semantics { contentDescription = "Remove photo" }
                ) {
                    Text("Remove")
                }
            }
        }
        TextButtonLikeSkip(onClick = viewModel::skipPhoto, enabled = !state.isSaving)

        OutlinedTextField(
            value = state.name,
            onValueChange = viewModel::onNameChange,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Person name" },
            label = { Text("Name") },
            singleLine = true,
            isError = state.nameError != null,
            supportingText = { state.nameError?.let { Text(it) } }
        )

        DateOfBirthField(
            dateOfBirth = state.dateOfBirth,
            error = state.dobError,
            onDateSelected = viewModel::onDateOfBirthChange
        )

        GenderField(
            gender = state.gender,
            onGenderSelected = viewModel::onGenderChange
        )

        state.errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = viewModel::submit,
            enabled = !state.isSaving && !state.isProcessingPhoto,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .semantics { contentDescription = "Continue setup" }
        ) {
            Text(if (state.isSaving) "Saving…" else "Continue")
        }
    }
}

@Composable
private fun TextButtonLikeSkip(onClick: () -> Unit, enabled: Boolean) {
    androidx.compose.material3.TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = "Skip photo" }
    ) {
        Text("Skip photo")
    }
}

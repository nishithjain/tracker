package com.example.dailymobilitytracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.dailymobilitytracker.domain.NameValidator
import java.io.File

@Composable
fun UserAvatar(
    personName: String,
    profilePhotoPath: String?,
    filesDir: File,
    size: Dp = 52.dp,
    onClick: (() -> Unit)? = null,
    contentDescriptionOverride: String? = null
) {
    val photoFile = profilePhotoPath
        ?.takeIf { it.isNotBlank() && !it.contains("..") && it.startsWith("profile/") }
        ?.let { File(filesDir, it) }
        ?.takeIf { it.isFile }
    var imageLoadFailed by remember(profilePhotoPath) { mutableStateOf(false) }
    val showPhoto = photoFile != null && !imageLoadFailed
    val firstName = NameValidator.firstName(personName).ifBlank { personName }.trim()
    val initial = firstName.firstOrNull()?.uppercaseChar()?.toString().orEmpty()
    val description = contentDescriptionOverride ?: when {
        showPhoto && firstName.isNotBlank() -> "Profile photo for $firstName"
        firstName.isNotBlank() -> "Default profile avatar for $firstName"
        else -> "Default profile avatar"
    }

    val baseModifier = Modifier
        .size(size)
        .clip(CircleShape)
        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        .semantics { contentDescription = description }
        .then(
            if (onClick != null) {
                Modifier.clickable(onClick = onClick)
            } else {
                Modifier
            }
        )

    if (showPhoto) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(photoFile)
                .crossfade(true)
                .build(),
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = baseModifier,
            onError = { imageLoadFailed = true }
        )
    } else {
        Box(
            modifier = baseModifier.background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            if (initial.isNotBlank()) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = (size.value * 0.4f).sp
                    ),
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(size * 0.55f)
                )
            }
        }
    }
}

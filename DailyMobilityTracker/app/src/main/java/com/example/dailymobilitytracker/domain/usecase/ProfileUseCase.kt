package com.example.dailymobilitytracker.domain.usecase

import android.net.Uri
import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.profile.ProfilePhotoStorage
import com.example.dailymobilitytracker.data.repository.ProfileRepository
import com.example.dailymobilitytracker.data.repository.createProfileEntity
import com.example.dailymobilitytracker.domain.GreetingHelper
import com.example.dailymobilitytracker.domain.NameValidator
import com.example.dailymobilitytracker.domain.ProfileValidator
import com.example.dailymobilitytracker.domain.model.Gender
import com.example.dailymobilitytracker.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class ProfileInput(
    val personName: String,
    val dateOfBirth: LocalDate? = null,
    val gender: Gender? = null,
    val profilePhotoPath: String? = null,
    val clearPhoto: Boolean = false
)

class ProfileUseCase(
    private val profileRepository: ProfileRepository,
    private val dateTimeProvider: DateTimeProvider,
    private val profilePhotoStorage: ProfilePhotoStorage
) {
    fun observeProfile(): Flow<UserProfile?> = profileRepository.getProfileFlow()

    suspend fun getProfile(): UserProfile? = profileRepository.getProfile()

    suspend fun isSetupCompleted(): Boolean = profileRepository.getProfile()?.setupCompleted == true

    fun greetingFor(personName: String): String =
        GreetingHelper.greeting(personName, dateTimeProvider.now())

    fun resolvePhotoFile(relativePath: String?) = profilePhotoStorage.resolvePhotoFile(relativePath)

    fun photoExists(relativePath: String?): Boolean = profilePhotoStorage.photoExists(relativePath)

    suspend fun savePhotoFromUri(uri: Uri): Result<String> = profilePhotoStorage.savePhoto(uri)

    suspend fun discardPendingPhoto() {
        profilePhotoStorage.discardPendingPhoto()
    }

    suspend fun completeSetup(input: ProfileInput): Result<UserProfile> {
        val validatedName = NameValidator.validate(input.personName).getOrElse {
            return Result.Error(it.message ?: "Invalid name.")
        }
        val validatedDob = ProfileValidator.validateDateOfBirth(
            input.dateOfBirth,
            dateTimeProvider.today()
        ).getOrElse {
            return Result.Error(it.message ?: "Please select a valid date of birth.")
        }
        return try {
            val now = dateTimeProvider.now()
            val existing = profileRepository.getProfile()
            val committedPhoto = when {
                input.clearPhoto -> {
                    if (existing?.profilePhotoPath != null) {
                        profilePhotoStorage.deletePhoto(existing.profilePhotoPath)
                    }
                    profilePhotoStorage.discardPendingPhoto()
                    null
                }
                input.profilePhotoPath != null -> {
                    when (val committed = profilePhotoStorage.commitPendingPhoto(input.profilePhotoPath)) {
                        is Result.Error -> return committed
                        is Result.Success -> committed.data ?: input.profilePhotoPath
                    }
                }
                else -> existing?.profilePhotoPath
            }
            val entity = createProfileEntity(
                id = existing?.id ?: 0,
                personName = validatedName,
                profilePhotoPath = committedPhoto,
                dateOfBirth = validatedDob,
                gender = input.gender,
                setupCompleted = true,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            Result.Success(profileRepository.saveProfileEntity(entity))
        } catch (exception: Exception) {
            Result.Error("Unable to save profile: ${exception.message}")
        }
    }

    /** Backward-compatible name-only setup. */
    suspend fun completeSetup(personName: String): Result<UserProfile> =
        completeSetup(ProfileInput(personName = personName))

    suspend fun updateProfile(input: ProfileInput): Result<UserProfile> {
        val validatedName = NameValidator.validate(input.personName).getOrElse {
            return Result.Error(it.message ?: "Invalid name.")
        }
        val validatedDob = ProfileValidator.validateDateOfBirth(
            input.dateOfBirth,
            dateTimeProvider.today()
        ).getOrElse {
            return Result.Error(it.message ?: "Please select a valid date of birth.")
        }
        return try {
            val existing = profileRepository.getProfile()
                ?: return Result.Error("Profile not found.")
            val now = dateTimeProvider.now()
            val previousPhoto = existing.profilePhotoPath
            val committedPhoto = when {
                input.clearPhoto -> {
                    profilePhotoStorage.discardPendingPhoto()
                    null
                }
                input.profilePhotoPath != null -> {
                    when (val committed = profilePhotoStorage.commitPendingPhoto(input.profilePhotoPath)) {
                        is Result.Error -> return committed
                        is Result.Success -> committed.data ?: input.profilePhotoPath
                    }
                }
                else -> previousPhoto
            }
            val entity = createProfileEntity(
                id = existing.id,
                personName = validatedName,
                profilePhotoPath = committedPhoto,
                dateOfBirth = validatedDob,
                gender = input.gender,
                setupCompleted = existing.setupCompleted,
                createdAt = existing.createdAt,
                updatedAt = now
            )
            val saved = profileRepository.saveProfileEntity(entity)
            if (input.clearPhoto && !previousPhoto.isNullOrBlank()) {
                profilePhotoStorage.deletePhoto(previousPhoto)
            }
            Result.Success(saved)
        } catch (exception: Exception) {
            Result.Error("Unable to update profile: ${exception.message}")
        }
    }

    suspend fun updateName(personName: String): Result<UserProfile> {
        val existing = profileRepository.getProfile()
            ?: return Result.Error("Profile not found.")
        return updateProfile(
            ProfileInput(
                personName = personName,
                dateOfBirth = existing.dateOfBirth,
                gender = existing.gender,
                profilePhotoPath = existing.profilePhotoPath
            )
        )
    }

    suspend fun resetSetup(): Result<UserProfile> {
        return try {
            val existing = profileRepository.getProfile()
                ?: return Result.Error("Profile not found.")
            val entity = createProfileEntity(
                id = existing.id,
                personName = existing.personName,
                profilePhotoPath = existing.profilePhotoPath,
                dateOfBirth = existing.dateOfBirth,
                gender = existing.gender,
                setupCompleted = false,
                createdAt = existing.createdAt,
                updatedAt = dateTimeProvider.now()
            )
            Result.Success(profileRepository.saveProfileEntity(entity))
        } catch (exception: Exception) {
            Result.Error("Unable to reset setup: ${exception.message}")
        }
    }
}

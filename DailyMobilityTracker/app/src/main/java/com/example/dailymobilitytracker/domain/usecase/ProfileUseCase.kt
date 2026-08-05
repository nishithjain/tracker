package com.example.dailymobilitytracker.domain.usecase

import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.local.entity.UserProfileEntity
import com.example.dailymobilitytracker.data.repository.ProfileRepository
import com.example.dailymobilitytracker.domain.GreetingHelper
import com.example.dailymobilitytracker.domain.NameValidator
import kotlinx.coroutines.flow.Flow

class ProfileUseCase(
    private val profileRepository: ProfileRepository,
    private val dateTimeProvider: DateTimeProvider
) {
    fun observeProfile(): Flow<UserProfileEntity?> = profileRepository.getProfileFlow()

    suspend fun getProfile(): UserProfileEntity? = profileRepository.getProfile()

    suspend fun isSetupCompleted(): Boolean = profileRepository.getProfile()?.setupCompleted == true

    fun greetingFor(personName: String): String =
        GreetingHelper.greeting(personName, dateTimeProvider.now())

    suspend fun completeSetup(personName: String): Result<UserProfileEntity> {
        val validated = NameValidator.validate(personName).getOrElse {
            return Result.Error(it.message ?: "Invalid name.")
        }
        return try {
            val now = dateTimeProvider.now()
            val existing = profileRepository.getProfile()
            val profile = if (existing == null) {
                val entity = UserProfileEntity(
                    personName = validated,
                    setupCompleted = true,
                    createdAt = now,
                    updatedAt = now
                )
                val id = profileRepository.insertProfile(entity)
                entity.copy(id = id)
            } else {
                val updated = existing.copy(
                    personName = validated,
                    setupCompleted = true,
                    updatedAt = now
                )
                profileRepository.updateProfile(updated)
                updated
            }
            Result.Success(profile)
        } catch (exception: Exception) {
            Result.Error("Unable to save profile: ${exception.message}")
        }
    }

    suspend fun updateName(personName: String): Result<UserProfileEntity> {
        val validated = NameValidator.validate(personName).getOrElse {
            return Result.Error(it.message ?: "Invalid name.")
        }
        return try {
            val now = dateTimeProvider.now()
            val existing = profileRepository.getProfile()
                ?: return Result.Error("Profile not found.")
            val updated = existing.copy(personName = validated, updatedAt = now)
            profileRepository.updateProfile(updated)
            Result.Success(updated)
        } catch (exception: Exception) {
            Result.Error("Unable to update name: ${exception.message}")
        }
    }

    suspend fun resetSetup(): Result<UserProfileEntity> {
        return try {
            val existing = profileRepository.getProfile()
                ?: return Result.Error("Profile not found.")
            val updated = existing.copy(
                setupCompleted = false,
                updatedAt = dateTimeProvider.now()
            )
            profileRepository.updateProfile(updated)
            Result.Success(updated)
        } catch (exception: Exception) {
            Result.Error("Unable to reset setup: ${exception.message}")
        }
    }
}

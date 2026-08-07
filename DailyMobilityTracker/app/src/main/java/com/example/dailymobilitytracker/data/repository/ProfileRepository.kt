package com.example.dailymobilitytracker.data.repository

import com.example.dailymobilitytracker.data.local.dao.ProfileDao
import com.example.dailymobilitytracker.data.local.entity.UserProfileEntity
import com.example.dailymobilitytracker.domain.model.Gender
import com.example.dailymobilitytracker.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalDateTime

class ProfileRepository(private val dao: ProfileDao) {
    fun getProfileFlow(): Flow<UserProfile?> = dao.getProfileFlow().map { it?.toDomain() }

    suspend fun getProfile(): UserProfile? = dao.getProfile()?.toDomain()

    suspend fun insertProfile(profile: UserProfileEntity): Long = dao.insertProfile(profile)

    suspend fun updateProfile(profile: UserProfileEntity) = dao.updateProfile(profile)

    suspend fun saveProfileEntity(entity: UserProfileEntity): UserProfile {
        return if (entity.id == 0L) {
            val id = insertProfile(entity)
            entity.copy(id = id).toDomain()
        } else {
            updateProfile(entity)
            entity.toDomain()
        }
    }
}

fun UserProfileEntity.toDomain(): UserProfile = UserProfile(
    id = id,
    personName = personName,
    profilePhotoPath = profilePhotoPath,
    dateOfBirth = dateOfBirth,
    gender = Gender.fromStorage(gender),
    setupCompleted = setupCompleted,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun UserProfile.toEntity(): UserProfileEntity = UserProfileEntity(
    id = id,
    personName = personName,
    profilePhotoPath = profilePhotoPath,
    dateOfBirth = dateOfBirth,
    gender = gender?.name,
    setupCompleted = setupCompleted,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun createProfileEntity(
    personName: String,
    profilePhotoPath: String?,
    dateOfBirth: LocalDate?,
    gender: Gender?,
    setupCompleted: Boolean,
    createdAt: LocalDateTime,
    updatedAt: LocalDateTime,
    id: Long = 0
): UserProfileEntity = UserProfileEntity(
    id = id,
    personName = personName,
    profilePhotoPath = profilePhotoPath,
    dateOfBirth = dateOfBirth,
    gender = gender?.name,
    setupCompleted = setupCompleted,
    createdAt = createdAt,
    updatedAt = updatedAt
)

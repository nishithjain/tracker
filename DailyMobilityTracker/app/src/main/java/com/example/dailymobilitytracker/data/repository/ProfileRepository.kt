package com.example.dailymobilitytracker.data.repository

import com.example.dailymobilitytracker.data.local.dao.ProfileDao
import com.example.dailymobilitytracker.data.local.entity.UserProfileEntity
import kotlinx.coroutines.flow.Flow

class ProfileRepository(private val dao: ProfileDao) {
    fun getProfileFlow(): Flow<UserProfileEntity?> = dao.getProfileFlow()
    suspend fun getProfile(): UserProfileEntity? = dao.getProfile()
    suspend fun insertProfile(profile: UserProfileEntity): Long = dao.insertProfile(profile)
    suspend fun updateProfile(profile: UserProfileEntity) = dao.updateProfile(profile)
}

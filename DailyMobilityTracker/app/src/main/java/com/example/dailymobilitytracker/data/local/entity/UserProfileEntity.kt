package com.example.dailymobilitytracker.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDateTime

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personName: String,
    val setupCompleted: Boolean = false,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime
)

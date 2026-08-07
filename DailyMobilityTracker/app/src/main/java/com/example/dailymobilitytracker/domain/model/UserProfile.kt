package com.example.dailymobilitytracker.domain.model

import java.time.LocalDate
import java.time.LocalDateTime

data class UserProfile(
    val id: Long,
    val personName: String,
    val profilePhotoPath: String?,
    val dateOfBirth: LocalDate?,
    val gender: Gender?,
    val setupCompleted: Boolean,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime
)

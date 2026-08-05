package com.example.dailymobilitytracker.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDateTime

object ConfigurationSource {
    const val ASSET_DEFAULT = "ASSET_DEFAULT"
    const val USER_EDITED = "USER_EDITED"
    const val IMPORTED = "IMPORTED"
}

@Entity(tableName = "workout_configuration")
data class WorkoutConfigurationEntity(
    @PrimaryKey val workoutId: String,
    val name: String,
    val description: String,
    val schemaVersion: Int,
    val configurationRevision: Int,
    val source: String,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime
)

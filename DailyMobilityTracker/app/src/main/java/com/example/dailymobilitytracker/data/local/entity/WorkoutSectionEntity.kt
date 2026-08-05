package com.example.dailymobilitytracker.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDateTime

@Entity(
    tableName = "workout_sections",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutConfigurationEntity::class,
            parentColumns = ["workoutId"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["workoutId"]), Index(value = ["displayOrder"])]
)
data class WorkoutSectionEntity(
    @PrimaryKey val sectionId: String,
    val workoutId: String,
    val name: String,
    val description: String,
    val displayOrder: Int,
    val active: Boolean,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime
)

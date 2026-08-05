package com.example.dailymobilitytracker.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDateTime

@Entity(
    tableName = "exercise_definitions",
    indices = [
        Index(value = ["sectionId"]),
        Index(value = ["workoutId"]),
        Index(value = ["sectionOrder", "exerciseOrder"])
    ]
)
data class ExerciseDefinitionEntity(
    @PrimaryKey val exerciseId: String,
    val workoutId: String = "daily_mobility_routine",
    val sectionId: String,
    val sectionName: String,
    val exerciseName: String,
    val trackingType: String,
    val targetReps: Int?,
    val targetSeconds: Int?,
    val minimumSeconds: Int?,
    val maximumSeconds: Int?,
    val perSide: Boolean,
    val customTargetText: String? = null,
    val exerciseOrder: Int,
    val sectionOrder: Int,
    val instructions: String,
    val active: Boolean,
    val configurationVersion: Int,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime
)

package com.example.dailymobilitytracker.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDateTime

@Entity(tableName = "exercise_definitions")
data class ExerciseDefinitionEntity(
    @PrimaryKey val exerciseId: String,
    val sectionId: String,
    val sectionName: String,
    val exerciseName: String,
    val trackingType: String,
    val targetReps: Int?,
    val targetSeconds: Int?,
    val minimumSeconds: Int?,
    val maximumSeconds: Int?,
    val perSide: Boolean,
    val exerciseOrder: Int,
    val sectionOrder: Int,
    val instructions: String,
    val active: Boolean,
    val configurationVersion: Int,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime
)

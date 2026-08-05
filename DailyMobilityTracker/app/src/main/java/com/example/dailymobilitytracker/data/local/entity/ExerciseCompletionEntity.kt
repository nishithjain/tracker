package com.example.dailymobilitytracker.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDateTime

@Entity(
    tableName = "exercise_completions",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutDayEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutDayId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["workoutDayId", "exerciseId"], unique = true)]
)
data class ExerciseCompletionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutDayId: Long,
    val exerciseId: String,
    val exerciseNameSnapshot: String,
    val sectionIdSnapshot: String,
    val sectionNameSnapshot: String,
    val trackingTypeSnapshot: String,
    val targetTextSnapshot: String,
    val perSideSnapshot: Boolean,
    val sectionOrderSnapshot: Int,
    val exerciseOrderSnapshot: Int,
    val completed: Boolean,
    val completedAt: LocalDateTime?,
    val actualReps: Int?,
    val actualSeconds: Int?,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime
)

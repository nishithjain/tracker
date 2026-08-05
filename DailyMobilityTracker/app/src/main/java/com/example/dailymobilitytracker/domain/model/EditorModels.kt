package com.example.dailymobilitytracker.domain.model

import java.time.LocalDateTime

data class EditableSection(
    val sectionId: String,
    val name: String,
    val description: String,
    val displayOrder: Int,
    val active: Boolean,
    val exerciseCount: Int,
    val activeExerciseCount: Int
)

data class EditableExercise(
    val exerciseId: String,
    val sectionId: String,
    val sectionName: String,
    val name: String,
    val trackingType: String,
    val targetReps: Int?,
    val targetSeconds: Int?,
    val minimumSeconds: Int?,
    val maximumSeconds: Int?,
    val perSide: Boolean,
    val customTargetText: String?,
    val instructions: String,
    val exerciseOrder: Int,
    val active: Boolean,
    val targetText: String
)

data class EditableWorkout(
    val workoutId: String,
    val name: String,
    val description: String,
    val schemaVersion: Int,
    val configurationRevision: Int,
    val source: String,
    val updatedAt: LocalDateTime?,
    val sections: List<EditableSection>,
    val exercises: List<EditableExercise>
)

data class ImportPreview(
    val workoutName: String,
    val schemaVersion: Int,
    val sectionCount: Int,
    val exerciseCount: Int,
    val activeExerciseCount: Int,
    val addedSections: Int,
    val updatedSections: Int,
    val deactivatedSections: Int,
    val addedExercises: Int,
    val updatedExercises: Int,
    val deactivatedExercises: Int,
    val warnings: List<String> = emptyList()
)

package com.example.dailymobilitytracker.data.config

import kotlinx.serialization.Serializable

@Serializable
data class WorkoutConfig(
    val schemaVersion: Int,
    val workout: WorkoutInfo,
    val sections: List<WorkoutSection>
)

@Serializable
data class WorkoutInfo(
    val id: String,
    val name: String,
    val description: String
)

@Serializable
data class WorkoutSection(
    val id: String,
    val name: String,
    val description: String,
    val order: Int,
    val active: Boolean = true,
    val exercises: List<WorkoutExercise>
)

@Serializable
data class WorkoutExercise(
    val id: String,
    val name: String,
    val order: Int,
    val trackingType: String,
    val targetReps: Int? = null,
    val targetSeconds: Int? = null,
    val minimumSeconds: Int? = null,
    val maximumSeconds: Int? = null,
    val perSide: Boolean,
    val customTargetText: String? = null,
    val instructions: String,
    val active: Boolean
)

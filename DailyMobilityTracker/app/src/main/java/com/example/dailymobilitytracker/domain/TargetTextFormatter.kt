package com.example.dailymobilitytracker.domain

import com.example.dailymobilitytracker.data.local.entity.ExerciseDefinitionEntity

object TargetTextFormatter {
    fun format(
        trackingType: String,
        targetReps: Int?,
        targetSeconds: Int?,
        minimumSeconds: Int?,
        maximumSeconds: Int?,
        perSide: Boolean = false,
        customTargetText: String? = null
    ): String {
        val custom = customTargetText?.trim().orEmpty()
        if (custom.isNotEmpty()) return custom

        val base = when (trackingType) {
            "reps" -> "${targetReps ?: 0} reps"
            "seconds" -> "${targetSeconds ?: 0} seconds"
            "hold_range" -> "Hold ${minimumSeconds ?: 0}–${maximumSeconds ?: 0} seconds"
            "check_only" -> "Complete"
            else -> "Complete"
        }
        return if (perSide) "$base each side" else base
    }

    fun format(definition: ExerciseDefinitionEntity): String = format(
        trackingType = definition.trackingType,
        targetReps = definition.targetReps,
        targetSeconds = definition.targetSeconds,
        minimumSeconds = definition.minimumSeconds,
        maximumSeconds = definition.maximumSeconds,
        perSide = definition.perSide,
        customTargetText = definition.customTargetText
    )

    fun perSideText(perSide: Boolean): String? = if (perSide) "Each side" else null
}

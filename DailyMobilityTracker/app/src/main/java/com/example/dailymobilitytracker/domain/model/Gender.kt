package com.example.dailymobilitytracker.domain.model

enum class Gender {
    MALE,
    FEMALE,
    OTHER,
    PREFER_NOT_TO_SAY;

    fun displayLabel(): String = when (this) {
        MALE -> "Male"
        FEMALE -> "Female"
        OTHER -> "Other"
        PREFER_NOT_TO_SAY -> "Prefer not to say"
    }

    companion object {
        fun fromStorage(value: String?): Gender? {
            if (value.isNullOrBlank()) return null
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
        }

        fun selectable(): List<Gender> = listOf(MALE, FEMALE, OTHER, PREFER_NOT_TO_SAY)
    }
}

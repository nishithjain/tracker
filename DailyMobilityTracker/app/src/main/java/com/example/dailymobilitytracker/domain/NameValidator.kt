package com.example.dailymobilitytracker.domain

object NameValidator {
    private const val MIN_LENGTH = 2
    private const val MAX_LENGTH = 50
    private val ALLOWED_EXTRA = setOf(' ', '.', '\'', '-')

    fun normalize(name: String): String = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

    fun validate(name: String): Result<String> {
        val normalized = normalize(name)
        if (normalized.length < MIN_LENGTH || normalized.length > MAX_LENGTH) {
            return Result.failure(
                IllegalArgumentException(
                    "Please enter a valid name using letters, spaces, dots, apostrophes, or hyphens."
                )
            )
        }
        if (looksLikeScriptOrHtml(normalized)) {
            return Result.failure(
                IllegalArgumentException(
                    "Please enter a valid name using letters, spaces, dots, apostrophes, or hyphens."
                )
            )
        }
        for (char in normalized) {
            if (char in ALLOWED_EXTRA) continue
            if (Character.isDigit(char)) {
                return Result.failure(
                    IllegalArgumentException(
                        "Please enter a valid name using letters, spaces, dots, apostrophes, or hyphens."
                    )
                )
            }
            if (!Character.isLetter(char)) {
                return Result.failure(
                    IllegalArgumentException(
                        "Please enter a valid name using letters, spaces, dots, apostrophes, or hyphens."
                    )
                )
            }
        }
        return Result.success(normalized)
    }

    fun firstName(personName: String): String {
        val normalized = normalize(personName)
        return normalized.substringBefore(' ').ifBlank { normalized }
    }

    private fun looksLikeScriptOrHtml(value: String): Boolean {
        val lower = value.lowercase()
        return lower.contains("<") || lower.contains(">") || lower.contains("script") || lower.contains("javascript:")
    }
}

package com.example.dailymobilitytracker.data.export

object CsvSanitizer {
    private val formulaPrefixes = listOf('=', '+', '-', '@')

    fun sanitize(value: String?): String {
        val text = value.orEmpty()
        if (text.isEmpty()) return ""
        if (formulaPrefixes.contains(text.first())) {
            return "'" + text
        }
        return text
    }
}

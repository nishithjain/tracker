package com.example.dailymobilitytracker.data.export

object CsvWriter {
    fun encode(headers: List<String>, rows: List<Map<String, Any?>>): String {
        val builder = StringBuilder()
        // UTF-8 BOM for Excel
        builder.append('\uFEFF')
        builder.append(headers.joinToString(",") { escape(it) })
        builder.append("\r\n")
        rows.forEach { row ->
            builder.append(
                headers.joinToString(",") { key ->
                    escape(formatValue(row[key]))
                }
            )
            builder.append("\r\n")
        }
        return builder.toString()
    }

    fun formatValue(value: Any?): String = when (value) {
        null -> ""
        is Boolean -> if (value) "Yes" else "No"
        else -> CsvSanitizer.sanitize(value.toString())
    }

    fun escape(value: String): String {
        val needsQuotes = value.contains(',') ||
            value.contains('"') ||
            value.contains('\n') ||
            value.contains('\r')
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }
}

package com.example.dailymobilitytracker.domain

object IdGenerator {
    fun normalizeBase(name: String): String {
        val base = name.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        return base.ifBlank { "item" }.take(40)
    }

    fun uniqueId(name: String, existing: Set<String>): String {
        val base = normalizeBase(name)
        if (base !in existing) return base
        var suffix = 2
        while ("${base}_$suffix" in existing) {
            suffix++
        }
        return "${base}_$suffix"
    }
}

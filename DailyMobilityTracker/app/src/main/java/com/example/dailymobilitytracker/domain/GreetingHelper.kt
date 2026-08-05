package com.example.dailymobilitytracker.domain

import java.time.LocalDateTime

object GreetingHelper {
    fun greetingPrefix(now: LocalDateTime): String {
        val hour = now.hour
        return when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    fun greeting(personName: String, now: LocalDateTime): String {
        val prefix = greetingPrefix(now)
        val first = NameValidator.firstName(personName)
        return if (first.isBlank()) prefix else "$prefix, $first"
    }
}

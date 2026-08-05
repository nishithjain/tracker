package com.example.dailymobilitytracker.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class DateTimeProvider {
    fun now(): LocalDateTime = LocalDateTime.now(ZoneId.systemDefault())
    fun today(): LocalDate = now().toLocalDate()
    fun formatIsoDate(value: LocalDate): String = value.toString()
    fun formatDateTime(value: LocalDateTime): String = value.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
    fun formatFileTimestamp(value: LocalDateTime): String = value.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
}

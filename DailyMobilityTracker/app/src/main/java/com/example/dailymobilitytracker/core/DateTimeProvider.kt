package com.example.dailymobilitytracker.core

import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class DateTimeProvider(
    private val clock: Clock = Clock.systemDefaultZone()
) {
    fun zoneId(): ZoneId = clock.zone

    fun now(): LocalDateTime = LocalDateTime.now(clock)

    fun today(): LocalDate = LocalDate.now(clock)

    fun formatIsoDate(value: LocalDate): String = value.toString()

    fun formatDateTime(value: LocalDateTime): String =
        value.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))

    fun formatFileTimestamp(value: LocalDateTime): String =
        value.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
}

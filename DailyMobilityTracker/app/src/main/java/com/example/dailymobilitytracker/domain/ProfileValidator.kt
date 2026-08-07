package com.example.dailymobilitytracker.domain

import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.domain.model.Gender
import java.time.LocalDate
import java.time.Period

object ProfileValidator {
    private val MIN_DOB = LocalDate.of(1900, 1, 1)

    fun validateDateOfBirth(date: LocalDate?, today: LocalDate): Result<LocalDate?> {
        if (date == null) return Result.success(null)
        if (date.isAfter(today)) {
            return Result.failure(IllegalArgumentException("Date of birth cannot be in the future."))
        }
        if (date.isBefore(MIN_DOB)) {
            return Result.failure(IllegalArgumentException("Please select a valid date of birth."))
        }
        return Result.success(date)
    }

    fun validateGender(gender: Gender?): Result<Gender?> = Result.success(gender)
}

object AgeCalculator {
    fun years(dateOfBirth: LocalDate, today: LocalDate = LocalDate.now()): Int {
        if (dateOfBirth.isAfter(today)) return 0
        return Period.between(dateOfBirth, today).years
    }

    fun years(dateOfBirth: LocalDate, dateTimeProvider: DateTimeProvider): Int =
        years(dateOfBirth, dateTimeProvider.today())
}

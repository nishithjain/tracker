package com.example.dailymobilitytracker.domain

import java.time.LocalDate

object StreakCalculator {
    fun currentStreak(completedDates: Collection<LocalDate>, today: LocalDate): Int {
        val completed = completedDates.toSortedSet(reverseOrder())
        if (completed.isEmpty()) return 0

        val start = when {
            today in completed -> today
            today.minusDays(1) in completed -> today.minusDays(1)
            else -> return 0
        }

        var streak = 0
        var cursor = start
        while (cursor in completed) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun longestStreak(completedDates: Collection<LocalDate>): Int {
        val sorted = completedDates.toSortedSet()
        if (sorted.isEmpty()) return 0
        var longest = 1
        var current = 1
        var previous: LocalDate? = null
        for (day in sorted) {
            if (previous != null && day == previous.plusDays(1)) {
                current++
            } else {
                current = 1
            }
            longest = maxOf(longest, current)
            previous = day
        }
        return longest
    }
}

package com.example.dailymobilitytracker.domain

import com.example.dailymobilitytracker.core.DateTimeProvider
import java.time.LocalDate

enum class WorkoutDateMode {
    TODAY,
    PAST,
    FUTURE
}

interface WorkoutDatePolicy {
    fun isToday(date: LocalDate): Boolean
    fun dateMode(date: LocalDate): WorkoutDateMode

    /**
     * Whether workout *data* for [date] may be mutated.
     * Live countdown timers remain today-only via [canRunLiveTimer].
     */
    fun canEdit(date: LocalDate, allowNonTodayEditing: Boolean): Boolean

    fun canRunLiveTimer(date: LocalDate): Boolean = isToday(date)
}

class DefaultWorkoutDatePolicy(
    private val dateTimeProvider: DateTimeProvider
) : WorkoutDatePolicy {

    override fun isToday(date: LocalDate): Boolean = date == dateTimeProvider.today()

    override fun canEdit(date: LocalDate, allowNonTodayEditing: Boolean): Boolean =
        isToday(date) || allowNonTodayEditing

    override fun dateMode(date: LocalDate): WorkoutDateMode {
        val today = dateTimeProvider.today()
        return when {
            date == today -> WorkoutDateMode.TODAY
            date.isBefore(today) -> WorkoutDateMode.PAST
            else -> WorkoutDateMode.FUTURE
        }
    }

    companion object {
        const val READ_ONLY_MESSAGE =
            "Only today's workout can be edited. You can enable past and future editing in Settings."
        const val WRITE_REJECTED_MESSAGE =
            "Only today's workout can be edited. You can enable past and future editing in Settings."
        const val TIMER_REJECTED_MESSAGE =
            "Live exercise timers are available only for today's workout."
    }
}

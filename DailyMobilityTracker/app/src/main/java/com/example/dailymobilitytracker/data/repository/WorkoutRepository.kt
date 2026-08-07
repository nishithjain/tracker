package com.example.dailymobilitytracker.data.repository

import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.local.dao.ExerciseCompletionDao
import com.example.dailymobilitytracker.data.local.dao.WorkoutDayDao
import com.example.dailymobilitytracker.data.local.entity.ExerciseCompletionEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutDayEntity
import com.example.dailymobilitytracker.domain.DefaultWorkoutDatePolicy
import com.example.dailymobilitytracker.domain.WorkoutDatePolicy
import com.example.dailymobilitytracker.domain.settings.WorkoutEditingSettingsRepository
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class WorkoutRepository(
    private val workoutDayDao: WorkoutDayDao,
    private val exerciseCompletionDao: ExerciseCompletionDao,
    private val exerciseDefinitionRepository: ExerciseDefinitionRepository,
    private val workoutDatePolicy: WorkoutDatePolicy,
    private val workoutEditingSettings: WorkoutEditingSettingsRepository
) {
    fun getWorkoutDayFlow(date: LocalDate): Flow<WorkoutDayEntity?> = workoutDayDao.getDayFlow(date)
    suspend fun getWorkoutDay(date: LocalDate): WorkoutDayEntity? = workoutDayDao.getDay(date)
    suspend fun getWorkoutDayById(id: Long): WorkoutDayEntity? = workoutDayDao.getDayById(id)

    suspend fun insertWorkoutDay(day: WorkoutDayEntity): Long {
        ensureEditable(day.workoutDate)
        return workoutDayDao.insertDay(day)
    }

    suspend fun updateWorkoutDay(day: WorkoutDayEntity) {
        ensureEditable(day.workoutDate)
        workoutDayDao.updateDay(day)
    }

    suspend fun getAllDays(): List<WorkoutDayEntity> = workoutDayDao.getAllDays()
    fun getAllDaysFlow(): Flow<List<WorkoutDayEntity>> = workoutDayDao.getAllDaysFlow()
    suspend fun getDaysBetween(from: LocalDate, to: LocalDate): List<WorkoutDayEntity> =
        workoutDayDao.getDaysBetween(from, to)
    suspend fun countDaysBetween(from: LocalDate, to: LocalDate): Int =
        workoutDayDao.countDaysBetween(from, to)
    suspend fun countByStatus(status: String): Int = workoutDayDao.countByStatus(status)
    suspend fun countAll(): Int = workoutDayDao.countAll()
    suspend fun getLatestDay(): WorkoutDayEntity? = workoutDayDao.getLatestDay()
    suspend fun getDaysByStatus(status: String): List<WorkoutDayEntity> =
        workoutDayDao.getDaysByStatus(status)

    fun getCompletionsForDayFlow(dayId: Long): Flow<List<ExerciseCompletionEntity>> =
        exerciseCompletionDao.getCompletionsForDayFlow(dayId)

    suspend fun getCompletionsForDay(dayId: Long): List<ExerciseCompletionEntity> =
        exerciseCompletionDao.getCompletionsForDay(dayId)

    suspend fun getCompletion(dayId: Long, exerciseId: String): ExerciseCompletionEntity? =
        exerciseCompletionDao.getCompletion(dayId, exerciseId)

    suspend fun insertCompletionForDate(date: LocalDate, completion: ExerciseCompletionEntity): Long {
        ensureEditable(date)
        return exerciseCompletionDao.insertCompletion(completion)
    }

    suspend fun updateCompletionForDate(date: LocalDate, completion: ExerciseCompletionEntity) {
        ensureEditable(date)
        exerciseCompletionDao.updateCompletion(completion)
    }

    suspend fun deleteCompletionsByDay(dayId: Long) {
        val day = workoutDayDao.getDayById(dayId)
            ?: throw IllegalArgumentException("Workout day not found.")
        ensureEditable(day.workoutDate)
        exerciseCompletionDao.deleteByDay(dayId)
    }

    suspend fun getAllCompletions(): List<ExerciseCompletionEntity> =
        exerciseCompletionDao.getAllCompletions()

    fun getAllCompletionsFlow(): Flow<List<ExerciseCompletionEntity>> =
        exerciseCompletionDao.getAllCompletionsFlow()

    suspend fun canEdit(date: LocalDate): Boolean =
        workoutDatePolicy.canEdit(date, workoutEditingSettings.getAllowNonTodayEditing())

    suspend fun rejectIfNotEditable(date: LocalDate): Result.Error? {
        if (!canEdit(date)) {
            return Result.Error(DefaultWorkoutDatePolicy.WRITE_REJECTED_MESSAGE)
        }
        return null
    }

    private suspend fun ensureEditable(date: LocalDate) {
        if (!canEdit(date)) {
            throw IllegalStateException(DefaultWorkoutDatePolicy.WRITE_REJECTED_MESSAGE)
        }
    }
}

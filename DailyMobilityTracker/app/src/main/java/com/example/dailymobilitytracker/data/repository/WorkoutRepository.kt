package com.example.dailymobilitytracker.data.repository

import com.example.dailymobilitytracker.data.local.dao.ExerciseCompletionDao
import com.example.dailymobilitytracker.data.local.dao.WorkoutDayDao
import com.example.dailymobilitytracker.data.local.entity.ExerciseCompletionEntity
import com.example.dailymobilitytracker.data.local.entity.WorkoutDayEntity
import com.example.dailymobilitytracker.data.repository.ExerciseDefinitionRepository
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class WorkoutRepository(
    private val workoutDayDao: WorkoutDayDao,
    private val exerciseCompletionDao: ExerciseCompletionDao,
    private val exerciseDefinitionRepository: ExerciseDefinitionRepository
) {
    fun getWorkoutDayFlow(date: LocalDate): Flow<WorkoutDayEntity?> = workoutDayDao.getDayFlow(date)
    suspend fun getWorkoutDay(date: LocalDate): WorkoutDayEntity? = workoutDayDao.getDay(date)
    suspend fun getWorkoutDayById(id: Long): WorkoutDayEntity? = workoutDayDao.getDayById(id)
    suspend fun insertWorkoutDay(day: WorkoutDayEntity): Long = workoutDayDao.insertDay(day)
    suspend fun updateWorkoutDay(day: WorkoutDayEntity) = workoutDayDao.updateDay(day)
    suspend fun getAllDays(): List<WorkoutDayEntity> = workoutDayDao.getAllDays()
    fun getAllDaysFlow(): Flow<List<WorkoutDayEntity>> = workoutDayDao.getAllDaysFlow()
    suspend fun getDaysBetween(from: LocalDate, to: LocalDate): List<WorkoutDayEntity> = workoutDayDao.getDaysBetween(from, to)
    suspend fun countDaysBetween(from: LocalDate, to: LocalDate): Int = workoutDayDao.countDaysBetween(from, to)
    suspend fun countByStatus(status: String): Int = workoutDayDao.countByStatus(status)
    suspend fun countAll(): Int = workoutDayDao.countAll()
    suspend fun getLatestDay(): WorkoutDayEntity? = workoutDayDao.getLatestDay()
    suspend fun getDaysByStatus(status: String): List<WorkoutDayEntity> = workoutDayDao.getDaysByStatus(status)
    fun getCompletionsForDayFlow(dayId: Long): Flow<List<ExerciseCompletionEntity>> = exerciseCompletionDao.getCompletionsForDayFlow(dayId)
    suspend fun getCompletionsForDay(dayId: Long): List<ExerciseCompletionEntity> = exerciseCompletionDao.getCompletionsForDay(dayId)
    suspend fun getCompletion(dayId: Long, exerciseId: String): ExerciseCompletionEntity? = exerciseCompletionDao.getCompletion(dayId, exerciseId)
    suspend fun insertCompletion(completion: ExerciseCompletionEntity): Long = exerciseCompletionDao.insertCompletion(completion)
    suspend fun updateCompletion(completion: ExerciseCompletionEntity) = exerciseCompletionDao.updateCompletion(completion)
    suspend fun deleteCompletionsByDay(dayId: Long) = exerciseCompletionDao.deleteByDay(dayId)
    suspend fun getAllCompletions(): List<ExerciseCompletionEntity> = exerciseCompletionDao.getAllCompletions()
    fun getAllCompletionsFlow(): Flow<List<ExerciseCompletionEntity>> = exerciseCompletionDao.getAllCompletionsFlow()
}

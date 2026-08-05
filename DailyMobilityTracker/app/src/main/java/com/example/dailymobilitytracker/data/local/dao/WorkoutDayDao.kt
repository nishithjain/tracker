package com.example.dailymobilitytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.dailymobilitytracker.data.local.entity.WorkoutDayEntity
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface WorkoutDayDao {
    @Query("SELECT * FROM workout_days WHERE id = :id LIMIT 1")
    suspend fun getDayById(id: Long): WorkoutDayEntity?

    @Query("SELECT * FROM workout_days WHERE workoutDate = :date LIMIT 1")
    suspend fun getDay(date: LocalDate): WorkoutDayEntity?

    @Query("SELECT * FROM workout_days WHERE workoutDate = :date LIMIT 1")
    fun getDayFlow(date: LocalDate): Flow<WorkoutDayEntity?>

    @Query("SELECT * FROM workout_days ORDER BY workoutDate DESC")
    fun getAllDaysFlow(): Flow<List<WorkoutDayEntity>>

    @Query("SELECT * FROM workout_days ORDER BY workoutDate DESC")
    suspend fun getAllDays(): List<WorkoutDayEntity>

    @Insert
    suspend fun insertDay(day: WorkoutDayEntity): Long

    @Update
    suspend fun updateDay(day: WorkoutDayEntity)

    @Query("SELECT * FROM workout_days WHERE workoutDate BETWEEN :from AND :to ORDER BY workoutDate DESC")
    suspend fun getDaysBetween(from: LocalDate, to: LocalDate): List<WorkoutDayEntity>

    @Query("SELECT COUNT(*) FROM workout_days WHERE workoutDate BETWEEN :from AND :to")
    suspend fun countDaysBetween(from: LocalDate, to: LocalDate): Int

    @Query("SELECT COUNT(*) FROM workout_days WHERE status = :status")
    suspend fun countByStatus(status: String): Int

    @Query("SELECT COUNT(*) FROM workout_days")
    suspend fun countAll(): Int

    @Query("SELECT * FROM workout_days ORDER BY workoutDate DESC LIMIT 1")
    suspend fun getLatestDay(): WorkoutDayEntity?

    @Query("SELECT * FROM workout_days WHERE status = :status ORDER BY workoutDate DESC")
    suspend fun getDaysByStatus(status: String): List<WorkoutDayEntity>
}

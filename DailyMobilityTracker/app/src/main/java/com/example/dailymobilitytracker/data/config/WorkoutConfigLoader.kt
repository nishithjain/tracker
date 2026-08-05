package com.example.dailymobilitytracker.data.config

import android.content.res.AssetManager
import com.example.dailymobilitytracker.core.Result
import java.io.InputStreamReader

class WorkoutConfigLoader(private val assetManager: AssetManager) {
    fun loadConfig(): Result<WorkoutConfig> {
        return try {
            assetManager.open("workouts.json").use { inputStream ->
                val text = InputStreamReader(inputStream, Charsets.UTF_8).readText()
                Result.Success(WorkoutConfigJson.decode(text))
            }
        } catch (exception: Exception) {
            Result.Error("Unable to load workout configuration: ${exception.message}")
        }
    }

    fun loadConfigFromText(text: String): Result<WorkoutConfig> {
        return try {
            if (text.isBlank()) return Result.Error("The selected file is empty.")
            Result.Success(WorkoutConfigJson.decode(text))
        } catch (exception: Exception) {
            Result.Error("Unable to parse workout JSON: ${exception.message}")
        }
    }
}

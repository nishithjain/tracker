package com.example.dailymobilitytracker.data.config

import android.content.res.AssetManager
import kotlinx.serialization.json.Json
import java.io.InputStreamReader

class WorkoutConfigLoader(private val assetManager: AssetManager) {
    fun loadConfig(): Result<WorkoutConfig> {
        return try {
            assetManager.open("workouts.json").use { inputStream ->
                val text = InputStreamReader(inputStream).readText()
                val config = Json.decodeFromString(WorkoutConfig.serializer(), text)
                Result.Success(config)
            }
        } catch (exception: Exception) {
            Result.Error("Unable to load workout configuration: ${exception.message}")
        }
    }
}

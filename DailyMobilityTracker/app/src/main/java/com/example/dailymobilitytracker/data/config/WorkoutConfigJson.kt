package com.example.dailymobilitytracker.data.config

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object WorkoutConfigJson {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
        isLenient = true
        explicitNulls = true
    }

    fun encode(config: WorkoutConfig): String = json.encodeToString(config)

    fun decode(text: String): WorkoutConfig = json.decodeFromString(WorkoutConfig.serializer(), text)
}

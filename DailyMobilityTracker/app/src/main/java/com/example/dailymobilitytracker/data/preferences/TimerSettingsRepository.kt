package com.example.dailymobilitytracker.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.dailymobilitytracker.domain.settings.WorkoutEditingPreferences
import com.example.dailymobilitytracker.domain.settings.WorkoutEditingSettingsRepository
import com.example.dailymobilitytracker.domain.timer.PersistedTimerSession
import com.example.dailymobilitytracker.domain.timer.PreparationCountdownOption
import com.example.dailymobilitytracker.domain.timer.TimerSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.timerPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "timer_preferences"
)

/**
 * Application preferences stored in a single DataStore (`timer_preferences`).
 * Holds timer options and workout-editing preferences so a second DataStore is not created.
 */
class TimerSettingsRepository(
    context: Context,
    private val json: Json = Json { ignoreUnknownKeys = true }
) : WorkoutEditingSettingsRepository {
    private val dataStore = context.applicationContext.timerPreferencesDataStore

    val settingsFlow: Flow<TimerSettings> = dataStore.data.map { prefs ->
        TimerSettings(
            soundEnabled = prefs[Keys.SOUND] ?: true,
            vibrationEnabled = prefs[Keys.VIBRATION] ?: true,
            preparationCountdown = PreparationCountdownOption.entries
                .firstOrNull { it.seconds == (prefs[Keys.PREP_SECONDS] ?: 3) }
                ?: PreparationCountdownOption.THREE,
            sideTransitionSeconds = (prefs[Keys.SIDE_TRANSITION] ?: 3).coerceIn(1, 10),
            keepScreenAwake = prefs[Keys.KEEP_AWAKE] ?: true
        )
    }

    override val allowNonTodayEditing: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.ALLOW_NON_TODAY_EDITING] ?: false
    }

    override val preferences: Flow<WorkoutEditingPreferences> = allowNonTodayEditing.map {
        WorkoutEditingPreferences(allowNonTodayEditing = it)
    }

    suspend fun getSettings(): TimerSettings = settingsFlow.first()

    override suspend fun getAllowNonTodayEditing(): Boolean = allowNonTodayEditing.first()

    suspend fun setSoundEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SOUND] = enabled }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.VIBRATION] = enabled }
    }

    suspend fun setPreparationCountdown(option: PreparationCountdownOption) {
        dataStore.edit { it[Keys.PREP_SECONDS] = option.seconds }
    }

    suspend fun setSideTransitionSeconds(seconds: Int) {
        dataStore.edit { it[Keys.SIDE_TRANSITION] = seconds.coerceIn(1, 10) }
    }

    suspend fun setKeepScreenAwake(enabled: Boolean) {
        dataStore.edit { it[Keys.KEEP_AWAKE] = enabled }
    }

    override suspend fun setAllowNonTodayEditing(enabled: Boolean) {
        dataStore.edit { it[Keys.ALLOW_NON_TODAY_EDITING] = enabled }
    }

    suspend fun saveActiveSession(session: PersistedTimerSession?) {
        dataStore.edit { prefs ->
            if (session == null) {
                prefs.remove(Keys.ACTIVE_SESSION)
            } else {
                prefs[Keys.ACTIVE_SESSION] = json.encodeToString(session)
            }
        }
    }

    suspend fun loadActiveSession(): PersistedTimerSession? {
        val raw = dataStore.data.first()[Keys.ACTIVE_SESSION] ?: return null
        return runCatching { json.decodeFromString<PersistedTimerSession>(raw) }.getOrNull()
    }

    private object Keys {
        val SOUND = booleanPreferencesKey("timer_sound")
        val VIBRATION = booleanPreferencesKey("timer_vibration")
        val PREP_SECONDS = intPreferencesKey("timer_prep_seconds")
        val SIDE_TRANSITION = intPreferencesKey("timer_side_transition")
        val KEEP_AWAKE = booleanPreferencesKey("timer_keep_awake")
        val ACTIVE_SESSION = stringPreferencesKey("timer_active_session")
        val ALLOW_NON_TODAY_EDITING = booleanPreferencesKey("allow_non_today_workout_editing")
    }
}

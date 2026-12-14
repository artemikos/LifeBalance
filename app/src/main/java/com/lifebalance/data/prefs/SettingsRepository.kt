package com.lifebalance.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val goal: Int = 10_000,
    val name: String = "",
    val heightCm: Int? = null,
    val weightKg: Float? = null,
    /** Желаемое время отхода ко сну, минуты от полуночи. */
    val bedtimeMin: Int = 23 * 60,
    val sleepReminder: Boolean = true,
)

@Singleton
class SettingsRepository @Inject constructor(private val store: DataStore<Preferences>) {
    private object K {
        val THEME = stringPreferencesKey("theme")
        val GOAL = intPreferencesKey("goal")
        val NAME = stringPreferencesKey("name")
        val HEIGHT = intPreferencesKey("height")
        val WEIGHT = floatPreferencesKey("weight")
        val BEDTIME = intPreferencesKey("bedtime_min")
        val SLEEP_REMINDER = booleanPreferencesKey("sleep_reminder")
    }

    val settings: Flow<UserSettings> = store.data.map { p ->
        UserSettings(
            theme = runCatching { ThemeMode.valueOf(p[K.THEME] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            goal = p[K.GOAL] ?: 10_000,
            name = p[K.NAME] ?: "",
            heightCm = p[K.HEIGHT]?.takeIf { it > 0 },
            weightKg = p[K.WEIGHT]?.takeIf { it > 0f },
            bedtimeMin = p[K.BEDTIME] ?: (23 * 60),
            sleepReminder = p[K.SLEEP_REMINDER] ?: true,
        )
    }

    suspend fun setTheme(mode: ThemeMode) = store.edit { it[K.THEME] = mode.name }

    suspend fun setGoal(goal: Int) = store.edit { it[K.GOAL] = goal.coerceIn(500, 100_000) }

    suspend fun setBedtimeTarget(minutes: Int) = store.edit { it[K.BEDTIME] = minutes.coerceIn(0, 1439) }

    suspend fun setSleepReminder(on: Boolean) = store.edit { it[K.SLEEP_REMINDER] = on }

    suspend fun setProfile(name: String, heightCm: Int?, weightKg: Float?) = store.edit {
        it[K.NAME] = name.trim()
        if (heightCm != null) it[K.HEIGHT] = heightCm else it.remove(K.HEIGHT)
        if (weightKg != null) it[K.WEIGHT] = weightKg else it.remove(K.WEIGHT)
    }

    suspend fun clear() = store.edit { it.clear() }
}

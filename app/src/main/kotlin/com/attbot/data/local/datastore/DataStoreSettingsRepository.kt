package com.attbot.data.local.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.attbot.domain.model.ThemeMode
import com.attbot.domain.model.UserSettings
import com.attbot.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Preferences DataStore implementation of [SettingsRepository]. Missing keys fall back to
 * [UserSettings] defaults, so the very first emission is always a complete value.
 */
@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<UserSettings> = dataStore.data.map { prefs -> prefs.toSettings() }

    override suspend fun getSettings(): UserSettings = settings.first()

    override suspend fun updateSettings(transform: (UserSettings) -> UserSettings): UserSettings {
        var result: UserSettings? = null
        dataStore.edit { prefs ->
            val updated = transform(prefs.toSettings())
            prefs.write(updated)
            result = updated
        }
        return result ?: getSettings()
    }

    private fun Preferences.toSettings(): UserSettings {
        val defaults = UserSettings()
        val morningMinute = this[Keys.MORNING_MINUTE] ?: defaults.morningReminderMinuteOfDay
        val eveningMinute = this[Keys.EVENING_MINUTE] ?: defaults.eveningReminderMinuteOfDay
        return UserSettings(
            onboardingCompleted = this[Keys.ONBOARDING_COMPLETED] ?: defaults.onboardingCompleted,
            activeSemesterId = this[Keys.ACTIVE_SEMESTER_ID],
            selectedStateCode = this[Keys.SELECTED_STATE_CODE],
            morningReminderEnabled = this[Keys.MORNING_ENABLED] ?: defaults.morningReminderEnabled,
            morningReminderMinuteOfDay = morningMinute.coerceIn(0, UserSettings.MINUTES_PER_DAY - 1),
            eveningReminderEnabled = this[Keys.EVENING_ENABLED] ?: defaults.eveningReminderEnabled,
            eveningReminderMinuteOfDay = eveningMinute.coerceIn(0, UserSettings.MINUTES_PER_DAY - 1),
            notificationsAsked = this[Keys.NOTIFICATIONS_ASKED] ?: defaults.notificationsAsked,
            themeMode = this[Keys.THEME_MODE]?.let { raw ->
                ThemeMode.entries.firstOrNull { it.name == raw }
            } ?: defaults.themeMode,
        )
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.write(settings: UserSettings) {
        this[Keys.ONBOARDING_COMPLETED] = settings.onboardingCompleted
        val semesterId = settings.activeSemesterId
        if (semesterId == null) remove(Keys.ACTIVE_SEMESTER_ID) else this[Keys.ACTIVE_SEMESTER_ID] = semesterId
        val stateCode = settings.selectedStateCode
        if (stateCode == null) remove(Keys.SELECTED_STATE_CODE) else this[Keys.SELECTED_STATE_CODE] = stateCode
        this[Keys.MORNING_ENABLED] = settings.morningReminderEnabled
        this[Keys.MORNING_MINUTE] = settings.morningReminderMinuteOfDay
        this[Keys.EVENING_ENABLED] = settings.eveningReminderEnabled
        this[Keys.EVENING_MINUTE] = settings.eveningReminderMinuteOfDay
        this[Keys.NOTIFICATIONS_ASKED] = settings.notificationsAsked
        this[Keys.THEME_MODE] = settings.themeMode.name
    }

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ACTIVE_SEMESTER_ID = longPreferencesKey("active_semester_id")
        val SELECTED_STATE_CODE = stringPreferencesKey("selected_state_code")
        val MORNING_ENABLED = booleanPreferencesKey("morning_reminder_enabled")
        val MORNING_MINUTE = intPreferencesKey("morning_reminder_minute")
        val EVENING_ENABLED = booleanPreferencesKey("evening_reminder_enabled")
        val EVENING_MINUTE = intPreferencesKey("evening_reminder_minute")
        val NOTIFICATIONS_ASKED = booleanPreferencesKey("notifications_asked")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }
}

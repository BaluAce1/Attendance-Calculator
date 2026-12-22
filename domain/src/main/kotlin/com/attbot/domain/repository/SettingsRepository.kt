package com.attbot.domain.repository

import com.attbot.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow

/**
 * User-level settings. Backed by Preferences DataStore in the app module.
 * [settings] always emits a complete value, starting from [UserSettings] defaults.
 */
interface SettingsRepository {
    val settings: Flow<UserSettings>

    suspend fun getSettings(): UserSettings

    /** Atomically reads the current settings, applies [transform] and persists the result. */
    suspend fun updateSettings(transform: (UserSettings) -> UserSettings): UserSettings
}

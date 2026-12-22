package com.attbot.data.local.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.attbot.data.local.seed.HolidaySeedMarker
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * [HolidaySeedMarker] backed by the app's existing Preferences DataStore.
 *
 * The key is deliberately not part of [com.attbot.domain.model.UserSettings] and is never written
 * by [DataStoreSettingsRepository], so restoring settings cannot accidentally claim that the
 * bundled holidays are already seeded.
 */
@Singleton
class DataStoreHolidaySeedMarker @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : HolidaySeedMarker {

    override suspend fun seededVersion(): Int = dataStore.data.first()[KEY] ?: 0

    override suspend fun markSeeded(version: Int) {
        dataStore.edit { preferences -> preferences[KEY] = version }
    }

    override suspend fun reset() {
        dataStore.edit { preferences -> preferences.remove(KEY) }
    }

    private companion object {
        val KEY = intPreferencesKey("bundled_holiday_seed_version")
    }
}

package com.attbot.widget

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.attbot.domain.model.AttendanceLevel

/**
 * Serializes [WidgetUiState] into the widget's own Glance state (a Preferences DataStore keyed by
 * the Glance id).
 *
 * Why this exists: `GlanceAppWidget.update()` does not re-run `provideGlance` while a widget
 * session is alive — it only sends the session a state-change event. `provideGlance` therefore
 * writes the freshly loaded state here and reads it back through `currentState<Preferences>()`,
 * so an active session recomposes immediately after a Present/Absent tap instead of showing a
 * stale snapshot until the session times out.
 */
internal object WidgetStateCodec {

    const val VERSION = 1

    private val KEY_VERSION = intPreferencesKey("widget_state_version")
    private val KEY_HAS_SEMESTER = booleanPreferencesKey("has_semester")
    private val KEY_HAS_DATA = booleanPreferencesKey("has_data")
    private val KEY_GAUGE_FRACTION = floatPreferencesKey("gauge_fraction")
    private val KEY_TARGET_FRACTION = floatPreferencesKey("target_fraction")
    private val KEY_PERCENT_TEXT = stringPreferencesKey("percent_text")
    private val KEY_GAUGE_DESCRIPTION = stringPreferencesKey("gauge_description")
    private val KEY_LEVEL = stringPreferencesKey("level")
    private val KEY_COUNTS_TEXT = stringPreferencesKey("counts_text")
    private val KEY_TODAY_STATE = stringPreferencesKey("today_state")
    private val KEY_DELTA_TEXT = stringPreferencesKey("delta_text")
    private val KEY_DELTA_TONE = stringPreferencesKey("delta_tone")
    private val KEY_ACTION_SEMESTER_ID = longPreferencesKey("action_semester_id")
    private val KEY_ACTION_DATE_EPOCH_DAY = longPreferencesKey("action_date_epoch_day")
    private val KEY_EMPTY_MESSAGE = stringPreferencesKey("empty_message")

    fun write(target: MutablePreferences, state: WidgetUiState) {
        target[KEY_VERSION] = VERSION
        target[KEY_HAS_SEMESTER] = state.hasSemester
        target[KEY_HAS_DATA] = state.hasData
        target[KEY_GAUGE_FRACTION] = state.gaugeFraction
        target[KEY_TARGET_FRACTION] = state.targetFraction
        target[KEY_PERCENT_TEXT] = state.percentText
        target[KEY_GAUGE_DESCRIPTION] = state.gaugeDescription
        target[KEY_LEVEL] = state.level.name
        target[KEY_COUNTS_TEXT] = state.countsText
        target[KEY_TODAY_STATE] = state.todayState.name
        target.putOrRemove(KEY_DELTA_TEXT, state.deltaText)
        target.putOrRemove(KEY_DELTA_TONE, state.deltaTone?.name)
        target.putOrRemove(KEY_ACTION_SEMESTER_ID, state.actionSemesterId)
        target.putOrRemove(KEY_ACTION_DATE_EPOCH_DAY, state.actionDateEpochDay)
        target.putOrRemove(KEY_EMPTY_MESSAGE, state.emptyMessage)
    }

    /** Returns null when the state is missing, written by another version, or malformed. */
    fun read(preferences: Preferences): WidgetUiState? {
        if (preferences[KEY_VERSION] != VERSION) return null
        val todayState = preferences[KEY_TODAY_STATE]?.let(::todayStateOf) ?: return null
        val level = preferences[KEY_LEVEL]?.let(::levelOf) ?: return null
        val deltaToneRaw = preferences[KEY_DELTA_TONE]
        val deltaTone = if (deltaToneRaw == null) {
            null
        } else {
            deltaToneOf(deltaToneRaw) ?: return null
        }
        return WidgetUiState(
            hasSemester = preferences[KEY_HAS_SEMESTER] ?: return null,
            hasData = preferences[KEY_HAS_DATA] ?: return null,
            gaugeFraction = preferences[KEY_GAUGE_FRACTION] ?: return null,
            targetFraction = preferences[KEY_TARGET_FRACTION] ?: return null,
            percentText = preferences[KEY_PERCENT_TEXT] ?: return null,
            gaugeDescription = preferences[KEY_GAUGE_DESCRIPTION] ?: return null,
            level = level,
            countsText = preferences[KEY_COUNTS_TEXT] ?: return null,
            todayState = todayState,
            deltaText = preferences[KEY_DELTA_TEXT],
            deltaTone = deltaTone,
            actionSemesterId = preferences[KEY_ACTION_SEMESTER_ID],
            actionDateEpochDay = preferences[KEY_ACTION_DATE_EPOCH_DAY],
            emptyMessage = preferences[KEY_EMPTY_MESSAGE],
        )
    }

    private fun <T> MutablePreferences.putOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value == null) {
            remove(key)
        } else {
            this[key] = value
        }
    }

    private fun levelOf(name: String): AttendanceLevel? =
        AttendanceLevel.entries.firstOrNull { it.name == name }

    private fun todayStateOf(name: String): WidgetTodayState? =
        WidgetTodayState.entries.firstOrNull { it.name == name }

    private fun deltaToneOf(name: String): WidgetDeltaTone? =
        WidgetDeltaTone.entries.firstOrNull { it.name == name }
}

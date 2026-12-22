package com.attbot.widget

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.attbot.domain.model.AttendanceLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pure JVM tests for the Glance-state snapshot codec that fixes widget refresh timing. */
class WidgetStateCodecTest {

    private fun fullState() = WidgetUiState(
        hasSemester = true,
        hasData = true,
        gaugeFraction = 0.75f,
        targetFraction = 0.8f,
        percentText = "75.25%",
        gaugeDescription = "Attendance 75.25%",
        level = AttendanceLevel.AMBER,
        countsText = "30 / 40",
        todayState = WidgetTodayState.QUICK_ACTIONS,
        deltaText = "▲ +2.28%",
        deltaTone = WidgetDeltaTone.GAIN,
        actionSemesterId = 7L,
        actionDateEpochDay = 20_466L,
        emptyMessage = null,
    )

    @Test
    fun roundTripPreservesEveryField() {
        val original = fullState()
        val preferences = mutablePreferencesOf()
        WidgetStateCodec.write(preferences, original)

        assertEquals(original, WidgetStateCodec.read(preferences))
    }

    @Test
    fun roundTripPreservesNullableField() {
        val original = fullState().copy(
            hasData = false,
            gaugeFraction = 0f,
            targetFraction = 0f,
            percentText = "0%",
            gaugeDescription = "Attendance: no classes yet",
            level = AttendanceLevel.RED,
            countsText = "0 / 0",
            todayState = WidgetTodayState.NONE,
            deltaText = null,
            deltaTone = null,
            actionSemesterId = null,
            actionDateEpochDay = null,
            emptyMessage = null,
        )
        val preferences = mutablePreferencesOf()
        WidgetStateCodec.write(preferences, fullState())
        // Overwriting with nulls must remove the old keys instead of leaving stale values behind.
        WidgetStateCodec.write(preferences, original)

        assertEquals(original, WidgetStateCodec.read(preferences))
    }

    @Test
    fun emptyOrForeignVersionStateIsRejected() {
        assertNull(WidgetStateCodec.read(emptyPreferences()))

        val future = mutablePreferencesOf(intPreferencesKey("widget_state_version") to 99)
        assertNull(WidgetStateCodec.read(future))
    }

    @Test
    fun malformedStoredValuesFallBackToNull() {
        val preferences = mutablePreferencesOf()
        WidgetStateCodec.write(preferences, fullState())
        preferences[androidx.datastore.preferences.core.stringPreferencesKey("level")] = "PURPLE"

        assertNull(WidgetStateCodec.read(preferences))
    }
}

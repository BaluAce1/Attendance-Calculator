package com.attbot.ui.settings

import com.attbot.domain.model.UserSettings
import com.attbot.reminders.ReminderKind
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure formatting and banner/status rules for the Settings screen. */
class SettingsStateFactoryTest {

    @Test
    fun `opt-in false shows off state regardless of default toggle values`() {
        val state = SettingsStateFactory.build(
            settings = UserSettings(),
            semesterName = "Semester 5",
            notificationsAllowed = true,
            widgetPinSupported = true,
        )
        assertFalse(state.remindersOptedIn)
        assertEquals("Off", state.reminderStatusChip)
        assertFalse(state.showPermissionBanner)
        assertEquals("AttBot · Semester 5", state.subtitle)
        assertEquals("8:00 AM", state.morningTimeText)
        assertEquals("6:30 PM", state.eveningTimeText)
        assertTrue(state.widgetPinSupported)
        assertEquals("Add widget", state.widgetButtonLabel)
    }

    @Test
    fun `opted in with permission is on and hides the banner`() {
        val state = SettingsStateFactory.build(
            settings = UserSettings(notificationsAsked = true),
            semesterName = "",
            notificationsAllowed = true,
            widgetPinSupported = false,
        )
        assertEquals("On", state.reminderStatusChip)
        assertFalse(state.showPermissionBanner)
        assertEquals("AttBot · Settings", state.subtitle)
        assertFalse(state.widgetPinSupported)
        assertEquals("", state.widgetButtonLabel)
        assertTrue(state.widgetHint.contains("Long-press"))
    }

    @Test
    fun `blocked permission with any enabled reminder shows banner and blocked chip`() {
        val state = SettingsStateFactory.build(
            settings = UserSettings(notificationsAsked = true),
            semesterName = "Semester 5",
            notificationsAllowed = false,
            widgetPinSupported = true,
        )
        assertEquals("Blocked", state.reminderStatusChip)
        assertTrue(state.showPermissionBanner)
    }

    @Test
    fun `both toggles off shows paused and no permission banner`() {
        val state = SettingsStateFactory.build(
            settings = UserSettings(
                notificationsAsked = true,
                morningReminderEnabled = false,
                eveningReminderEnabled = false,
            ),
            semesterName = "Semester 5",
            notificationsAllowed = false,
            widgetPinSupported = true,
        )
        assertEquals("Paused", state.reminderStatusChip)
        assertFalse(state.showPermissionBanner)
    }

    @Test
    fun `time formatting follows the locale and wraps within a day`() {
        assertEquals("8:00 AM", SettingsStateFactory.formatTime(480, Locale.US))
        assertEquals("6:30 PM", SettingsStateFactory.formatTime(1110, Locale.US))
        assertEquals("12:00 AM", SettingsStateFactory.formatTime(0, Locale.US))
        assertEquals("12:05 PM", SettingsStateFactory.formatTime(725, Locale.US))
        assertEquals("11:55 PM", SettingsStateFactory.formatTime(1435, Locale.US))
    }

    @Test
    fun `time dialog snaps to five minutes and steps wrap`() {
        // Nearest 5 minutes: :32 -> :30, :33 -> :35, :58 wraps to the next hour.
        val roundedDown = SettingsStateFactory.timeDialog(ReminderKind.MORNING, 8 * 60 + 32)
        assertEquals(8, roundedDown.hour)
        assertEquals(30, roundedDown.minute)
        assertEquals("8:30 AM", roundedDown.timeText)

        val roundedUp = SettingsStateFactory.timeDialog(ReminderKind.MORNING, 8 * 60 + 33)
        assertEquals(8, roundedUp.hour)
        assertEquals(35, roundedUp.minute)
        assertEquals("8:35 AM", roundedUp.timeText)

        val wrapped = SettingsStateFactory.timeDialog(ReminderKind.MORNING, 23 * 60 + 58)
        assertEquals(0, wrapped.hour)
        assertEquals(0, wrapped.minute)
        assertEquals("12:00 AM", wrapped.timeText)

        val dialog = SettingsStateFactory.timeDialog(ReminderKind.MORNING, 8 * 60 + 35)
        assertEquals("Morning reminder time", dialog.title)
        assertEquals(8, dialog.hour)
        assertEquals(35, dialog.minute)
        assertEquals("8:35 AM", dialog.timeText)
        assertTrue(dialog.subtitle.contains("conducted class days"))

        val evening = SettingsStateFactory.timeDialog(ReminderKind.EVENING, 18 * 60 + 30)
        assertEquals("Evening reminder time", evening.title)
        assertEquals(18, evening.hour)
        assertEquals(30, evening.minute)
        assertTrue(evening.subtitle.contains("still unmarked"))

        assertEquals(0, SettingsStateFactory.adjustHour(23, 1))
        assertEquals(23, SettingsStateFactory.adjustHour(0, -1))
        assertEquals(0, SettingsStateFactory.adjustMinute(55, 1))
        assertEquals(55, SettingsStateFactory.adjustMinute(0, -1))

        val updated = SettingsStateFactory.timeDialogAfter(dialog, 23, 55)
        assertEquals("11:55 PM", updated.timeText)
        assertEquals(23, updated.hour)
        assertEquals(55, updated.minute)
    }
}

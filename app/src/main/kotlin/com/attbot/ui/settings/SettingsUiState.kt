package com.attbot.ui.settings

import com.attbot.domain.model.UserSettings
import com.attbot.reminders.ReminderKind
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Immutable, fully formatted Settings screen state. Everything the composable shows (times, chip
 * labels, hints, banner visibility) is decided here so the screen contains layout only.
 */
data class SettingsUiState(
    val subtitle: String,
    val remindersOptedIn: Boolean,
    val reminderStatusChip: String,
    val morningEnabled: Boolean,
    val morningTimeText: String,
    val eveningEnabled: Boolean,
    val eveningTimeText: String,
    val notificationsAllowed: Boolean,
    val showPermissionBanner: Boolean,
    val widgetPinSupported: Boolean,
    val widgetButtonLabel: String,
    val widgetHint: String,
    val morningChipDescription: String,
    val eveningChipDescription: String,
)

/** State of the hand-drawn hour/minute editor dialog for one reminder time. */
data class ReminderTimeDialogUi(
    val kind: ReminderKind,
    val title: String,
    val timeText: String,
    val hour: Int,
    val minute: Int,
) {
    val subtitle: String
        get() = when (kind) {
            ReminderKind.MORNING -> "Only fires on conducted class days."
            ReminderKind.EVENING -> "Only fires when today is a conducted class day still unmarked."
        }
}

object SettingsStateFactory {

    fun build(
        settings: UserSettings,
        semesterName: String,
        notificationsAllowed: Boolean,
        widgetPinSupported: Boolean,
    ): SettingsUiState {
        val optedIn = settings.notificationsAsked
        val anyEnabled = settings.morningReminderEnabled || settings.eveningReminderEnabled
        val statusChip = when {
            !optedIn -> "Off"
            !anyEnabled -> "Paused"
            !notificationsAllowed -> "Blocked"
            else -> "On"
        }
        return SettingsUiState(
            subtitle = if (semesterName.isBlank()) "AttBot · Settings" else "AttBot · $semesterName",
            remindersOptedIn = optedIn,
            reminderStatusChip = statusChip,
            morningEnabled = settings.morningReminderEnabled,
            morningTimeText = formatTime(settings.morningReminderMinuteOfDay),
            eveningEnabled = settings.eveningReminderEnabled,
            eveningTimeText = formatTime(settings.eveningReminderMinuteOfDay),
            notificationsAllowed = notificationsAllowed,
            showPermissionBanner = optedIn && anyEnabled && !notificationsAllowed,
            widgetPinSupported = widgetPinSupported,
            widgetButtonLabel = if (widgetPinSupported) "Add widget" else "",
            widgetHint = if (widgetPinSupported) {
                "Pin AttBot for a glanceable gauge and one-tap marks."
            } else {
                "Long-press your home screen, open Widgets, then drag AttBot onto it."
            },
            morningChipDescription = "Change morning reminder time, currently ${formatTime(settings.morningReminderMinuteOfDay)}",
            eveningChipDescription = "Change evening reminder time, currently ${formatTime(settings.eveningReminderMinuteOfDay)}",
        )
    }

    fun formatTime(minuteOfDay: Int): String = formatTime(minuteOfDay, Locale.getDefault())

    fun formatTime(minuteOfDay: Int, locale: Locale): String {
        val normalized = ((minuteOfDay % UserSettings.MINUTES_PER_DAY) + UserSettings.MINUTES_PER_DAY) %
            UserSettings.MINUTES_PER_DAY
        val time = LocalTime.of(normalized / 60, normalized % 60)
        return DateTimeFormatter.ofPattern("h:mm a", locale).format(time)
    }

    /** Rounds to the nearest 5 minutes because the editor steps minutes in 5-minute increments. */
    fun timeDialog(kind: ReminderKind, minuteOfDay: Int): ReminderTimeDialogUi {
        val normalized = ((minuteOfDay % UserSettings.MINUTES_PER_DAY) + UserSettings.MINUTES_PER_DAY) %
            UserSettings.MINUTES_PER_DAY
        val snapped = ((normalized + 2) / 5) * 5
        val hour = (snapped / 60) % 24
        val minute = snapped % 60
        return ReminderTimeDialogUi(
            kind = kind,
            title = when (kind) {
                ReminderKind.MORNING -> "Morning reminder time"
                ReminderKind.EVENING -> "Evening reminder time"
            },
            timeText = formatTime(hour * 60 + minute),
            hour = hour,
            minute = minute,
        )
    }

    fun adjustHour(hour: Int, delta: Int): Int = ((hour + delta) % 24 + 24) % 24

    fun adjustMinute(minute: Int, delta: Int): Int = ((minute + delta * 5) % 60 + 60) % 60

    fun timeDialogAfter(
        dialog: ReminderTimeDialogUi,
        hour: Int,
        minute: Int,
    ): ReminderTimeDialogUi = dialog.copy(
        hour = hour,
        minute = minute,
        timeText = formatTime(hour * 60 + minute),
    )
}

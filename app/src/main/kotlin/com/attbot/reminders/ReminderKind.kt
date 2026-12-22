package com.attbot.reminders

import com.attbot.domain.model.UserSettings

/** The two daily reminders. Both are independent, opt-in and individually toggleable. */
enum class ReminderKind(val storageKey: String) {
    MORNING("morning"),
    EVENING("evening");

    fun isEnabled(settings: UserSettings): Boolean = when (this) {
        MORNING -> settings.morningReminderEnabled
        EVENING -> settings.eveningReminderEnabled
    }

    fun minuteOfDay(settings: UserSettings): Int = when (this) {
        MORNING -> settings.morningReminderMinuteOfDay
        EVENING -> settings.eveningReminderMinuteOfDay
    }

    fun withEnabled(settings: UserSettings, enabled: Boolean): UserSettings = when (this) {
        MORNING -> settings.copy(morningReminderEnabled = enabled)
        EVENING -> settings.copy(eveningReminderEnabled = enabled)
    }

    fun withMinuteOfDay(settings: UserSettings, minuteOfDay: Int): UserSettings = when (this) {
        MORNING -> settings.copy(morningReminderMinuteOfDay = minuteOfDay)
        EVENING -> settings.copy(eveningReminderMinuteOfDay = minuteOfDay)
    }

    companion object {
        fun fromKey(key: String?): ReminderKind? = entries.firstOrNull { it.storageKey == key }
    }
}

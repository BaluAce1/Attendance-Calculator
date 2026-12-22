package com.attbot.domain.model

/** Theme preference. v1 defaults to following the system (dark mode is fully supported). */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * User-level settings that are not tied to a single semester.
 *
 * Reminder times are stored as minutes since local midnight to keep persistence trivial and
 * timezone-proof. Defaults: morning 08:00, evening 18:30.
 */
data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val activeSemesterId: Long? = null,
    val selectedStateCode: String? = null,
    val morningReminderEnabled: Boolean = true,
    val morningReminderMinuteOfDay: Int = DEFAULT_MORNING_MINUTE_OF_DAY,
    val eveningReminderEnabled: Boolean = true,
    val eveningReminderMinuteOfDay: Int = DEFAULT_EVENING_MINUTE_OF_DAY,
    val notificationsAsked: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
) {
    init {
        require(morningReminderMinuteOfDay in 0 until MINUTES_PER_DAY) {
            "Morning reminder minute of day out of range: $morningReminderMinuteOfDay"
        }
        require(eveningReminderMinuteOfDay in 0 until MINUTES_PER_DAY) {
            "Evening reminder minute of day out of range: $eveningReminderMinuteOfDay"
        }
    }

    companion object {
        const val MINUTES_PER_DAY = 24 * 60
        const val DEFAULT_MORNING_MINUTE_OF_DAY = 8 * 60 // 08:00
        const val DEFAULT_EVENING_MINUTE_OF_DAY = 18 * 60 + 30 // 18:30
    }
}

package com.attbot.reminders

import com.attbot.domain.model.UserSettings
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Pure wall-clock math for the daily reminders. Kept free of Android / WorkManager APIs so the
 * next-trigger rule (including the "now is exactly the trigger time -> tomorrow" edge) is JVM
 * tested directly.
 */
object ReminderSchedule {

    /**
     * Next instant strictly after [now] at [minuteOfDay] local time in [zone]. If today's time is
     * still ahead it is used; otherwise (equal or past) the next local day is used.
     */
    fun nextTrigger(now: Instant, minuteOfDay: Int, zone: ZoneId): Instant {
        require(minuteOfDay in 0 until UserSettings.MINUTES_PER_DAY) {
            "Reminder minute of day out of range: $minuteOfDay"
        }
        val localDate = now.atZone(zone).toLocalDate()
        // Resolve the wall-clock local time on each date (not start-of-day + absolute minutes) so
        // a DST transition keeps the reminder at the same local clock time.
        val minute = minuteOfDay % 60
        val hour = minuteOfDay / 60
        val todayTrigger = localDate.atTime(hour, minute).atZone(zone).toInstant()
        if (todayTrigger.isAfter(now)) return todayTrigger
        return localDate.plusDays(1).atTime(hour, minute).atZone(zone).toInstant()
    }

    /** Positive delay in milliseconds from [now] until [nextTrigger]. */
    fun nextTriggerDelayMillis(now: Instant, minuteOfDay: Int, zone: ZoneId): Long =
        Duration.between(now, nextTrigger(now, minuteOfDay, zone)).toMillis().coerceAtLeast(0L)
}

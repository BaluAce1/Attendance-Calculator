package com.attbot.reminders

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure wall-clock trigger math for the daily reminders (no Android / WorkManager). */
class ReminderScheduleTest {

    private val kolkata = ZoneId.of("Asia/Kolkata") // UTC+05:30, no DST

    @Test
    fun `next trigger uses today when the time is still ahead`() {
        // 07:30 IST on 12 Jan 2026.
        val now = Instant.parse("2026-01-12T02:00:00Z")
        val trigger = ReminderSchedule.nextTrigger(now, minuteOfDay = 8 * 60, zone = kolkata)
        // 08:00 IST = 02:30Z.
        assertEquals(Instant.parse("2026-01-12T02:30:00Z"), trigger)
        assertEquals(30 * 60 * 1000L, ReminderSchedule.nextTriggerDelayMillis(now, 8 * 60, kolkata))
    }

    @Test
    fun `next trigger rolls to tomorrow when today's time has passed`() {
        // 18:45 IST on 12 Jan 2026, evening reminder at 18:30.
        val now = Instant.parse("2026-01-12T13:15:00Z")
        val trigger = ReminderSchedule.nextTrigger(now, minuteOfDay = 18 * 60 + 30, zone = kolkata)
        assertEquals(Instant.parse("2026-01-13T13:00:00Z"), trigger)
        assertEquals(23 * 60 + 45, (ReminderSchedule.nextTriggerDelayMillis(now, 18 * 60 + 30, kolkata) / 60000L).toInt())
    }

    @Test
    fun `exactly at the trigger time schedules tomorrow not now`() {
        val now = Instant.parse("2026-01-12T02:30:00Z") // 08:00 IST exactly
        val trigger = ReminderSchedule.nextTrigger(now, minuteOfDay = 8 * 60, zone = kolkata)
        assertEquals(Instant.parse("2026-01-13T02:30:00Z"), trigger)
        assertTrue(ReminderSchedule.nextTriggerDelayMillis(now, 8 * 60, kolkata) == 24 * 60 * 60 * 1000L)
    }

    @Test
    fun `midnight minute zero schedules start of day`() {
        val now = Instant.parse("2026-01-12T18:00:00Z") // 23:30 IST on 12 Jan
        val trigger = ReminderSchedule.nextTrigger(now, minuteOfDay = 0, zone = kolkata)
        assertEquals(Instant.parse("2026-01-12T18:30:00Z"), trigger) // 00:00 IST on 13 Jan
        assertEquals(30 * 60 * 1000L, ReminderSchedule.nextTriggerDelayMillis(now, 0, kolkata))
    }

    @Test
    fun `spring forward DST keeps the local wall-clock trigger time`() {
        val newYork = ZoneId.of("America/New_York")
        // 2026-03-08 01:00 EST (clocks jump 02:00 -> 03:00 at 07:00Z).
        val now = Instant.parse("2026-03-08T06:00:00Z")
        // 03:30 local is already EDT (UTC-4) => 07:30Z.
        val trigger = ReminderSchedule.nextTrigger(now, minuteOfDay = 3 * 60 + 30, zone = newYork)
        assertEquals(Instant.parse("2026-03-08T07:30:00Z"), trigger)
    }

    @Test
    fun `delay crosses month and year boundaries`() {
        val now = Instant.parse("2026-12-31T20:00:00Z") // 01:30 IST on 1 Jan 2027
        val trigger = ReminderSchedule.nextTrigger(now, minuteOfDay = 8 * 60, zone = kolkata)
        // 08:00 IST on 1 Jan 2027 = 02:30Z.
        assertEquals(Instant.parse("2027-01-01T02:30:00Z"), trigger)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `invalid minute of day is rejected`() {
        ReminderSchedule.nextTrigger(
            Instant.parse("2026-01-12T02:00:00Z"),
            minuteOfDay = 24 * 60,
            zone = kolkata,
        )
    }
}

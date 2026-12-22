package com.attbot.reminders

import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure notification content + eligibility rules for the morning and evening reminders. */
class ReminderStateFactoryTest {

    private val today = LocalDate.of(2026, 1, 12) // Monday
    private val now = Instant.parse("2026-01-12T02:30:00Z")
    private val workingDays = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
    )

    private fun semester(
        mode: TrackingMode = TrackingMode.DAY_WISE,
        periodsPerDay: Int = 6,
        start: LocalDate = LocalDate.of(2026, 1, 5),
        end: LocalDate = LocalDate.of(2026, 1, 31),
        openingAttended: Int = 3,
        openingConducted: Int = 4,
        target: Double = 75.0,
    ) = Semester(
        id = 42L,
        name = "Semester 5",
        startDate = start,
        endDate = end,
        isActive = true,
        trackingMode = mode,
        periodsPerDayDefault = if (mode == TrackingMode.DAY_WISE) 1 else periodsPerDay,
        usesWeeklyTimetable = false,
        targetPercentage = target,
        workingDays = workingDays,
        createdAt = now,
        openingAttendedPeriods = openingAttended,
        openingConductedPeriods = openingConducted,
    )

    private fun decide(
        kind: ReminderKind,
        semester: Semester? = semester(),
        records: List<AttendanceRecord> = emptyList(),
        holidays: Set<LocalDate> = emptySet(),
        date: LocalDate = today,
    ): ReminderDecision? = ReminderStateFactory.decide(
        kind = kind,
        semester = semester,
        timetable = null,
        records = records,
        enabledHolidayDates = holidays,
        today = date,
        now = now,
    )

    @Test
    fun `no active semester means no reminder`() {
        assertNull(decide(ReminderKind.MORNING, semester = null))
        assertNull(decide(ReminderKind.EVENING, semester = null))
    }

    @Test
    fun `morning on a conducted unmarked day has quick actions and day-wise copy`() {
        val decision = decide(ReminderKind.MORNING)
        assertNotNull(decision)
        decision!!
        assertEquals(ReminderKind.MORNING, decision.kind)
        assertEquals("Class today", decision.title)
        assertEquals(
            "You're at 75.00% (3 / 4 days attended). Mark present, absent or no class right from this reminder.",
            decision.body,
        )
        assertTrue(decision.showQuickActions)
        assertEquals(42L, decision.semesterId)
        assertEquals(today.toEpochDay(), decision.dateEpochDay)
    }

    @Test
    fun `morning period-wise copy uses periods and planned count`() {
        val six = decide(ReminderKind.MORNING, semester = semester(TrackingMode.PERIOD_WISE, 6, openingAttended = 30, openingConducted = 40))
        assertEquals("6 periods today", six!!.title)
        assertEquals(
            "You're at 75.00% (30 / 40 periods attended). Mark present, absent or no class right from this reminder.",
            six.body,
        )
        assertEquals(42L, six.semesterId)

        val one = decide(
            ReminderKind.MORNING,
            semester = semester(TrackingMode.PERIOD_WISE, 1, openingAttended = 3, openingConducted = 4),
        )
        assertEquals("1 period today", one!!.title)
    }

    @Test
    fun `morning still fires on an already marked class day but without quick actions`() {
        val present = decide(
            ReminderKind.MORNING,
            semester = semester(TrackingMode.PERIOD_WISE),
            records = listOf(
                AttendanceRecord.present(42L, today, periodsTotal = 6, updatedAt = now),
            ),
        )
        assertEquals("6 periods today", present!!.title)
        assertFalse(present.showQuickActions)
        assertEquals(
            "Today is marked present. You're at 90.00% (9 / 10 periods attended).",
            present.body,
        )

        val absent = decide(
            ReminderKind.MORNING,
            semester = semester(TrackingMode.PERIOD_WISE, openingAttended = 30, openingConducted = 40),
            records = listOf(AttendanceRecord.absent(42L, today, periodsTotal = 6, updatedAt = now)),
        )
        assertFalse(absent!!.showQuickActions)
        assertTrue(absent.body.contains("Today is marked absent."))
    }

    @Test
    fun `already included day counts as handled for reminders without quick actions`() {
        val marker = listOf(AttendanceRecord.alreadyIncluded(42L, today, now))
        val morning = decide(ReminderKind.MORNING, records = marker)
        assertNotNull(morning)
        assertEquals("Class today", morning!!.title)
        assertFalse(morning.showQuickActions)
        assertTrue(morning.body.contains("already included in your opening totals"))
        // Totals are only the opening balance; the marker contributes no periods.
        assertEquals(
            "Today is already included in your opening totals. You're at 75.00% (3 / 4 days attended).",
            morning.body,
        )
        // Evening only fires while today is still unmarked.
        assertNull(decide(ReminderKind.EVENING, records = marker))
    }

    @Test
    fun `morning is suppressed on holidays weekends no-class days and outside semester`() {
        assertNull(decide(ReminderKind.MORNING, holidays = setOf(today)))

        val noClass = decide(
            ReminderKind.MORNING,
            records = listOf(AttendanceRecord.noClass(42L, today, updatedAt = now)),
        )
        assertNull(noClass)

        val sunday = LocalDate.of(2026, 1, 11)
        assertNull(decide(ReminderKind.MORNING, date = sunday))
        assertNull(decide(ReminderKind.MORNING, date = LocalDate.of(2026, 1, 2)))
        assertNull(decide(ReminderKind.MORNING, date = LocalDate.of(2026, 2, 2)))
    }

    @Test
    fun `evening fires only while today is still unmarked`() {
        val unmarked = decide(ReminderKind.EVENING)
        assertEquals("Still unmarked for today", unmarked!!.title)
        assertTrue(unmarked.showQuickActions)
        assertEquals(
            "Today's class hasn't been marked yet. You're at 75.00% (3 / 4 days attended).",
            unmarked.body,
        )

        val periodWise = decide(
            ReminderKind.EVENING,
            semester = semester(TrackingMode.PERIOD_WISE, 6, openingAttended = 30, openingConducted = 40),
        )
        assertEquals("Still unmarked for today", periodWise!!.title)
        assertEquals(
            "Today's 6 periods haven't been marked yet. You're at 75.00% (30 / 40 periods attended).",
            periodWise.body,
        )

        assertNull(
            decide(
                ReminderKind.EVENING,
                records = listOf(AttendanceRecord.present(42L, today, periodsTotal = 1, updatedAt = now)),
            ),
        )
        assertNull(
            decide(
                ReminderKind.EVENING,
                records = listOf(AttendanceRecord.absent(42L, today, periodsTotal = 1, updatedAt = now)),
            ),
        )
    }

    @Test
    fun `evening is suppressed on non-conducted days`() {
        assertNull(decide(ReminderKind.EVENING, holidays = setOf(today)))
        assertNull(decide(ReminderKind.EVENING, date = LocalDate.of(2026, 1, 11)))
        assertNull(
            decide(
                ReminderKind.EVENING,
                records = listOf(AttendanceRecord.noClass(42L, today, updatedAt = now)),
            ),
        )
    }

    @Test
    fun `day-wise partial absence counts as present marker`() {
        val decision = decide(
            ReminderKind.EVENING,
            records = listOf(AttendanceRecord.present(42L, today, periodsTotal = 1, periodsPresent = 1, updatedAt = now)),
        )
        assertNull(decision)
    }
}

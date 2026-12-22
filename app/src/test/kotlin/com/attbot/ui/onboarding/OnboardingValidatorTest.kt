package com.attbot.ui.onboarding

import com.attbot.domain.model.TrackingMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM tests for onboarding validation + period/day conversion rules:
 * - day-wise always converts to periodsPerDayDefault = 1 and no timetable,
 * - period-wise stores the fixed periods/day when the weekly timetable is off,
 * - weekly timetable persists only working weekdays, keeps 0 as "no class" and drops non-working days,
 * - invalid forms produce readable errors instead of throwing.
 */
class OnboardingValidatorTest {

    private val now = Instant.parse("2026-01-05T08:00:00Z")
    private val today = LocalDate.of(2026, 1, 5)
    private val base = OnboardingUiState.initial(today)

    private fun valid(state: OnboardingUiState = base): OnboardingDraft {
        val result = OnboardingValidator.validate(state, now)
        assertTrue("Expected valid, got $result", result is OnboardingValidation.Valid)
        return (result as OnboardingValidation.Valid).draft
    }

    @Test
    fun `default form is valid and builds a period-wise semester with fixed periods`() {
        val draft = valid()
        val semester = draft.semester
        assertEquals("Semester 1", semester.name)
        assertEquals(TrackingMode.PERIOD_WISE, semester.trackingMode)
        assertEquals(6, semester.periodsPerDayDefault)
        assertFalse(semester.usesWeeklyTimetable)
        assertEquals(75.0, semester.targetPercentage, 0.0)
        assertEquals(today, semester.startDate)
        assertEquals(today.plusDays(120), semester.endDate)
        assertTrue(semester.isActive)
        assertEquals(0, semester.openingAttendedPeriods)
        assertEquals(0, semester.openingConductedPeriods)
        assertTrue(DayOfWeek.SUNDAY !in semester.workingDays)
        assertEquals(6, semester.workingDays.size)
        assertTrue(draft.timetable.periodsByDay.isEmpty())
        // 1 day = 1 canonical period in day-wise; in period-wise the nominal day is 6 periods.
        assertEquals(6, semester.nominalPeriodsPerDay)
    }

    @Test
    fun `day-wise conversion forces one period per day and no timetable`() {
        val draft = valid(
            base.copy(
                trackingMode = TrackingMode.DAY_WISE,
                periodsPerDay = 8,
                usesWeeklyTimetable = true,
                timetable = mapOf(DayOfWeek.MONDAY to 4),
                openingAttendedText = "12",
                openingConductedText = "15",
            ),
        )
        val semester = draft.semester
        assertEquals(TrackingMode.DAY_WISE, semester.trackingMode)
        assertEquals(1, semester.periodsPerDayDefault)
        assertEquals(1, semester.nominalPeriodsPerDay)
        assertFalse(semester.usesWeeklyTimetable)
        assertTrue(draft.timetable.periodsByDay.isEmpty())
        // Opening balance is stored as entered (days in day-wise mode).
        assertEquals(12, semester.openingAttendedPeriods)
        assertEquals(15, semester.openingConductedPeriods)
    }

    @Test
    fun `period-wise weekly timetable converts only working days and keeps zero as no class`() {
        val state = base.copy(
            periodsPerDay = 6,
            usesWeeklyTimetable = true,
            workingDays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.SATURDAY),
            timetable = mapOf(
                DayOfWeek.MONDAY to 6,
                DayOfWeek.TUESDAY to 5,
                DayOfWeek.SATURDAY to 0, // explicitly no class on Saturday
                DayOfWeek.SUNDAY to 3, // not a working day -> dropped
            ),
        )
        val draft = valid(state)
        assertTrue(draft.semester.usesWeeklyTimetable)
        assertEquals(6, draft.semester.periodsPerDayDefault)
        assertEquals(
            mapOf(DayOfWeek.MONDAY to 6, DayOfWeek.TUESDAY to 5, DayOfWeek.SATURDAY to 0),
            draft.timetable.periodsByDay,
        )
        // A weekly timetable with periodsPerDayDefault = 6 means the nominal display day is still 6 periods.
        assertEquals(6, draft.semester.nominalPeriodsPerDay)
    }

    @Test
    fun `weekly timetable fills missing working days from the fixed default`() {
        val state = base.copy(
            periodsPerDay = 5,
            usesWeeklyTimetable = true,
            workingDays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            timetable = mapOf(DayOfWeek.MONDAY to 7), // Friday missing -> falls back to 5
        )
        val draft = valid(state)
        assertEquals(mapOf(DayOfWeek.MONDAY to 7, DayOfWeek.FRIDAY to 5), draft.timetable.periodsByDay)
    }

    @Test
    fun `invalid fields return readable errors instead of throwing`() {
        val result = OnboardingValidator.validate(
            base.copy(
                semesterName = "   ",
                targetText = "120",
                openingAttendedText = "10",
                openingConductedText = "5",
                startDateText = "2026-02-30",
                endDateText = "not-a-date",
                workingDays = emptySet(),
            ),
            now,
        )
        assertTrue(result is OnboardingValidation.Invalid)
        val errors = (result as OnboardingValidation.Invalid).errors
        assertEquals(6, errors.size)
        assertTrue(errors.any { it.contains("name") })
        assertTrue(errors.any { it.contains("Start date") })
        assertTrue(errors.any { it.contains("End date") })
        assertTrue(errors.any { it.contains("Target") })
        assertTrue(errors.any { it.contains("Attended can't be more than conducted") })
        assertTrue(errors.any { it.contains("working day") })
    }

    @Test
    fun `opening balance fields reject blank or negative values`() {
        val result = OnboardingValidator.validate(
            base.copy(openingAttendedText = "", openingConductedText = "-1"),
            now,
        )
        assertTrue(result is OnboardingValidation.Invalid)
        val errors = (result as OnboardingValidation.Invalid).errors
        assertEquals(2, errors.size)
        assertTrue(errors.contains("Attended must be 0 or more."))
        assertTrue(errors.contains("Conducted must be 0 or more."))
    }

    @Test
    fun `end date before start date is rejected`() {
        val result = OnboardingValidator.validate(
            base.copy(startDateText = "2026-05-10", endDateText = "2026-05-01"),
            now,
        )
        val errors = (result as OnboardingValidation.Invalid).errors
        assertTrue(errors.single().contains("End date can't be before"))
    }

    @Test
    fun `selected state code is carried into the draft`() {
        val draft = valid(base.copy(stateCode = "KA"))
        assertEquals("KA", draft.stateCode)
        assertEquals("Karnataka", IndianStates.nameFor(draft.stateCode))
        assertEquals(IndianStates.allIndiaLabel, IndianStates.nameFor(null))
    }
}

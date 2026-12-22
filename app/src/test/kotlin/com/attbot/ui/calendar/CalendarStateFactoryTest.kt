package com.attbot.ui.calendar

import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidayType
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Pure JVM tests for the calendar month grid, day tones and selected-day action flags. */
class CalendarStateFactoryTest {

    private val today = LocalDate.of(2026, 1, 12) // Monday
    private val now = Instant.parse("2026-01-12T08:00:00Z")
    private val january = YearMonth.of(2026, 1)

    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    private fun semester(
        mode: TrackingMode = TrackingMode.PERIOD_WISE,
        weekly: Boolean = false,
        start: LocalDate = LocalDate.of(2026, 1, 5),
        end: LocalDate = LocalDate.of(2026, 1, 31),
    ) = Semester(
        id = 1L,
        name = "Semester 5",
        startDate = start,
        endDate = end,
        isActive = true,
        trackingMode = mode,
        periodsPerDayDefault = if (mode == TrackingMode.DAY_WISE) 1 else 6,
        usesWeeklyTimetable = weekly,
        targetPercentage = 75.0,
        workingDays = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
        ),
        createdAt = now,
    )

    private fun build(
        semester: Semester = semester(),
        timetable: WeeklyTimetable? = null,
        records: List<AttendanceRecord> = emptyList(),
        holidays: List<Holiday> = emptyList(),
        month: YearMonth = january,
        selectedDate: LocalDate = today,
    ): CalendarUiState = CalendarStateFactory.build(
        semester = semester,
        timetable = timetable,
        records = records,
        holidays = holidays,
        month = month,
        selectedDate = selectedDate,
        today = today,
    )

    private fun CalendarUiState.day(date: LocalDate): CalendarDayUi =
        days.first { it.date == date }

    private fun holiday(
        id: String = "in-national-2026-01-26",
        date: LocalDate = LocalDate.of(2026, 1, 26),
        name: String = "Republic Day",
        enabled: Boolean = true,
    ) = Holiday(id = id, date = date, name = name, type = HolidayType.NATIONAL, enabled = enabled)

    private fun present(date: LocalDate, total: Int = 6, attended: Int = total) =
        AttendanceRecord.present(1L, date, periodsTotal = total, periodsPresent = attended, updatedAt = now)

    private fun absent(date: LocalDate, total: Int = 6) =
        AttendanceRecord.absent(1L, date, periodsTotal = total, updatedAt = now)

    @Test
    fun `january 2026 grid is monday first with leading blanks and selection markers`() {
        val state = build()
        assertEquals("January 2026", state.monthLabel)
        assertEquals("calendar-month-2026-01", state.monthTestTag)
        assertEquals("Semester 5", state.semesterName)
        assertEquals("5 Jan 2026 – 31 Jan 2026", state.semesterRangeLabel)
        assertEquals(35, state.days.size)
        assertEquals(5, state.days.size / 7)
        assertEquals(4, state.days.count { it.date == null })

        // Jan 1 2026 is Thursday -> Mon..Wed are blank filler cells.
        assertNull(state.days[0].date)
        assertNull(state.days[1].date)
        assertNull(state.days[2].date)
        assertEquals(LocalDate.of(2026, 1, 1), state.days[3].date)
        assertEquals("1", state.days[3].dayText)
        assertEquals(LocalDate.of(2026, 1, 31), state.days[33].date)
        assertNull(state.days[34].date)
        assertEquals(31, state.days.count { it.date != null })
        assertEquals(31, state.days.count { it.testTag == "calendar-day-${it.date}" })

        val jan12 = state.day(today)
        assertEquals("calendar-day-2026-01-12", jan12.testTag)
        assertEquals("Mon, 12 Jan 2026, Today, Unmarked", jan12.contentDescription)
        assertTrue(jan12.isToday)
        assertTrue(jan12.isSelected)
        assertFalse(state.day(LocalDate.of(2026, 1, 13)).isToday)
        assertFalse(state.day(LocalDate.of(2026, 1, 13)).isSelected)
        assertEquals(1, state.days.count { it.isSelected })
        assertEquals(1, state.days.count { it.isToday })

        // Feb 2026 starts on Sunday -> six leading blanks and 28 days.
        val february = build(month = YearMonth.of(2026, 2), selectedDate = LocalDate.of(2026, 2, 10))
        assertEquals("February 2026", february.monthLabel)
        assertEquals(6, february.days.indexOfFirst { it.date != null })
        assertEquals(28, february.days.count { it.date != null })
        assertEquals(35, february.days.size)
        assertTrue(february.day(LocalDate.of(2026, 2, 10)).isSelected)
    }

    @Test
    fun `day tones follow engine precedence with holiday overrides and records`() {
        val state = build(
            records = listOf(
                present(LocalDate.of(2026, 1, 5)),
                absent(LocalDate.of(2026, 1, 6)),
                present(LocalDate.of(2026, 1, 7), 6, 3),
                AttendanceRecord.noClass(1L, LocalDate.of(2026, 1, 9), now),
                AttendanceRecord.holiday(1L, LocalDate.of(2026, 1, 10), now),
            ),
            holidays = listOf(
                holiday(id = "in-national-2026-01-08", date = LocalDate.of(2026, 1, 8), name = "Test Holiday"),
                holiday(id = "in-national-2026-01-14", date = LocalDate.of(2026, 1, 14), name = "Disabled", enabled = false),
            ),
        )

        assertEquals(CalendarTone.OUTSIDE, state.day(LocalDate.of(2026, 1, 2)).tone)
        assertEquals(CalendarTone.PRESENT, state.day(LocalDate.of(2026, 1, 5)).tone)
        assertEquals(CalendarTone.ABSENT, state.day(LocalDate.of(2026, 1, 6)).tone)
        assertEquals(CalendarTone.PRESENT, state.day(LocalDate.of(2026, 1, 7)).tone)
        assertEquals(CalendarTone.HOLIDAY, state.day(LocalDate.of(2026, 1, 8)).tone)
        assertEquals(CalendarTone.NO_CLASS, state.day(LocalDate.of(2026, 1, 9)).tone)
        assertEquals(CalendarTone.HOLIDAY, state.day(LocalDate.of(2026, 1, 10)).tone)
        assertEquals(CalendarTone.NON_WORKING, state.day(LocalDate.of(2026, 1, 11)).tone)
        assertEquals(CalendarTone.UNMARKED, state.day(LocalDate.of(2026, 1, 12)).tone)
        assertEquals(CalendarTone.UNMARKED, state.day(LocalDate.of(2026, 1, 14)).tone) // disabled
        assertEquals(CalendarTone.UNMARKED, state.day(LocalDate.of(2026, 1, 31)).tone)

        assertTrue(state.day(LocalDate.of(2026, 1, 2)).contentDescription.endsWith("Outside semester"))
        assertTrue(state.day(LocalDate.of(2026, 1, 5)).contentDescription.endsWith("Present"))
        assertTrue(state.day(LocalDate.of(2026, 1, 7)).contentDescription.endsWith("Present, partial"))
        assertTrue(state.day(LocalDate.of(2026, 1, 6)).contentDescription.endsWith("Absent"))
        assertTrue(state.day(LocalDate.of(2026, 1, 8)).contentDescription.endsWith("Holiday"))
        assertTrue(state.day(LocalDate.of(2026, 1, 9)).contentDescription.endsWith("No class"))
        assertTrue(state.day(LocalDate.of(2026, 1, 11)).contentDescription.endsWith("Non-working day"))
        assertTrue(state.day(LocalDate.of(2026, 1, 12)).contentDescription.endsWith("Unmarked"))
        assertTrue(state.day(LocalDate.of(2026, 1, 12)).contentDescription.contains("Today"))
    }

    @Test
    fun `selected day flags for unmarked today future and past class days`() {
        val todayState = build().selectedDay
        assertEquals("Monday, 12 January 2026", todayState.dateLabel)
        assertEquals("Unmarked", todayState.badge)
        assertEquals("6 periods scheduled", todayState.headline)
        assertEquals("Today · tap Present, Absent, or Edit.", todayState.detail)
        assertEquals(CalendarTone.UNMARKED, todayState.tone)
        assertFalse(todayState.isMarked)
        assertTrue(todayState.canMarkAttendance)
        assertTrue(todayState.canEditPeriods)
        assertTrue(todayState.canOverrideNoClass)
        assertTrue(todayState.canOverrideHoliday)
        assertFalse(todayState.canClear)
        assertFalse(todayState.isFuture)

        val futureState = build(selectedDate = LocalDate.of(2026, 1, 13)).selectedDay
        assertEquals("Tuesday, 13 January 2026", futureState.dateLabel)
        assertEquals("Unmarked", futureState.badge)
        assertEquals("6 periods scheduled", futureState.headline)
        assertEquals("Future class day.", futureState.detail)
        assertFalse(futureState.canMarkAttendance)
        assertFalse(futureState.canEditPeriods)
        assertTrue(futureState.canOverrideNoClass)
        assertTrue(futureState.canOverrideHoliday)
        assertFalse(futureState.canClear)
        assertTrue(futureState.isFuture)

        val pastUnmarked = build(selectedDate = LocalDate.of(2026, 1, 5)).selectedDay
        assertEquals("Tap Present, Absent, or Edit to mark it.", pastUnmarked.detail)
        assertFalse(pastUnmarked.isMarked)
        assertTrue(pastUnmarked.canMarkAttendance)
        assertTrue(pastUnmarked.canEditPeriods)
        assertFalse(pastUnmarked.canClear)

        val pastPresent = build(
            records = listOf(present(LocalDate.of(2026, 1, 5))),
            selectedDate = LocalDate.of(2026, 1, 5),
        ).selectedDay
        assertEquals("Present", pastPresent.badge)
        assertEquals("Present · all 6 periods attended", pastPresent.headline)
        assertEquals("Tap Edit to change periods attended.", pastPresent.detail)
        assertEquals(CalendarTone.PRESENT, pastPresent.tone)
        assertTrue(pastPresent.isMarked)
        assertTrue(pastPresent.canMarkAttendance)
        assertTrue(pastPresent.canEditPeriods)
        assertTrue(pastPresent.canOverrideNoClass)
        assertTrue(pastPresent.canOverrideHoliday)
        assertTrue(pastPresent.canClear)

        val pastAbsent = build(
            records = listOf(absent(LocalDate.of(2026, 1, 6))),
            selectedDate = LocalDate.of(2026, 1, 6),
        ).selectedDay
        assertEquals("Absent", pastAbsent.badge)
        assertEquals("Absent · 0 of 6 periods attended", pastAbsent.headline)
        assertEquals("Counts as a missed class day. Tap Edit to change it.", pastAbsent.detail)
        assertEquals(CalendarTone.ABSENT, pastAbsent.tone)
        assertTrue(pastAbsent.isMarked)
        assertTrue(pastAbsent.canClear)
    }

    @Test
    fun `partial present and stale period snapshots are labelled clearly`() {
        val partial = build(
            records = listOf(present(LocalDate.of(2026, 1, 5), total = 6, attended = 3)),
            selectedDate = LocalDate.of(2026, 1, 5),
        ).selectedDay
        assertEquals("Present · partial", partial.badge)
        assertEquals("Present · 3 of 6 periods attended", partial.headline)
        assertEquals(CalendarTone.PRESENT, partial.tone)
        assertEquals("Tap Edit to change periods attended.", partial.detail)
        assertTrue(partial.isMarked)
        assertTrue(partial.canEditPeriods)

        // Saved when the schedule had 4 periods; today's schedule says 6.
        val stale = build(
            records = listOf(present(LocalDate.of(2026, 1, 5), total = 4, attended = 4)),
            selectedDate = LocalDate.of(2026, 1, 5),
        ).selectedDay
        assertEquals("Present", stale.badge)
        assertEquals("Present · all 4 periods attended", stale.headline)
        assertEquals(
            "Saved 4 periods; timetable now schedules 6. Edit or clear.",
            stale.detail,
        )
        assertTrue(stale.isMarked)
        assertTrue(stale.canEditPeriods)
        assertTrue(stale.canClear)
    }

    @Test
    fun `enabled holiday blocks marking and overriding and disabled holiday is ignored`() {
        val holiday = holiday(id = "in-national-2026-01-09", date = LocalDate.of(2026, 1, 9))
        val enabled = build(holidays = listOf(holiday), selectedDate = holiday.date).selectedDay
        assertEquals("Holiday", enabled.badge)
        assertEquals("Republic Day", enabled.headline)
        assertEquals(
            "No classes counted. Turn it off in Holidays to hold class.",
            enabled.detail,
        )
        assertEquals(CalendarTone.HOLIDAY, enabled.tone)
        assertFalse(enabled.canMarkAttendance)
        assertFalse(enabled.canEditPeriods)
        assertFalse(enabled.canOverrideNoClass)
        assertFalse(enabled.canOverrideHoliday)
        assertFalse(enabled.canClear)

        // A leftover present mark on a holiday stays stored but inert; it can be cleared.
        val withLeftover = build(
            records = listOf(present(holiday.date)),
            holidays = listOf(holiday),
            selectedDate = holiday.date,
        ).selectedDay
        assertEquals("Republic Day", withLeftover.headline)
        assertFalse(withLeftover.canMarkAttendance)
        assertFalse(withLeftover.canEditPeriods)
        assertTrue(withLeftover.canClear)
        assertEquals(CalendarTone.HOLIDAY, withLeftover.tone)

        // Disabling the holiday restores a normal class day and counts the record.
        val disabled = build(
            records = listOf(present(holiday.date)),
            holidays = listOf(holiday.copy(enabled = false)),
            selectedDate = holiday.date,
        ).selectedDay
        assertEquals(CalendarTone.PRESENT, disabled.tone)
        assertEquals("Present", disabled.badge)
        assertTrue(disabled.canMarkAttendance)
        assertTrue(disabled.canEditPeriods)
        assertTrue(disabled.canClear)
    }

    @Test
    fun `holiday and no class overrides drive selected flags for past and future days`() {
        val futureHoliday = build(
            records = listOf(AttendanceRecord.holiday(1L, LocalDate.of(2026, 1, 13), now)),
            selectedDate = LocalDate.of(2026, 1, 13),
        ).selectedDay
        assertEquals("Holiday override", futureHoliday.badge)
        assertEquals("Marked as a holiday", futureHoliday.headline)
        assertEquals(
            "No classes counted. Mark attendance or clear to restore a class day.",
            futureHoliday.detail,
        )
        assertEquals(CalendarTone.HOLIDAY, futureHoliday.tone)
        assertFalse(futureHoliday.canMarkAttendance)
        assertFalse(futureHoliday.canEditPeriods)
        assertTrue(futureHoliday.canOverrideNoClass)
        assertFalse(futureHoliday.canOverrideHoliday)
        assertTrue(futureHoliday.canClear)
        assertTrue(futureHoliday.isFuture)

        val pastHoliday = build(
            records = listOf(AttendanceRecord.holiday(1L, LocalDate.of(2026, 1, 5), now)),
            selectedDate = LocalDate.of(2026, 1, 5),
        ).selectedDay
        assertTrue(pastHoliday.canMarkAttendance)
        assertFalse(pastHoliday.canEditPeriods) // no periods to mark while it is an override
        assertTrue(pastHoliday.canOverrideNoClass)
        assertFalse(pastHoliday.canOverrideHoliday)
        assertTrue(pastHoliday.canClear)

        val futureNoClass = build(
            records = listOf(AttendanceRecord.noClass(1L, LocalDate.of(2026, 1, 14), now)),
            selectedDate = LocalDate.of(2026, 1, 14),
        ).selectedDay
        assertEquals("No class override", futureNoClass.badge)
        assertEquals("Marked as no class", futureNoClass.headline)
        assertEquals(
            "No periods counted. Mark attendance or clear to restore a class day.",
            futureNoClass.detail,
        )
        assertEquals(CalendarTone.NO_CLASS, futureNoClass.tone)
        assertFalse(futureNoClass.canMarkAttendance)
        assertFalse(futureNoClass.canEditPeriods)
        assertFalse(futureNoClass.canOverrideNoClass)
        assertTrue(futureNoClass.canOverrideHoliday)
        assertTrue(futureNoClass.canClear)

        val pastNoClass = build(
            records = listOf(AttendanceRecord.noClass(1L, LocalDate.of(2026, 1, 6), now)),
            selectedDate = LocalDate.of(2026, 1, 6),
        ).selectedDay
        assertTrue(pastNoClass.canMarkAttendance)
        assertFalse(pastNoClass.canEditPeriods)
        assertFalse(pastNoClass.canOverrideNoClass)
        assertTrue(pastNoClass.canOverrideHoliday)
        assertTrue(pastNoClass.canClear)
    }

    @Test
    fun `zero period weekly timetable weekday is no class and missing weekday falls back`() {
        val timetable = WeeklyTimetable(
            semesterId = 1L,
            periodsByDay = mapOf(DayOfWeek.MONDAY to 0, DayOfWeek.TUESDAY to 4),
        )
        val sem = semester(weekly = true)

        val monday = build(semester = sem, timetable = timetable, selectedDate = LocalDate.of(2026, 1, 12))
        assertEquals(CalendarTone.NO_CLASS, monday.day(today).tone)
        assertEquals("No class", monday.selectedDay.badge)
        assertEquals("No periods scheduled on Mondays", monday.selectedDay.headline)
        assertEquals("Your weekly timetable sets 0 periods for this weekday.", monday.selectedDay.detail)
        assertFalse(monday.selectedDay.canMarkAttendance)
        assertFalse(monday.selectedDay.canEditPeriods)
        assertFalse(monday.selectedDay.canOverrideNoClass)
        assertFalse(monday.selectedDay.canOverrideHoliday)
        assertFalse(monday.selectedDay.canClear)

        // With a stray saved record the day stays no-class, but the mark can be cleared.
        val mondayWithRecord = build(
            semester = sem,
            timetable = timetable,
            records = listOf(present(today)),
            selectedDate = today,
        ).selectedDay
        assertEquals("No class", mondayWithRecord.badge)
        assertEquals(
            "0 periods scheduled this weekday. The saved mark isn't counted.",
            mondayWithRecord.detail,
        )
        assertTrue(mondayWithRecord.canClear)
        assertFalse(mondayWithRecord.canMarkAttendance)

        val tuesday = build(semester = sem, timetable = timetable, selectedDate = LocalDate.of(2026, 1, 13))
        assertEquals(CalendarTone.UNMARKED, tuesday.day(LocalDate.of(2026, 1, 13)).tone)
        assertEquals("4 periods scheduled", tuesday.selectedDay.headline)
        assertTrue(tuesday.selectedDay.canOverrideNoClass)

        // Wednesday is missing from the timetable -> falls back to periodsPerDayDefault (6).
        val wednesday = build(semester = sem, timetable = timetable, selectedDate = LocalDate.of(2026, 1, 14))
        assertEquals("6 periods scheduled", wednesday.selectedDay.headline)
    }

    @Test
    fun `day wise mode uses days for headlines and badges`() {
        val sem = semester(mode = TrackingMode.DAY_WISE)
        val todayState = build(semester = sem).selectedDay
        assertEquals("Unmarked", todayState.badge)
        assertEquals("1 class day scheduled", todayState.headline)
        assertEquals("Today · tap Present, Absent, or Edit.", todayState.detail)
        assertTrue(todayState.canMarkAttendance)
        assertTrue(todayState.canEditPeriods)

        val present = build(
            semester = sem,
            records = listOf(AttendanceRecord.present(1L, LocalDate.of(2026, 1, 5), 1, 1, now)),
            selectedDate = LocalDate.of(2026, 1, 5),
        ).selectedDay
        assertEquals("Present", present.badge)
        assertEquals("Present for the day", present.headline)
        assertEquals(CalendarTone.PRESENT, present.tone)

        val absent = build(
            semester = sem,
            records = listOf(AttendanceRecord.absent(1L, LocalDate.of(2026, 1, 6), 1, now)),
            selectedDate = LocalDate.of(2026, 1, 6),
        ).selectedDay
        assertEquals("Absent", absent.badge)
        assertEquals("Absent for the day", absent.headline)
        assertEquals(CalendarTone.ABSENT, absent.tone)

        val future = build(semester = sem, selectedDate = LocalDate.of(2026, 1, 13)).selectedDay
        assertEquals("1 class day scheduled", future.headline)
        assertFalse(future.canMarkAttendance)
    }

    @Test
    fun `already included marker uses neutral purple state with clear only`() {
        val marker = AttendanceRecord.alreadyIncluded(1L, today, now)
        val state = build(records = listOf(marker), selectedDate = today)
        val cell = state.day(today)
        assertEquals(CalendarTone.ALREADY_INCLUDED, cell.tone)
        assertTrue(cell.contentDescription.endsWith("Already included"))

        val selected = state.selectedDay
        assertEquals("Already included", selected.badge)
        assertEquals("In your opening totals", selected.headline)
        assertEquals(
            "AttBot doesn't know if you were present or absent. This day is already in your setup totals.",
            selected.detail,
        )
        assertEquals(CalendarTone.ALREADY_INCLUDED, selected.tone)
        assertFalse(selected.isMarked)
        assertTrue(selected.isAlreadyIncluded)
        assertFalse(selected.canMarkAttendance)
        assertFalse(selected.canEditPeriods)
        assertTrue(selected.canClear)
        assertTrue(selected.canOverrideNoClass)
        assertTrue(selected.canOverrideHoliday)
        assertFalse(selected.isFuture)

        // Past already-included days behave identically: no Present/Absent/Edit, only clear.
        val past = LocalDate.of(2026, 1, 6)
        val pastSelected = build(
            records = listOf(AttendanceRecord.alreadyIncluded(1L, past, now)),
            selectedDate = past,
        ).selectedDay
        assertEquals("Already included", pastSelected.badge)
        assertEquals(CalendarTone.ALREADY_INCLUDED, pastSelected.tone)
        assertFalse(pastSelected.isMarked)
        assertTrue(pastSelected.isAlreadyIncluded)
        assertFalse(pastSelected.canMarkAttendance)
        assertFalse(pastSelected.canEditPeriods)
        assertTrue(pastSelected.canClear)

        // An enabled holiday still wins for display (the leftover marker is inert) and is clearable.
        val holidayDate = LocalDate.of(2026, 1, 9)
        val holidayState = build(
            records = listOf(AttendanceRecord.alreadyIncluded(1L, holidayDate, now)),
            holidays = listOf(holiday(id = "test-holiday-2026-01-09", date = holidayDate)),
            selectedDate = holidayDate,
        ).selectedDay
        assertEquals(CalendarTone.HOLIDAY, holidayState.tone)
        assertFalse(holidayState.isAlreadyIncluded)
        assertFalse(holidayState.isMarked)
        assertFalse(holidayState.canMarkAttendance)
        assertTrue(holidayState.canClear)
    }

    @Test
    fun `non working days and dates outside the semester are read only unless a record exists`() {
        val sunday = LocalDate.of(2026, 1, 11)
        val sundayState = build(selectedDate = sunday).selectedDay
        assertEquals("Non-working day", sundayState.badge)
        assertEquals("Sunday is a rest day", sundayState.headline)
        assertEquals("No classes are scheduled on Sundays in this semester.", sundayState.detail)
        assertEquals(CalendarTone.NON_WORKING, sundayState.tone)
        assertFalse(sundayState.canMarkAttendance)
        assertFalse(sundayState.canEditPeriods)
        assertFalse(sundayState.canOverrideNoClass)
        assertFalse(sundayState.canOverrideHoliday)
        assertFalse(sundayState.canClear)
        assertFalse(sundayState.isFuture)

        val sundayWithRecord = build(
            records = listOf(present(sunday)),
            selectedDate = sunday,
        ).selectedDay
        assertTrue(sundayWithRecord.canClear)
        assertFalse(sundayWithRecord.canMarkAttendance)
        assertEquals(CalendarTone.NON_WORKING, sundayWithRecord.tone)

        val beforeStart = LocalDate.of(2026, 1, 2)
        val outside = build(selectedDate = beforeStart).selectedDay
        assertEquals("Outside semester", outside.badge)
        assertEquals("No classes outside the semester", outside.headline)
        assertEquals("Semester runs 5 Jan 2026 – 31 Jan 2026.", outside.detail)
        assertEquals(CalendarTone.OUTSIDE, outside.tone)
        assertFalse(outside.canMarkAttendance)
        assertFalse(outside.canEditPeriods)
        assertFalse(outside.canOverrideNoClass)
        assertFalse(outside.canOverrideHoliday)
        assertFalse(outside.canClear)

        val afterEnd = LocalDate.of(2026, 2, 1)
        val outsideAfter = build(
            month = YearMonth.of(2026, 2),
            selectedDate = afterEnd,
        ).selectedDay
        assertEquals(CalendarTone.OUTSIDE, outsideAfter.tone)
        assertEquals("No classes outside the semester", outsideAfter.headline)

        val outsideWithRecord = build(
            records = listOf(present(beforeStart)),
            selectedDate = beforeStart,
        ).selectedDay
        assertTrue(outsideWithRecord.canClear)
        assertFalse(outsideWithRecord.canMarkAttendance)
    }
}

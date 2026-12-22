package com.attbot.widget

import com.attbot.domain.model.AttendanceLevel
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Pure widget presentation state derived from the real domain engine. */
class WidgetStateFactoryTest {

    private val today = LocalDate.of(2026, 1, 12) // Monday
    private val now = Instant.parse("2026-01-12T08:00:00Z")
    private var previousLocale: Locale = Locale.US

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
        periodsPerDay: Int = 6,
        start: LocalDate = LocalDate.of(2026, 1, 5),
        end: LocalDate = LocalDate.of(2026, 1, 31),
        openingAttended: Int = 30,
        openingConducted: Int = 40,
        target: Double = 75.0,
        workingDays: Set<DayOfWeek> = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
        ),
    ) = Semester(
        id = 7L,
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

    private fun build(
        semester: Semester? = semester(),
        records: List<AttendanceRecord> = emptyList(),
        holidays: Set<LocalDate> = emptySet(),
        date: LocalDate = today,
    ) = WidgetStateFactory.build(
        semester = semester,
        timetable = null,
        records = records,
        enabledHolidayDates = holidays,
        today = date,
        now = now,
    )

    @Test
    fun `without an active semester the widget shows a setup hint and no actions`() {
        val state = build(semester = null)
        assertFalse(state.hasSemester)
        assertEquals(WidgetTodayState.NONE, state.todayState)
        assertEquals("Open AttBot to set up your semester.", state.emptyMessage)
        assertNull(state.actionSemesterId)
        assertNull(state.actionDateEpochDay)
        assertNull(state.deltaText)
        assertNull(state.deltaTone)
    }

    @Test
    fun `unmarked conducted day shows a ring gauge and quick actions`() {
        val state = build()
        assertTrue(state.hasSemester)
        assertEquals("75%", state.percentText)
        assertEquals("Attendance 75.00%", state.gaugeDescription)
        assertEquals(0.75f, state.gaugeFraction, 0.0001f)
        assertEquals(0.75f, state.targetFraction, 0.0001f)
        // Exactly at target is the "at risk" band in the engine.
        assertEquals(AttendanceLevel.AMBER, state.level)
        assertEquals("30 / 40", state.countsText)
        assertEquals(WidgetTodayState.QUICK_ACTIONS, state.todayState)
        assertEquals(7L, state.actionSemesterId)
        assertEquals(today.toEpochDay(), state.actionDateEpochDay)
        assertNull(state.deltaText)
        assertNull(state.deltaTone)
        assertNull(state.emptyMessage)
    }

    @Test
    fun `marking present locks the widget and shows the rise from the old percentage`() {
        val state = build(
            records = listOf(
                AttendanceRecord.present(7L, today, periodsTotal = 6, periodsPresent = 4, updatedAt = now),
            ),
        )
        assertEquals(WidgetTodayState.LOCKED_PRESENT, state.todayState)
        assertNull(state.actionSemesterId)
        assertNull(state.actionDateEpochDay)
        // 30 + 4 = 34 attended out of 40 + 6 = 46 conducted.
        assertEquals("73.91%", state.percentText)
        assertEquals(0.7391f, state.gaugeFraction, 0.001f)
        assertEquals("34 / 46", state.countsText)
        // Old 75.00% -> new 73.91%.
        assertEquals("▼ -1.09%", state.deltaText)
        assertEquals(WidgetDeltaTone.LOSS, state.deltaTone)
    }

    @Test
    fun `marking absent locks the widget and shows the drop`() {
        val state = build(
            records = listOf(AttendanceRecord.absent(7L, today, periodsTotal = 6, updatedAt = now)),
        )
        assertEquals(WidgetTodayState.LOCKED_ABSENT, state.todayState)
        assertNull(state.actionSemesterId)
        assertEquals("65.22%", state.percentText)
        assertEquals("30 / 46", state.countsText)
        // Old 75.00% -> new 65.22%.
        assertEquals("▼ -9.78%", state.deltaText)
        assertEquals(WidgetDeltaTone.LOSS, state.deltaTone)
    }

    @Test
    fun `first ever present mark gains from zero and first ever absent stays neutral`() {
        val empty = semester(openingAttended = 0, openingConducted = 0)
        val present = build(
            semester = empty,
            records = listOf(AttendanceRecord.present(7L, today, periodsTotal = 6, updatedAt = now)),
        )
        assertEquals(WidgetTodayState.LOCKED_PRESENT, present.todayState)
        assertEquals("100%", present.percentText)
        assertEquals(1f, present.gaugeFraction, 0.0001f)
        assertEquals("▲ +100.00%", present.deltaText)
        assertEquals(WidgetDeltaTone.GAIN, present.deltaTone)

        val absent = build(
            semester = empty,
            records = listOf(AttendanceRecord.absent(7L, today, periodsTotal = 6, updatedAt = now)),
        )
        assertEquals(WidgetTodayState.LOCKED_ABSENT, absent.todayState)
        assertEquals("0%", absent.percentText)
        assertEquals("0.00%", absent.deltaText)
        assertEquals(WidgetDeltaTone.NEUTRAL, absent.deltaTone)
    }

    @Test
    fun `a mark that leaves the rounded percentage unchanged shows a neutral zero delta`() {
        val state = build(
            semester = semester(openingAttended = 6, openingConducted = 6),
            records = listOf(AttendanceRecord.present(7L, today, periodsTotal = 6, updatedAt = now)),
        )
        assertEquals(WidgetTodayState.LOCKED_PRESENT, state.todayState)
        assertEquals("100%", state.percentText)
        assertEquals("0.00%", state.deltaText)
        assertEquals(WidgetDeltaTone.NEUTRAL, state.deltaTone)
    }

    @Test
    fun `delta compares against the summary before today and day wise present rises`() {
        val dayWise = build(
            semester = semester(
                mode = TrackingMode.DAY_WISE,
                openingAttended = 3,
                openingConducted = 4,
            ),
            records = listOf(AttendanceRecord.present(7L, today, periodsTotal = 1, updatedAt = now)),
        )
        assertEquals(WidgetTodayState.LOCKED_PRESENT, dayWise.todayState)
        assertEquals("80%", dayWise.percentText)
        assertEquals("4 / 5", dayWise.countsText)
        // Old 75.00% -> new 80.00%.
        assertEquals("▲ +5.00%", dayWise.deltaText)
        assertEquals(WidgetDeltaTone.GAIN, dayWise.deltaTone)

        // A previous partial day is included in the old percentage; today's absent mark adds 6
        // conducted periods with no new attendance: 34/46 = 73.91% -> 34/52 = 65.38%.
        val withHistory = build(
            records = listOf(
                AttendanceRecord.present(
                    7L, LocalDate.of(2026, 1, 9), periodsTotal = 6, periodsPresent = 4, updatedAt = now,
                ),
                AttendanceRecord.absent(7L, today, periodsTotal = 6, updatedAt = now),
            ),
        )
        assertEquals(WidgetTodayState.LOCKED_ABSENT, withHistory.todayState)
        assertEquals("65.38%", withHistory.percentText)
        assertEquals("▼ -8.53%", withHistory.deltaText)
        assertEquals(WidgetDeltaTone.LOSS, withHistory.deltaTone)
    }

    @Test
    fun `already included day is inert on the widget without quick actions delta or edit`() {
        val state = build(
            records = listOf(AttendanceRecord.alreadyIncluded(7L, today, now)),
        )
        assertEquals(WidgetTodayState.NONE, state.todayState)
        assertNull(state.actionSemesterId)
        assertNull(state.actionDateEpochDay)
        assertNull(state.deltaText)
        assertNull(state.deltaTone)
        // The opening totals stay untouched: same gauge, same counts.
        assertEquals("75%", state.percentText)
        assertEquals("30 / 40", state.countsText)
    }

    @Test
    fun `holiday weekend no-class days and outside-semester days are not actionable`() {
        val holiday = build(holidays = setOf(today))
        assertEquals(WidgetTodayState.NONE, holiday.todayState)
        assertNull(holiday.actionSemesterId)
        assertNull(holiday.deltaText)
        assertEquals("75%", holiday.percentText)

        val sunday = build(date = LocalDate.of(2026, 1, 11))
        assertEquals(WidgetTodayState.NONE, sunday.todayState)
        assertNull(sunday.actionSemesterId)

        val noClass = build(
            records = listOf(AttendanceRecord.noClass(7L, today, updatedAt = now)),
        )
        assertEquals(WidgetTodayState.NONE, noClass.todayState)
        assertNull(noClass.actionSemesterId)
        assertNull(noClass.deltaText)

        val ended = build(
            semester = semester(start = LocalDate.of(2025, 8, 1), end = LocalDate.of(2025, 12, 20)),
        )
        assertEquals(WidgetTodayState.NONE, ended.todayState)
    }

    @Test
    fun `no conducted classes yet shows a zero gauge without a percentage label`() {
        val state = build(
            semester = semester(
                mode = TrackingMode.DAY_WISE,
                openingAttended = 0,
                openingConducted = 0,
            ),
            date = LocalDate.of(2026, 1, 4), // Sunday before the semester starts on the 5th
        )
        assertFalse(state.hasData)
        assertEquals("0%", state.percentText)
        assertEquals("Attendance: no classes yet", state.gaugeDescription)
        assertEquals("0 / 0", state.countsText)
        assertEquals(0f, state.gaugeFraction, 0.0001f)
        assertEquals(AttendanceLevel.RED, state.level)
        assertEquals(WidgetTodayState.NONE, state.todayState)
    }
}

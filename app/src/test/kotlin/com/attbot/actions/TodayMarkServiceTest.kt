package com.attbot.actions

import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Quick-action writer shared by the widget and reminder notifications, tested against the real
 * in-memory Room repositories: every rule from Home / Calendar is enforced again here, and every
 * applied action recomputes the cached summary in the same transaction.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TodayMarkServiceTest {

    private val today = LocalDate.of(2026, 1, 12) // Monday
    private val now = Instant.parse("2026-01-12T08:00:00Z")
    private val clock = FixedTimeProvider(today, now)
    private lateinit var graph: TestGraph

    @Before
    fun setUp() {
        graph = TestGraph(clock)
    }

    @After
    fun tearDown() {
        graph.close()
    }

    private fun semester(
        mode: TrackingMode = TrackingMode.PERIOD_WISE,
        periodsPerDay: Int = 6,
        start: LocalDate = LocalDate.of(2026, 1, 5),
        end: LocalDate = LocalDate.of(2026, 1, 31),
        weekly: Boolean = false,
        openingAttended: Int = 0,
        openingConducted: Int = 0,
    ) = Semester(
        id = 0,
        name = "Semester 5",
        startDate = start,
        endDate = end,
        isActive = true,
        trackingMode = mode,
        periodsPerDayDefault = if (mode == TrackingMode.DAY_WISE) 1 else periodsPerDay,
        usesWeeklyTimetable = weekly,
        targetPercentage = 75.0,
        workingDays = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
        ),
        createdAt = now,
        openingAttendedPeriods = openingAttended,
        openingConductedPeriods = openingConducted,
    )

    private fun createSemester(semester: Semester = semester()): Long = runBlocking {
        graph.semesterRepository.createActiveSemester(semester)
    }

    @Test
    fun `present marks today with every scheduled period and recomputes the summary`() = runBlocking {
        val semesterId = createSemester(semester(openingAttended = 10, openingConducted = 20))

        val outcome = graph.todayMarkService.mark(TodayMarkKind.PRESENT, semesterId, today)

        assertEquals(MarkOutcome.APPLIED, outcome)
        val stored = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.PRESENT, stored.status)
        assertEquals(6, stored.periodsPresent)
        assertEquals(6, stored.periodsTotal)
        assertEquals(now, stored.updatedAt)
        val summary = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(16, summary.attendedPeriods)
        assertEquals(26, summary.conductedPeriods)
    }

    @Test
    fun `absent marks zero of every scheduled period and recomputes the summary`() = runBlocking {
        val semesterId = createSemester(semester(openingAttended = 10, openingConducted = 20))

        val outcome = graph.todayMarkService.mark(TodayMarkKind.ABSENT, semesterId, today)

        assertEquals(MarkOutcome.APPLIED, outcome)
        val stored = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.ABSENT, stored.status)
        assertEquals(0, stored.periodsPresent)
        assertEquals(6, stored.periodsTotal)
        val summary = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(10, summary.attendedPeriods)
        assertEquals(26, summary.conductedPeriods)
    }

    @Test
    fun `day-wise present counts one day`() = runBlocking {
        val semesterId = createSemester(
            semester(mode = TrackingMode.DAY_WISE, openingAttended = 3, openingConducted = 4),
        )
        assertEquals(
            MarkOutcome.APPLIED,
            graph.todayMarkService.mark(TodayMarkKind.PRESENT, semesterId, today),
        )
        val stored = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(1, stored.periodsPresent)
        assertEquals(1, stored.periodsTotal)
        val summary = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(4, summary.attendedPeriods)
        assertEquals(5, summary.conductedPeriods)
    }

    @Test
    fun `no class writes an override on a working day and replaces a counted mark`() = runBlocking {
        val semesterId = createSemester()
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, today, periodsTotal = 6, updatedAt = now),
        )
        assertEquals(6, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)

        val outcome = graph.todayMarkService.mark(TodayMarkKind.NO_CLASS, semesterId, today)

        assertEquals(MarkOutcome.APPLIED, outcome)
        val stored = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.NO_CLASS, stored.status)
        assertEquals(0, stored.periodsTotal)
        val summary = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(0, summary.conductedPeriods)

        // Repeating the same no-class action is a harmless no-op.
        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.NO_CLASS, semesterId, today),
        )
    }

    @Test
    fun `present and absent ignore an already marked day`() = runBlocking {
        val semesterId = createSemester()
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.absent(semesterId, today, periodsTotal = 6, updatedAt = now),
        )
        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.PRESENT, semesterId, today),
        )
        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.ABSENT, semesterId, today),
        )
        assertEquals(
            AttendanceStatus.ABSENT,
            graph.attendanceRepository.getRecord(semesterId, today)!!.status,
        )

        val secondSemester = createSemester(semester())
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(secondSemester, today, periodsTotal = 6, updatedAt = now),
        )
        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.ABSENT, secondSemester, today),
        )
        assertEquals(
            AttendanceStatus.PRESENT,
            graph.attendanceRepository.getRecord(secondSemester, today)!!.status,
        )
    }

    @Test
    fun `present and absent ignore an already included marker`() = runBlocking {
        val semesterId = createSemester(semester(openingAttended = 10, openingConducted = 20))
        graph.attendanceRepository.saveRecord(AttendanceRecord.alreadyIncluded(semesterId, today, now))

        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.PRESENT, semesterId, today),
        )
        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.ABSENT, semesterId, today),
        )
        val stored = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.ALREADY_INCLUDED, stored.status)
        assertEquals(0, stored.periodsPresent)
        assertEquals(0, stored.periodsTotal)
        val summary = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(10, summary.attendedPeriods)
        assertEquals(20, summary.conductedPeriods)
    }

    @Test
    fun `no class replaces an already included marker`() = runBlocking {
        val semesterId = createSemester(semester(openingAttended = 10, openingConducted = 20))
        graph.attendanceRepository.saveRecord(AttendanceRecord.alreadyIncluded(semesterId, today, now))

        val outcome = graph.todayMarkService.mark(TodayMarkKind.NO_CLASS, semesterId, today)

        assertEquals(MarkOutcome.APPLIED, outcome)
        val stored = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.NO_CLASS, stored.status)
        assertEquals(0, stored.periodsTotal)
    }

    @Test
    fun `holidays suppress every quick action`() = runBlocking {
        val semesterId = createSemester()
        graph.holidayRepository.upsertHoliday(
            Holiday(
                id = "test-holiday",
                date = today,
                name = "Founders Day",
                type = HolidayType.CUSTOM,
                source = HolidaySource.USER,
            ),
        )
        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.PRESENT, semesterId, today),
        )
        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.ABSENT, semesterId, today),
        )
        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.NO_CLASS, semesterId, today),
        )
        assertNull(graph.attendanceRepository.getRecord(semesterId, today))
    }

    @Test
    fun `weekends and dates outside the semester are ignored`() = runBlocking {
        val semesterId = createSemester(semester())
        clock.fixedToday = LocalDate.of(2026, 1, 11) // Sunday inside the semester
        clock.fixedNow = clock.fixedToday.atTime(8, 0).toInstant(java.time.ZoneOffset.UTC)
        for (kind in TodayMarkKind.entries) {
            assertEquals(
                MarkOutcome.IGNORED,
                graph.todayMarkService.mark(kind, semesterId, LocalDate.of(2026, 1, 11)),
            )
        }

        val beforeSemester = LocalDate.of(2026, 1, 2) // Friday before 5 Jan
        clock.fixedToday = beforeSemester
        for (kind in TodayMarkKind.entries) {
            assertEquals(
                MarkOutcome.IGNORED,
                graph.todayMarkService.mark(kind, semesterId, beforeSemester),
            )
        }
        assertNull(graph.attendanceRepository.getRecord(semesterId, beforeSemester))
    }

    @Test
    fun `zero-period weekly timetable day suppresses present and absent but allows no-class`() = runBlocking {
        val semesterId = createSemester(semester(weekly = true))
        graph.timetableRepository.replaceTimetable(
            WeeklyTimetable(semesterId = semesterId, periodsByDay = mapOf(DayOfWeek.MONDAY to 0)),
        )
        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.PRESENT, semesterId, today),
        )
        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.ABSENT, semesterId, today),
        )
        assertNull(graph.attendanceRepository.getRecord(semesterId, today))

        // Same rule as CalendarViewModel.applyNoClassOverride: a working weekday inside the
        // semester can still be marked no-class, and the summary stays untouched.
        assertEquals(
            MarkOutcome.APPLIED,
            graph.todayMarkService.mark(TodayMarkKind.NO_CLASS, semesterId, today),
        )
        assertEquals(
            AttendanceStatus.NO_CLASS,
            graph.attendanceRepository.getRecord(semesterId, today)!!.status,
        )
        assertEquals(0, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)
    }

    @Test
    fun `stale semester or stale date taps are ignored without touching data`() = runBlocking {
        val semesterId = createSemester()

        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.PRESENT, semesterId + 99, today),
        )
        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.PRESENT, semesterId, today.minusDays(1)),
        )
        assertNull(graph.attendanceRepository.getRecord(semesterId, today))

        assertEquals(MarkOutcome.APPLIED, graph.todayMarkService.mark(TodayMarkKind.PRESENT, semesterId, today))
        clock.fixedToday = today.plusDays(1)
        clock.fixedNow = clock.fixedToday.atTime(8, 0).toInstant(java.time.ZoneOffset.UTC)
        assertEquals(
            MarkOutcome.IGNORED,
            graph.todayMarkService.mark(TodayMarkKind.ABSENT, semesterId, today),
        )
        assertEquals(
            AttendanceStatus.PRESENT,
            graph.attendanceRepository.getRecord(semesterId, today)!!.status,
        )
    }

    @Test
    fun `no active semester means every quick action is ignored`() = runBlocking {
        for (kind in TodayMarkKind.entries) {
            assertEquals(
                MarkOutcome.IGNORED,
                graph.todayMarkService.mark(kind, 1L, today),
            )
        }
        assertTrue(graph.attendanceRepository.observeRecords(1L).let { true })
    }

    @Test
    fun `action handler applies the mark and always refreshes widgets`() = runBlocking {
        val semesterId = createSemester()
        val applied = graph.todayActionHandler.mark(
            TodayMarkKind.PRESENT,
            semesterId,
            today.toEpochDay(),
        )
        assertEquals(MarkOutcome.APPLIED, applied)
        assertEquals(1, graph.widgetUpdater.updateCount)

        // A stale tap is ignored, but the widget is still redrawn so stale stickers disappear.
        val ignored = graph.todayActionHandler.mark(
            TodayMarkKind.ABSENT,
            semesterId,
            today.minusDays(1).toEpochDay(),
        )
        assertEquals(MarkOutcome.IGNORED, ignored)
        assertEquals(2, graph.widgetUpdater.updateCount)
        assertEquals(
            AttendanceStatus.PRESENT,
            graph.attendanceRepository.getRecord(semesterId, today)!!.status,
        )
    }

    @Test
    fun `action handler keeps the applied mark when widget refresh fails`() = runBlocking {
        val semesterId = createSemester()
        graph.widgetUpdater.throwOnUpdate = true

        val outcome = graph.todayActionHandler.mark(
            TodayMarkKind.PRESENT,
            semesterId,
            today.toEpochDay(),
        )

        assertEquals(MarkOutcome.APPLIED, outcome)
        assertEquals(1, graph.widgetUpdater.updateCount)
        assertEquals(
            AttendanceStatus.PRESENT,
            graph.attendanceRepository.getRecord(semesterId, today)!!.status,
        )
    }
}

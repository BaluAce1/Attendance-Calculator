package com.attbot.domain.calculator

import com.attbot.domain.MON_FRI
import com.attbot.domain.MON_SAT
import com.attbot.domain.T0
import com.attbot.domain.jan
import com.attbot.domain.model.AttendanceLevel
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.AttendanceSummary
import com.attbot.domain.model.DayKind
import com.attbot.domain.model.MissLimit
import com.attbot.domain.model.Semester
import com.attbot.domain.model.SessionCandidate
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import com.attbot.domain.testSemester
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Tests for the schedule-aware engine: capacity rules (day-wise / period-wise / weekly
 * timetable), day precedence (holidays, no-class, non-working, outside semester), working-day
 * counting, partial attendance, summary recomputation and semester-aware "max possible" logic.
 *
 * Default fixture: 2026-01-05 (Mon) .. 2026-01-31 (Sat), Mon-Sat working, 6 periods/day =>
 * 24 class days, 144 periods. 2026-01-11, 18 and 25 are Sundays.
 */
class AttendanceEngineTest {

    private val delta = 1e-9
    private val semester = testSemester()

    private fun present(date: LocalDate, total: Int = 6, attended: Int = total): AttendanceRecord =
        AttendanceRecord.present(semesterId = semester.id, date = date, periodsTotal = total, periodsPresent = attended, updatedAt = T0)

    private fun absent(date: LocalDate, total: Int = 6): AttendanceRecord =
        AttendanceRecord.absent(semesterId = semester.id, date = date, periodsTotal = total, updatedAt = T0)

    private fun noClass(date: LocalDate): AttendanceRecord = AttendanceRecord.noClass(semester.id, date, T0)

    private fun holidayRecord(date: LocalDate): AttendanceRecord = AttendanceRecord.holiday(semester.id, date, T0)

    private fun summary(
        records: List<AttendanceRecord> = emptyList(),
        today: LocalDate = jan(5),
        semester: Semester = this.semester,
        timetable: WeeklyTimetable? = null,
        holidays: Set<LocalDate> = emptySet(),
    ): AttendanceSummary = AttendanceEngine.computeSummary(
        semester = semester,
        timetable = timetable,
        records = records,
        enabledHolidayDates = holidays,
        today = today,
        lastComputed = T0,
    )

    private fun weeklySemester(): Semester = testSemester(
        startDate = jan(5),
        endDate = jan(11),
        usesWeeklyTimetable = true,
        periodsPerDayDefault = 5,
    )

    private fun weeklyTimetable(): WeeklyTimetable = WeeklyTimetable(
        semesterId = 1,
        periodsByDay = mapOf(
            DayOfWeek.MONDAY to 6,
            DayOfWeek.TUESDAY to 6,
            DayOfWeek.WEDNESDAY to 0,
            DayOfWeek.THURSDAY to 6,
            DayOfWeek.FRIDAY to 6,
            DayOfWeek.SATURDAY to 3,
        ),
    )

    // =======================================================================================
    // Day capacity
    // =======================================================================================

    @Test
    fun `period-wise fixed capacity uses periodsPerDayDefault on working days only`() {
        assertEquals(6, AttendanceEngine.dayCapacity(semester, null, DayOfWeek.MONDAY))
        assertEquals(6, AttendanceEngine.dayCapacity(semester, null, DayOfWeek.SATURDAY))
        assertEquals(0, AttendanceEngine.dayCapacity(semester, null, DayOfWeek.SUNDAY))
    }

    @Test
    fun `day-wise capacity is one canonical period per working day`() {
        val dayWise = testSemester(trackingMode = TrackingMode.DAY_WISE)
        assertEquals(1, AttendanceEngine.dayCapacity(dayWise, null, DayOfWeek.MONDAY))
        assertEquals(1, AttendanceEngine.dayCapacity(dayWise, null, DayOfWeek.FRIDAY))
        assertEquals(0, AttendanceEngine.dayCapacity(dayWise, null, DayOfWeek.SUNDAY))
    }

    @Test
    fun `weekly timetable overrides per weekday and zero means no class`() {
        val weekly = weeklySemester()
        val timetable = weeklyTimetable()
        assertEquals(6, AttendanceEngine.dayCapacity(weekly, timetable, DayOfWeek.MONDAY))
        assertEquals(0, AttendanceEngine.dayCapacity(weekly, timetable, DayOfWeek.WEDNESDAY))
        assertEquals(3, AttendanceEngine.dayCapacity(weekly, timetable, DayOfWeek.SATURDAY))
        // Sunday is not a working day even though timetable has no entry for it.
        assertEquals(0, AttendanceEngine.dayCapacity(weekly, timetable, DayOfWeek.SUNDAY))
    }

    @Test
    fun `weekday missing from weekly timetable falls back to periodsPerDayDefault`() {
        val weekly = weeklySemester()
        val partialTimetable = WeeklyTimetable(1, mapOf(DayOfWeek.MONDAY to 2))
        assertEquals(2, AttendanceEngine.dayCapacity(weekly, partialTimetable, DayOfWeek.MONDAY))
        assertEquals(5, AttendanceEngine.dayCapacity(weekly, partialTimetable, DayOfWeek.THURSDAY))
        // No timetable at all: every working day uses the default.
        assertEquals(5, AttendanceEngine.dayCapacity(weekly, null, DayOfWeek.THURSDAY))
    }

    @Test
    fun `weekly timetable is ignored when usesWeeklyTimetable is false`() {
        val fixed = testSemester(usesWeeklyTimetable = false)
        val timetable = weeklyTimetable().copy(semesterId = fixed.id)
        assertEquals(6, AttendanceEngine.dayCapacity(fixed, timetable, DayOfWeek.MONDAY))
        assertEquals(6, AttendanceEngine.dayCapacity(fixed, timetable, DayOfWeek.WEDNESDAY))
    }

    @Test
    fun `timetable of a different semester is rejected`() {
        val foreign = WeeklyTimetable(semesterId = 99, periodsByDay = mapOf(DayOfWeek.MONDAY to 4))
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceEngine.dayCapacity(semester, foreign, DayOfWeek.MONDAY)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceEngine.computeSummary(semester, foreign, emptyList(), emptySet(), jan(5), T0)
        }
    }

    @Test
    fun `negative timetable values and invalid day-wise semesters are rejected at construction`() {
        assertThrows(IllegalArgumentException::class.java) {
            WeeklyTimetable(1, mapOf(DayOfWeek.MONDAY to -1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            testSemester(trackingMode = TrackingMode.DAY_WISE, periodsPerDayDefault = 6)
        }
        assertThrows(IllegalArgumentException::class.java) {
            testSemester(trackingMode = TrackingMode.DAY_WISE, usesWeeklyTimetable = true)
        }
    }

    // =======================================================================================
    // Day resolution & precedence
    // =======================================================================================

    @Test
    fun `unmarked working day inside semester is conducted with scheduled periods`() {
        val day = AttendanceEngine.resolveDay(semester, null, jan(5), isHoliday = false, record = null)
        assertEquals(DayKind.CONDUCTED, day.kind)
        assertEquals(6, day.scheduledPeriods)
        assertEquals(AttendanceStatus.UNMARKED, day.effectiveStatus)
        assertFalse(day.isRecordCounted)
        assertEquals(0, day.countedPeriodsTotal)
        assertEquals(0, day.countedPeriodsPresent)
        assertNull(day.record)
        assertFalse(day.isPartial)
    }

    @Test
    fun `present full record is counted with its periods`() {
        val record = present(jan(5))
        val day = AttendanceEngine.resolveDay(semester, null, jan(5), isHoliday = false, record = record)
        assertEquals(DayKind.CONDUCTED, day.kind)
        assertEquals(6, day.scheduledPeriods)
        assertEquals(AttendanceStatus.PRESENT, day.effectiveStatus)
        assertTrue(day.isRecordCounted)
        assertEquals(6, day.countedPeriodsTotal)
        assertEquals(6, day.countedPeriodsPresent)
        assertFalse(day.isPartial)
    }

    @Test
    fun `partial present record is counted and flagged partial`() {
        val record = present(jan(5), total = 6, attended = 4)
        val day = AttendanceEngine.resolveDay(semester, null, jan(5), isHoliday = false, record = record)
        assertEquals(DayKind.CONDUCTED, day.kind)
        assertEquals(AttendanceStatus.PRESENT, day.effectiveStatus)
        assertTrue(day.isRecordCounted)
        assertTrue(day.isPartial)
        assertEquals(4, day.countedPeriodsPresent)
        assertEquals(6, day.countedPeriodsTotal)
    }

    @Test
    fun `absent record is counted with zero attended periods`() {
        val day = AttendanceEngine.resolveDay(semester, null, jan(6), isHoliday = false, record = absent(jan(6)))
        assertEquals(DayKind.CONDUCTED, day.kind)
        assertEquals(AttendanceStatus.ABSENT, day.effectiveStatus)
        assertTrue(day.isRecordCounted)
        assertEquals(6, day.countedPeriodsTotal)
        assertEquals(0, day.countedPeriodsPresent)
        assertFalse(day.isPartial)
    }

    @Test
    fun `non-working weekday is excluded even when a record exists`() {
        // 2026-01-11 is a Sunday.
        val record = present(jan(11))
        val day = AttendanceEngine.resolveDay(semester, null, jan(11), isHoliday = false, record = record)
        assertEquals(DayKind.NON_WORKING_DAY, day.kind)
        assertEquals(0, day.scheduledPeriods)
        assertEquals(AttendanceStatus.UNMARKED, day.effectiveStatus)
        assertFalse(day.isRecordCounted)
        assertEquals(0, day.countedPeriodsTotal)
        assertEquals(record, day.record) // kept, not deleted
    }

    @Test
    fun `sunday can become a working day if the user enables it`() {
        val withSunday = testSemester(workingDays = MON_SAT + DayOfWeek.SUNDAY)
        val day = AttendanceEngine.resolveDay(withSunday, null, jan(11), isHoliday = false, record = null)
        assertEquals(DayKind.CONDUCTED, day.kind)
        assertEquals(6, day.scheduledPeriods)
    }

    @Test
    fun `dates outside semester are excluded even when a record exists`() {
        val before = AttendanceEngine.resolveDay(semester, null, jan(2), isHoliday = false, record = present(jan(2)))
        assertEquals(DayKind.OUTSIDE_SEMESTER, before.kind)
        assertFalse(before.isRecordCounted)
        assertEquals(0, before.scheduledPeriods)
        assertEquals(AttendanceStatus.UNMARKED, before.effectiveStatus)

        val after = AttendanceEngine.resolveDay(semester, null, LocalDate.of(2026, 2, 2), isHoliday = false, record = null)
        assertEquals(DayKind.OUTSIDE_SEMESTER, after.kind)
        assertFalse(after.isRecordCounted)
    }

    @Test
    fun `enabled holiday excludes the day and keeps but ignores a marked record`() {
        val record = present(jan(26))
        val day = AttendanceEngine.resolveDay(semester, null, jan(26), isHoliday = true, record = record)
        assertEquals(DayKind.HOLIDAY, day.kind)
        assertEquals(AttendanceStatus.HOLIDAY, day.effectiveStatus)
        assertEquals(0, day.scheduledPeriods)
        assertFalse(day.isRecordCounted)
        assertEquals(0, day.countedPeriodsTotal)
        assertEquals(0, day.countedPeriodsPresent)
        // The user's record is kept so nothing is silently deleted and it returns if the
        // holiday is disabled again.
        assertEquals(record, day.record)
    }

    @Test
    fun `disabled holiday does not exclude the day`() {
        // A disabled holiday is simply not part of enabledHolidayDates.
        val day = AttendanceEngine.resolveDay(semester, null, jan(26), isHoliday = false, record = present(jan(26)))
        assertEquals(DayKind.CONDUCTED, day.kind)
        assertTrue(day.isRecordCounted)
        assertEquals(6, day.countedPeriodsTotal)
    }

    @Test
    fun `holiday takes precedence over a no-class record`() {
        val day = AttendanceEngine.resolveDay(semester, null, jan(26), isHoliday = true, record = noClass(jan(26)))
        assertEquals(DayKind.HOLIDAY, day.kind)
        assertEquals(AttendanceStatus.HOLIDAY, day.effectiveStatus)
        assertFalse(day.isRecordCounted)
    }

    @Test
    fun `no-class record makes the day non-conducted`() {
        val day = AttendanceEngine.resolveDay(semester, null, jan(7), isHoliday = false, record = noClass(jan(7)))
        assertEquals(DayKind.NO_CLASS, day.kind)
        assertEquals(AttendanceStatus.NO_CLASS, day.effectiveStatus)
        assertEquals(0, day.scheduledPeriods)
        assertFalse(day.isRecordCounted)

        // A stored PRESENT record on a day that also carries a NO_CLASS override cannot coexist
        // (unique date), but a holiday-record override behaves the same way:
        val holidayOverride = AttendanceEngine.resolveDay(semester, null, jan(8), isHoliday = false, record = holidayRecord(jan(8)))
        assertEquals(DayKind.HOLIDAY, holidayOverride.kind)
        assertEquals(AttendanceStatus.HOLIDAY, holidayOverride.effectiveStatus)
        assertFalse(holidayOverride.isRecordCounted)
    }

    @Test
    fun `weekly timetable zero-period weekday is no-class and never counted`() {
        val weekly = weeklySemester()
        val timetable = weeklyTimetable() // Wednesday = 0

        val unmarked = AttendanceEngine.resolveDay(weekly, timetable, jan(7), isHoliday = false, record = null)
        assertEquals(DayKind.NO_CLASS, unmarked.kind)
        assertEquals(AttendanceStatus.NO_CLASS, unmarked.effectiveStatus)
        assertEquals(0, unmarked.scheduledPeriods)

        // Even a stray PRESENT record on that weekday stays inert.
        val withRecord = AttendanceEngine.resolveDay(
            weekly, timetable, jan(7), isHoliday = false,
            record = AttendanceRecord.present(weekly.id, jan(7), 6, 6, T0),
        )
        assertEquals(DayKind.NO_CLASS, withRecord.kind)
        assertFalse(withRecord.isRecordCounted)
        assertEquals(0, withRecord.countedPeriodsTotal)
    }

    // =======================================================================================
    // Working-day counting
    // =======================================================================================

    @Test
    fun `class day count excludes sundays and out-of-semester dates`() {
        // Jan 5..31 with Mon-Sat working = 24 class days (4 full weeks, Sundays 11/18/25 off).
        assertEquals(24, AttendanceEngine.countClassDays(semester, null, emptyList(), emptySet(), jan(5), jan(31)))
        // A wider query range is clamped to the semester.
        assertEquals(24, AttendanceEngine.countClassDays(semester, null, emptyList(), emptySet(), jan(1), LocalDate.of(2026, 2, 10)))
        // Partial range.
        assertEquals(6, AttendanceEngine.countClassDays(semester, null, emptyList(), emptySet(), jan(26), LocalDate.of(2026, 2, 5)))
        // Empty / inverted range.
        assertEquals(0, AttendanceEngine.countClassDays(semester, null, emptyList(), emptySet(), jan(31), jan(5)))
        assertEquals(0, AttendanceEngine.countClassDays(semester, null, emptyList(), emptySet(), LocalDate.of(2025, 12, 1), jan(2)))
    }

    @Test
    fun `class day count respects the working-day mask`() {
        val monFri = testSemester(workingDays = MON_FRI)
        // 4 weeks x 5 weekdays = 20.
        assertEquals(20, AttendanceEngine.countClassDays(monFri, null, emptyList(), emptySet(), jan(5), jan(31)))
        // Saturdays are non-working now.
        val saturday = AttendanceEngine.resolveDay(monFri, null, jan(10), isHoliday = false, record = null)
        assertEquals(DayKind.NON_WORKING_DAY, saturday.kind)
    }

    @Test
    fun `class day count excludes enabled holidays only`() {
        // Republic Day, Mon 2026-01-26, is an enabled holiday.
        assertEquals(23, AttendanceEngine.countClassDays(semester, null, emptyList(), setOf(jan(26)), jan(5), jan(31)))
        // A holiday on a Sunday (Jan 11) changes nothing because Sunday is already non-working.
        assertEquals(24, AttendanceEngine.countClassDays(semester, null, emptyList(), setOf(jan(11)), jan(5), jan(31)))
        // A disabled holiday is not passed to the engine -> the day still counts.
        assertEquals(24, AttendanceEngine.countClassDays(semester, null, emptyList(), emptySet(), jan(5), jan(31)))
    }

    @Test
    fun `class day count excludes no-class overrides`() {
        val records = listOf(noClass(jan(7)), noClass(jan(8)), noClass(jan(9)))
        assertEquals(21, AttendanceEngine.countClassDays(semester, null, records, emptySet(), jan(5), jan(31)))
        // Marked attendance does not remove a day from the class-day count.
        val marked = listOf(present(jan(5)), absent(jan(6)))
        assertEquals(24, AttendanceEngine.countClassDays(semester, null, marked, emptySet(), jan(5), jan(31)))
    }

    @Test
    fun `class day count excludes zero-period timetable weekdays`() {
        val weekly = weeklySemester()
        val timetable = weeklyTimetable() // Wednesdays 0, Sat 3
        // Jan 5..11: Mon, Tue, Thu, Fri, Sat = 5 class days (Wed 7th is no-class, Sun 11th off).
        assertEquals(5, AttendanceEngine.countClassDays(weekly, timetable, emptyList(), emptySet(), jan(5), jan(11)))
    }

    // =======================================================================================
    // Summary: totals, percentages, recomputation
    // =======================================================================================

    @Test
    fun `summary with no records starts empty with full remaining capacity`() {
        val s = summary(today = jan(5))
        assertEquals(0, s.conductedPeriods)
        assertEquals(0, s.attendedPeriods)
        assertEquals(0.0, s.attendancePercent, 0.0)
        assertEquals(0.0, s.roundedAttendancePercent, 0.0)
        assertEquals(AttendanceLevel.RED, s.status)
        assertFalse(s.hasConductedPeriods)
        // Abstract need: one period for any positive target; nominal day = 6 periods.
        assertEquals(1, s.neededPeriods)
        assertFalse(s.targetMet)
        assertEquals(1, s.daysNeededForTarget)
        assertEquals(MissLimit.Limited(0), s.safeMissable)
        assertEquals(0, s.safeMissableDays)
        assertEquals(24, s.remainingWorkingDays)
        assertEquals(144, s.remainingWorkingPeriods)
        assertEquals(100.0, s.maxPossiblePercent, delta)
        assertEquals(100.0, s.roundedMaxPossiblePercent, 0.0)
        assertTrue(s.canReachTarget)
        assertEquals(SessionCandidate(jan(5), periods = 6, isScheduled = true), s.nextSession)
        assertEquals(T0, s.lastComputed)
    }

    @Test
    fun `marking today present moves totals remaining and next session`() {
        val s = summary(records = listOf(present(jan(5))), today = jan(5))
        assertEquals(6, s.conductedPeriods)
        assertEquals(6, s.attendedPeriods)
        assertEquals(100.0, s.attendancePercent, delta)
        assertEquals(AttendanceLevel.GREEN, s.status)
        assertEquals(0, s.neededPeriods)
        assertTrue(s.targetMet)
        assertEquals(0, s.daysNeededForTarget)
        // (600 - 75*6) / 75 = 2 periods safely missable.
        assertEquals(MissLimit.Limited(2), s.safeMissable)
        assertEquals(0, s.safeMissableDays)
        assertEquals(23, s.remainingWorkingDays)
        assertEquals(138, s.remainingWorkingPeriods)
        assertEquals(100.0, s.maxPossiblePercent, delta)
        assertTrue(s.canReachTarget)
        // Today is excluded from remaining; the next opportunity is tomorrow.
        assertEquals(SessionCandidate(jan(6), periods = 6, isScheduled = true), s.nextSession)
        assertTrue(s.isTodayConducted)
        assertEquals(AttendanceStatus.PRESENT, s.todayStatus)
        assertEquals(6, s.todayPeriods)
        assertEquals(DayKind.CONDUCTED, s.todayKind)
    }

    @Test
    fun `marking today absent reports need and max possible`() {
        val s = summary(records = listOf(absent(jan(5))), today = jan(5))
        assertEquals(6, s.conductedPeriods)
        assertEquals(0, s.attendedPeriods)
        assertEquals(0.0, s.attendancePercent, 0.0)
        assertEquals(AttendanceLevel.RED, s.status)
        // (75*6 - 0) / 25 = 18 periods => ceil(18 / 6) = 3 abstract days.
        assertEquals(18, s.neededPeriods)
        assertEquals(3, s.daysNeededForTarget)
        assertEquals(MissLimit.Limited(0), s.safeMissable)
        assertEquals(23, s.remainingWorkingDays)
        assertEquals(138, s.remainingWorkingPeriods)
        // (0 + 138) / (6 + 138) = 138/144 = 95.833...%
        assertEquals(138.0 / 144.0 * 100.0, s.maxPossiblePercent, delta)
        assertEquals(95.83, s.roundedMaxPossiblePercent, 0.0)
        assertTrue(s.canReachTarget)
        assertEquals(SessionCandidate(jan(6), 6, true), s.nextSession)
        assertEquals(AttendanceStatus.ABSENT, s.todayStatus)
    }

    @Test
    fun `partial attendance only adds the attended periods`() {
        val s = summary(records = listOf(present(jan(5), total = 6, attended = 4)), today = jan(5))
        assertEquals(6, s.conductedPeriods)
        assertEquals(4, s.attendedPeriods)
        assertEquals(66.6666666667, s.attendancePercent, 1e-6)
        assertEquals(66.67, s.roundedAttendancePercent, 0.0)
        assertEquals(AttendanceLevel.RED, s.status)
        // (75*6 - 400) / 25 = 2.
        assertEquals(2, s.neededPeriods)
        assertEquals(1, s.daysNeededForTarget)
        // (4 + 138) / (6 + 138) = 142/144 = 98.611...%
        assertEquals(98.61, s.roundedMaxPossiblePercent, 0.0)
        assertTrue(s.canReachTarget)
        assertEquals(AttendanceStatus.PRESENT, s.todayStatus)
    }

    @Test
    fun `summary recomputes correctly after adding editing and deleting records`() {
        // 1. Empty.
        var s = summary(records = emptyList(), today = jan(5))
        assertEquals(0, s.conductedPeriods)
        assertEquals(0, s.attendedPeriods)

        // 2. Add present Jan 5 (6/6) -> 6/6 = 100%.
        val day1 = present(jan(5))
        s = summary(records = listOf(day1), today = jan(5))
        assertEquals(6, s.conductedPeriods)
        assertEquals(6, s.attendedPeriods)
        assertEquals(100.0, s.roundedAttendancePercent, 0.0)
        assertEquals(AttendanceLevel.GREEN, s.status)
        assertTrue(s.targetMet)

        // 3. Add absent Jan 6 -> 6/12 = 50%.
        var day2 = absent(jan(6))
        s = summary(records = listOf(day1, day2), today = jan(5))
        assertEquals(12, s.conductedPeriods)
        assertEquals(6, s.attendedPeriods)
        assertEquals(50.0, s.roundedAttendancePercent, 0.0)
        assertEquals(AttendanceLevel.RED, s.status)
        // (75*12 - 600) / 25 = 12 periods -> 2 days.
        assertEquals(12, s.neededPeriods)
        assertEquals(2, s.daysNeededForTarget)

        // 4. Edit Jan 6 to partial present 3/6 -> 9/12 = 75.0%, exactly at target (AMBER).
        day2 = present(jan(6), total = 6, attended = 3)
        s = summary(records = listOf(day1, day2), today = jan(5))
        assertEquals(12, s.conductedPeriods)
        assertEquals(9, s.attendedPeriods)
        assertEquals(75.0, s.roundedAttendancePercent, 0.0)
        assertEquals(AttendanceLevel.AMBER, s.status)
        assertTrue(s.targetMet)
        assertEquals(0, s.neededPeriods)
        assertEquals(0, s.daysNeededForTarget)

        // 5. Delete Jan 5 -> 3/6 = 50%.
        s = summary(records = listOf(day2), today = jan(5))
        assertEquals(6, s.conductedPeriods)
        assertEquals(3, s.attendedPeriods)
        assertEquals(50.0, s.roundedAttendancePercent, 0.0)
        // (75*6 - 300) / 25 = 6 periods -> 1 nominal day.
        assertEquals(6, s.neededPeriods)
        assertEquals(1, s.daysNeededForTarget)
        assertFalse(s.targetMet)
    }

    @Test
    fun `day-wise mode counts whole days and labels conversions in days`() {
        val dayWise = testSemester(
            trackingMode = TrackingMode.DAY_WISE,
            startDate = jan(5),
            endDate = jan(11),
        )
        val records = listOf(
            AttendanceRecord.present(1, jan(5), periodsTotal = 1, updatedAt = T0),
            AttendanceRecord.absent(1, jan(6), periodsTotal = 1, updatedAt = T0),
        )
        val s = summary(records = records, today = jan(7), semester = dayWise)
        assertEquals(1, s.nominalPeriodsPerDay)
        assertEquals(2, s.conductedPeriods)
        assertEquals(1, s.attendedPeriods)
        assertEquals(50.0, s.roundedAttendancePercent, 0.0)
        // (75*2 - 100) / 25 = 2 days needed; with nominal 1 => 2 days.
        assertEquals(2, s.neededPeriods)
        assertEquals(2, s.daysNeededForTarget)
        // Remaining class days from Wed Jan 7: 7, 8, 9, 10 (Sun 11 off) = 4 days.
        assertEquals(4, s.remainingWorkingDays)
        assertEquals(4, s.remainingWorkingPeriods)
        assertEquals((1 + 4).toDouble() / (2 + 4) * 100.0, s.maxPossiblePercent, delta) // 83.33%
        assertEquals(83.33, s.roundedMaxPossiblePercent, 0.0)
        assertTrue(s.canReachTarget)
        assertEquals(SessionCandidate(jan(7), periods = 1, isScheduled = true), s.nextSession)
        assertTrue(s.isTodayConducted)
        assertEquals(1, s.todayPeriods)
        assertEquals(AttendanceStatus.UNMARKED, s.todayStatus)
    }

    @Test
    fun `opening balance behaves like already conducted periods`() {
        val withOpening = testSemester(openingAttendedPeriods = 33, openingConductedPeriods = 40)
        val s = summary(today = jan(5), semester = withOpening)

        // 33/40 = 82.50%, comfortably above 75% (GREEN).
        assertEquals(40, s.conductedPeriods)
        assertEquals(33, s.attendedPeriods)
        assertEquals(82.5, s.attendancePercent, delta)
        assertEquals(82.5, s.roundedAttendancePercent, 0.0)
        assertEquals(AttendanceLevel.GREEN, s.status)
        assertEquals(0, s.neededPeriods)
        assertTrue(s.targetMet)
        // (3300 - 3000) / 75 = 4 periods = 0 days + 4 periods.
        assertEquals(MissLimit.Limited(4), s.safeMissable)
        assertEquals(0, s.safeMissableDays)
        assertEquals(24, s.remainingWorkingDays)
        assertEquals(144, s.remainingWorkingPeriods)
        // (33 + 144) / (40 + 144) = 177/184 = 96.1956...%
        assertEquals(177.0 / 184.0 * 100.0, s.maxPossiblePercent, delta)
        assertEquals(96.2, s.roundedMaxPossiblePercent, 0.0)
        assertTrue(s.canReachTarget)
        assertEquals(SessionCandidate(jan(5), 6, true), s.nextSession)

        // "What if" on the next session: attend -> 39/46, miss -> 33/46.
        val next = s.nextSession.periods
        val attend = AttendanceCalculator.predictAttendNext(s.attendedPeriods, s.conductedPeriods, next)
        assertEquals(84.78, attend.projectedPercentRounded, 0.0)
        assertEquals(2.28, attend.deltaPercent, 0.0)
        val miss = AttendanceCalculator.predictMissNext(s.attendedPeriods, s.conductedPeriods, next)
        assertEquals(71.74, miss.projectedPercentRounded, 0.0)
        assertEquals(-10.76, miss.deltaPercent, 0.0)
    }

    @Test
    fun `opening balance and records combine`() {
        val withOpening = testSemester(openingAttendedPeriods = 30, openingConductedPeriods = 40)
        val s = summary(records = listOf(present(jan(5), 6, 6), absent(jan(6), 6)), today = jan(7), semester = withOpening)
        assertEquals(52, s.conductedPeriods) // 40 + 6 + 6
        assertEquals(36, s.attendedPeriods) // 30 + 6 + 0
        assertEquals(69.23, s.roundedAttendancePercent, 0.0) // 36/52 = 69.2307...
        assertEquals(AttendanceLevel.RED, s.status)
        // (75*52 - 3600) / 25 = 12 periods -> 2 days.
        assertEquals(12, s.neededPeriods)
        assertEquals(2, s.daysNeededForTarget)
    }

    @Test
    fun `marked record keeps its period snapshot when the schedule says otherwise`() {
        // Semester says 6 periods/day, but the record was saved with 4 periods total.
        val record = present(jan(5), total = 4, attended = 4)
        val s = summary(records = listOf(record), today = jan(6))
        assertEquals(4, s.conductedPeriods)
        assertEquals(4, s.attendedPeriods)
        assertEquals(100.0, s.roundedAttendancePercent, 0.0)
        assertEquals(23, s.remainingWorkingDays)
        assertEquals(138, s.remainingWorkingPeriods) // future unmarked days use the schedule (6)
        // resolveDay keeps both numbers visible: scheduled capacity 6, counted snapshot 4.
        val day = AttendanceEngine.resolveDay(semester, null, jan(5), isHoliday = false, record = record)
        assertEquals(6, day.scheduledPeriods)
        assertEquals(4, day.countedPeriodsTotal)
    }

    @Test
    fun `target zero is always satisfied and safe missable is unlimited`() {
        val zeroTarget = testSemester(targetPercentage = 0.0)
        val s = summary(today = jan(5), semester = zeroTarget)
        assertEquals(0, s.neededPeriods)
        assertTrue(s.targetMet)
        assertEquals(MissLimit.Unlimited, s.safeMissable)
        assertEquals(0, s.safeMissableDays)
        assertEquals(AttendanceLevel.GREEN, s.status)
        assertTrue(s.canReachTarget)
        assertEquals(100.0, s.maxPossiblePercent, delta)
        assertTrue(s.canMissAtLeastOne)
    }

    // =======================================================================================
    // Semester-aware logic
    // =======================================================================================

    @Test
    fun `semester not started counts all class days as remaining`() {
        val withOpening = testSemester(openingAttendedPeriods = 12, openingConductedPeriods = 20)
        // 2026-01-01 is before the Jan 5 start date (and a Thursday).
        val s = summary(today = jan(1), semester = withOpening)
        assertTrue(s.isSemesterNotStarted)
        assertFalse(s.isSemesterEnded)
        assertEquals(DayKind.OUTSIDE_SEMESTER, s.todayKind)
        assertEquals(AttendanceStatus.UNMARKED, s.todayStatus)
        assertFalse(s.isTodayConducted)
        assertEquals(0, s.todayPeriods)
        assertEquals(24, s.remainingWorkingDays)
        assertEquals(144, s.remainingWorkingPeriods)
        assertEquals(SessionCandidate(jan(5), 6, true), s.nextSession)
        // (12 + 144) / (20 + 144) = 156/164 = 95.12%
        assertEquals(95.12, s.roundedMaxPossiblePercent, 0.0)
        assertTrue(s.canReachTarget)
    }

    @Test
    fun `semester ended has no remaining capacity and falls back to a nominal next session`() {
        val withOpening = testSemester(openingAttendedPeriods = 33, openingConductedPeriods = 40)
        val met = summary(today = LocalDate.of(2026, 2, 5), semester = withOpening)
        assertTrue(met.isSemesterEnded)
        assertFalse(met.isSemesterNotStarted)
        assertEquals(0, met.remainingWorkingDays)
        assertEquals(0, met.remainingWorkingPeriods)
        assertEquals(82.5, met.roundedAttendancePercent, 0.0)
        assertEquals(82.5, met.maxPossiblePercent, delta) // current percentage, nothing left to attend
        assertTrue(met.canReachTarget) // already met
        assertEquals(SessionCandidate(date = null, periods = 6, isScheduled = false), met.nextSession)
        assertEquals(DayKind.OUTSIDE_SEMESTER, met.todayKind)
        assertFalse(met.isTodayConducted)

        // Not met at semester end -> cannot reach, max possible stays at the current percentage.
        val notMetSemester = testSemester(openingAttendedPeriods = 20, openingConductedPeriods = 30)
        val notMet = summary(today = LocalDate.of(2026, 2, 5), semester = notMetSemester)
        assertFalse(notMet.canReachTarget)
        assertEquals(10, notMet.neededPeriods) // (2250 - 2000) / 25
        assertEquals(66.67, notMet.roundedMaxPossiblePercent, 0.0)
        assertEquals(66.67, notMet.roundedAttendancePercent, 0.0)
        assertEquals(SessionCandidate(null, 6, false), notMet.nextSession)
    }

    @Test
    fun `target reachable when remaining periods are enough`() {
        // Today Mon 2026-01-26: remaining class days = Jan 26..31 = 6 days = 36 periods.
        val withOpening = testSemester(openingAttendedPeriods = 20, openingConductedPeriods = 30) // 66.67%
        val s = summary(today = jan(26), semester = withOpening)
        assertEquals(6, s.remainingWorkingDays)
        assertEquals(36, s.remainingWorkingPeriods)
        assertEquals(10, s.neededPeriods) // (2250 - 2000) / 25
        assertEquals(2, s.daysNeededForTarget) // ceil(10 / 6)
        assertTrue(s.canReachTarget)
        // (20 + 36) / (30 + 36) = 56/66 = 84.848...%
        assertEquals(84.85, s.roundedMaxPossiblePercent, 0.0)
        assertEquals(SessionCandidate(jan(26), 6, true), s.nextSession)
    }

    @Test
    fun `target not reachable reports max possible below target`() {
        val withOpening = testSemester(openingAttendedPeriods = 10, openingConductedPeriods = 30) // 33.33%
        val s = summary(today = jan(26), semester = withOpening)
        assertEquals(6, s.remainingWorkingDays)
        assertEquals(36, s.remainingWorkingPeriods)
        // (75*30 - 1000) / 25 = 50 periods needed > 36 remaining.
        assertEquals(50, s.neededPeriods)
        assertEquals(9, s.daysNeededForTarget) // ceil(50 / 6)
        assertFalse(s.canReachTarget)
        // (10 + 36) / (30 + 36) = 46/66 = 69.696...% < 75%.
        assertEquals(69.7, s.roundedMaxPossiblePercent, 0.0)
        assertTrue(s.maxPossiblePercent < s.targetPercent)
        assertEquals(MissLimit.Limited(0), s.safeMissable)
    }

    @Test
    fun `remaining class days today through semester end after marking today`() {
        val withOpening = testSemester(openingAttendedPeriods = 20, openingConductedPeriods = 30)
        // Mark today (Jan 26) present: today is consumed, 5 days remain (Jan 27..31 = 30 periods).
        val s = summary(records = listOf(present(jan(26))), today = jan(26), semester = withOpening)
        assertEquals(36, s.conductedPeriods)
        assertEquals(26, s.attendedPeriods)
        assertEquals(72.22, s.roundedAttendancePercent, 0.0) // 26/36 = 72.222...
        assertEquals(5, s.remainingWorkingDays)
        assertEquals(30, s.remainingWorkingPeriods)
        // (75*36 - 2600) / 25 = 4 periods needed; enough capacity remains.
        assertEquals(4, s.neededPeriods)
        assertTrue(s.canReachTarget)
        // (26 + 30) / (36 + 30) = 56/66 = 84.85%.
        assertEquals(84.85, s.roundedMaxPossiblePercent, 0.0)
        assertEquals(SessionCandidate(jan(27), 6, true), s.nextSession)
    }

    @Test
    fun `reachable boundary exactly hits the target with all remaining periods`() {
        // Day-wise: opening 5/10 (50%), target 80% => need (800 - 500) / 20 = 15 days.
        val exactly15 = testSemester(
            trackingMode = TrackingMode.DAY_WISE,
            startDate = jan(5),
            endDate = jan(21), // 15 class days (Mon 5 .. Wed 21, Sundays off)
            targetPercentage = 80.0,
            openingAttendedPeriods = 5,
            openingConductedPeriods = 10,
        )
        val reachable = summary(today = jan(5), semester = exactly15)
        assertEquals(15, reachable.remainingWorkingDays)
        assertEquals(15, reachable.neededPeriods)
        assertTrue(reachable.canReachTarget)
        // (5 + 15) / (10 + 15) = 20/25 = 80% exactly.
        assertEquals(80.0, reachable.maxPossiblePercent, delta)
        assertEquals(80.0, reachable.roundedMaxPossiblePercent, 0.0)

        // One day less (end Thu 20 -> 14 class days) is not enough.
        val fourteen = exactly15.copy(endDate = jan(20))
        val unreachable = summary(today = jan(5), semester = fourteen)
        assertEquals(14, unreachable.remainingWorkingDays)
        assertEquals(15, unreachable.neededPeriods)
        assertFalse(unreachable.canReachTarget)
        // (5 + 14) / (10 + 14) = 19/24 = 79.166...%
        assertEquals(79.17, unreachable.roundedMaxPossiblePercent, 0.0)
        assertTrue(unreachable.maxPossiblePercent < 80.0)
    }

    @Test
    fun `target one hundred behaves correctly at and below full attendance`() {
        // 8/8 with target 100%: met, nothing can be missed.
        val perfect = testSemester(targetPercentage = 100.0, openingAttendedPeriods = 8, openingConductedPeriods = 8)
        val met = summary(today = jan(5), semester = perfect)
        assertTrue(met.targetMet)
        assertEquals(0, met.neededPeriods)
        assertEquals(0, met.daysNeededForTarget)
        assertTrue(met.canReachTarget)
        assertEquals(MissLimit.Limited(0), met.safeMissable)
        assertEquals(AttendanceLevel.GREEN, met.status)
        assertEquals(100.0, met.maxPossiblePercent, delta)

        // 7/8 with target 100%: unreachable no matter how many classes remain.
        val imperfect = testSemester(targetPercentage = 100.0, openingAttendedPeriods = 7, openingConductedPeriods = 8)
        val unreachable = summary(today = jan(5), semester = imperfect)
        assertFalse(unreachable.targetMet)
        assertNull(unreachable.neededPeriods)
        assertNull(unreachable.daysNeededForTarget)
        assertFalse(unreachable.canReachTarget)
        assertEquals(MissLimit.Limited(0), unreachable.safeMissable)
        assertEquals(AttendanceLevel.RED, unreachable.status)
        // (7 + 144) / (8 + 144) = 151/152 = 99.342...%
        assertEquals(99.34, unreachable.roundedMaxPossiblePercent, 0.0)
        assertTrue(unreachable.maxPossiblePercent < 100.0)
    }

    @Test
    fun `target one hundred with nothing conducted yet is reachable by attending the first class`() {
        val fresh = testSemester(targetPercentage = 100.0)
        val s = summary(today = jan(5), semester = fresh)
        assertEquals(1, s.neededPeriods)
        assertFalse(s.targetMet)
        assertTrue(s.canReachTarget)
        assertEquals(100.0, s.maxPossiblePercent, delta)
    }

    // =======================================================================================
    // Holidays, no-class days and remaining capacity
    // =======================================================================================

    @Test
    fun `remaining capacity excludes enabled holidays and no-class days`() {
        // Today Mon 2026-01-26 is a holiday; Jan 27 is NO_CLASS. Remaining: Jan 28, 29, 30, 31.
        val s = summary(records = listOf(noClass(jan(27))), today = jan(26), holidays = setOf(jan(26)))
        assertEquals(4, s.remainingWorkingDays)
        assertEquals(24, s.remainingWorkingPeriods)
        assertEquals(SessionCandidate(jan(28), 6, true), s.nextSession)
        assertEquals(DayKind.HOLIDAY, s.todayKind)
        assertEquals(AttendanceStatus.HOLIDAY, s.todayStatus)
        assertEquals(0, s.todayPeriods)
        assertFalse(s.isTodayConducted)
        assertTrue(s.canReachTarget)
    }

    @Test
    fun `holiday on a previously marked day keeps the record but excludes it from totals`() {
        // The student marked Jan 26 present, then the day became an enabled holiday.
        val withHoliday = summary(records = listOf(present(jan(26))), today = jan(26), holidays = setOf(jan(26)))
        assertEquals(0, withHoliday.conductedPeriods)
        assertEquals(0, withHoliday.attendedPeriods)
        assertEquals(0.0, withHoliday.roundedAttendancePercent, 0.0)
        // Jan 26 is excluded from remaining (holiday); Jan 27..31 = 5 days are still available.
        assertEquals(5, withHoliday.remainingWorkingDays)
        assertEquals(30, withHoliday.remainingWorkingPeriods)
        assertEquals(SessionCandidate(jan(27), 6, true), withHoliday.nextSession)

        // Disabling the holiday makes the kept record count again.
        val withoutHoliday = summary(records = listOf(present(jan(26))), today = jan(26), holidays = emptySet())
        assertEquals(6, withoutHoliday.conductedPeriods)
        assertEquals(6, withoutHoliday.attendedPeriods)
        assertEquals(100.0, withoutHoliday.roundedAttendancePercent, 0.0)
        assertEquals(5, withoutHoliday.remainingWorkingDays)
    }

    @Test
    fun `no-class record consumes a day without touching totals`() {
        val s = summary(records = listOf(noClass(jan(5))), today = jan(5))
        assertEquals(0, s.conductedPeriods)
        assertEquals(23, s.remainingWorkingDays)
        assertEquals(138, s.remainingWorkingPeriods)
        assertEquals(DayKind.NO_CLASS, s.todayKind)
        assertEquals(AttendanceStatus.NO_CLASS, s.todayStatus)
        assertEquals(0, s.todayPeriods)
        assertFalse(s.isTodayConducted)
        assertEquals(SessionCandidate(jan(6), 6, true), s.nextSession)
    }

    @Test
    fun `today on a sunday is non-working and next session is monday`() {
        // 2026-01-11 is a Sunday.
        val s = summary(today = jan(11))
        assertEquals(DayKind.NON_WORKING_DAY, s.todayKind)
        assertEquals(AttendanceStatus.UNMARKED, s.todayStatus)
        assertEquals(0, s.todayPeriods)
        assertFalse(s.isTodayConducted)
        // Jan 12..31: three full Mon-Sat weeks = 18 class days = 108 periods.
        assertEquals(18, s.remainingWorkingDays)
        assertEquals(108, s.remainingWorkingPeriods)
        assertEquals(SessionCandidate(jan(12), 6, true), s.nextSession)
    }

    // =======================================================================================
    // Weekly timetable summaries
    // =======================================================================================

    @Test
    fun `weekly timetable summary uses per-weekday periods and skips zero-period days`() {
        val weekly = weeklySemester()
        val timetable = weeklyTimetable() // Mon 6, Tue 6, Wed 0, Thu 6, Fri 6, Sat 3; default 5
        val s = summary(today = jan(5), semester = weekly, timetable = timetable)
        assertEquals(5, s.nominalPeriodsPerDay) // abstract day = periodsPerDayDefault (5)
        assertEquals(5, s.remainingWorkingDays) // Mon, Tue, Thu, Fri, Sat (Wed is no-class)
        assertEquals(27, s.remainingWorkingPeriods) // 6 + 6 + 6 + 6 + 3
        assertEquals(SessionCandidate(jan(5), 6, true), s.nextSession)
        assertTrue(s.canReachTarget)
    }

    @Test
    fun `weekly timetable summary with records computes need and max possible`() {
        val weekly = weeklySemester()
        val timetable = weeklyTimetable()
        val records = listOf(
            AttendanceRecord.present(1, jan(5), 6, 6, T0),
            AttendanceRecord.absent(1, jan(6), 6, T0),
        )
        // Today Wed Jan 7: a zero-period (no-class) day.
        val s = summary(records = records, today = jan(7), semester = weekly, timetable = timetable)
        assertEquals(12, s.conductedPeriods)
        assertEquals(6, s.attendedPeriods)
        assertEquals(50.0, s.roundedAttendancePercent, 0.0)
        // (75*12 - 600) / 25 = 12 periods; abstract days = ceil(12 / 5) = 3.
        assertEquals(12, s.neededPeriods)
        assertEquals(3, s.daysNeededForTarget)
        assertEquals(DayKind.NO_CLASS, s.todayKind)
        assertEquals(AttendanceStatus.NO_CLASS, s.todayStatus)
        assertFalse(s.isTodayConducted)
        assertEquals(0, s.todayPeriods)
        // Remaining class days from Wed 7: Thu 8 (6), Fri 9 (6), Sat 10 (3) = 3 days, 15 periods.
        assertEquals(3, s.remainingWorkingDays)
        assertEquals(15, s.remainingWorkingPeriods)
        assertEquals(SessionCandidate(jan(8), 6, true), s.nextSession)
        assertTrue(s.canReachTarget) // 12 needed <= 15 remaining
        // (6 + 15) / (12 + 15) = 21/27 = 77.777...%
        assertEquals(77.78, s.roundedMaxPossiblePercent, 0.0)
    }

    @Test
    fun `weekly timetable missing a weekday falls back to the default period count in summaries`() {
        val weekly = weeklySemester() // default 5
        val timetable = WeeklyTimetable(
            semesterId = 1,
            periodsByDay = mapOf(
                DayOfWeek.MONDAY to 6,
                DayOfWeek.TUESDAY to 6,
                DayOfWeek.WEDNESDAY to 0,
                // Thursday missing -> 5
                DayOfWeek.FRIDAY to 6,
                DayOfWeek.SATURDAY to 3,
            ),
        )
        val s = summary(today = jan(5), semester = weekly, timetable = timetable)
        // 6 + 6 + 5 + 6 + 3 = 26 periods across 5 class days.
        assertEquals(5, s.remainingWorkingDays)
        assertEquals(26, s.remainingWorkingPeriods)
    }

    // =======================================================================================
    // Remaining sessions (Plan outlook)
    // =======================================================================================

    @Test
    fun `remaining sessions lists unmarked conducted days from today through semester end`() {
        // Fixture: Jan 5..31, Mon-Sat. Today Wed Jan 7 leaves 22 class days (Jan 7..31 minus Sundays).
        val sessions = AttendanceEngine.remainingSessions(semester, null, emptyList(), emptySet(), today = jan(7))
        assertEquals(22, sessions.size)
        assertEquals(
            listOf(jan(7), jan(8), jan(9), jan(10)).map { PlannedSession(it, 6) },
            sessions.take(4),
        )
        // Sundays (Jan 11, 18, 25) never appear; every session has 6 periods in this fixture.
        assertTrue(sessions.none { it.date.dayOfWeek == DayOfWeek.SUNDAY })
        assertTrue(sessions.all { it.periods == 6 })
        assertEquals(jan(31), sessions.last().date)
        assertEquals(sessions.sumOf { it.periods }, summary(today = jan(7)).remainingWorkingPeriods)
        assertEquals(sessions.size, summary(today = jan(7)).remainingWorkingDays)
    }

    @Test
    fun `remaining sessions excludes marked days holidays and no-class overrides`() {
        val records = listOf(
            present(jan(5)),
            absent(jan(6)),
            noClass(jan(8)),
        )
        val sessions = AttendanceEngine.remainingSessions(
            semester = semester,
            timetable = null,
            records = records,
            enabledHolidayDates = setOf(jan(9)),
            today = jan(5),
        )
        // Jan 5, 6, 8, 9 are consumed; Jan 7 and Jan 10..31 minus Sundays = 20 class days.
        assertEquals(20, sessions.size)
        assertEquals(PlannedSession(jan(7), 6), sessions.first())
        assertEquals(PlannedSession(jan(31), 6), sessions.last())
        assertTrue(sessions.none { it.date in setOf(jan(5), jan(6), jan(8), jan(9)) })
        val s = summary(records = records, today = jan(5), holidays = setOf(jan(9)))
        assertEquals(20, s.remainingWorkingDays)
        assertEquals(120, s.remainingWorkingPeriods)
    }

    @Test
    fun `remaining sessions uses weekly timetable capacities and skips zero-period days`() {
        val weekly = weeklySemester() // Jan 5..11 (Mon..Sun)
        val timetable = weeklyTimetable() // Mon 6, Tue 6, Wed 0, Thu 6, Fri 6, Sat 3
        val sessions = AttendanceEngine.remainingSessions(
            semester = weekly,
            timetable = timetable,
            records = emptyList(),
            enabledHolidayDates = emptySet(),
            today = jan(5),
        )
        assertEquals(
            listOf(
                PlannedSession(jan(5), 6),
                PlannedSession(jan(6), 6),
                PlannedSession(jan(8), 6),
                PlannedSession(jan(9), 6),
                PlannedSession(jan(10), 3),
            ),
            sessions,
        )
        assertEquals(27, sessions.sumOf { it.periods })
    }

    @Test
    fun `remaining sessions skips a non-working today and is empty after semester end`() {
        // Today is Sunday Jan 11: Jan 12..31 remain = 18 class days (three Mon-Sat weeks).
        val fromSunday = AttendanceEngine.remainingSessions(semester, null, emptyList(), emptySet(), today = jan(11))
        assertEquals(18, fromSunday.size)
        assertEquals(108, fromSunday.sumOf { it.periods })

        // After the semester ends nothing remains.
        val afterEnd = AttendanceEngine.remainingSessions(semester, null, emptyList(), emptySet(), today = LocalDate.of(2026, 2, 1))
        assertTrue(afterEnd.isEmpty())

        // Day-wise mode lists 1 period per remaining class day.
        val dayWise = testSemester(trackingMode = TrackingMode.DAY_WISE, startDate = jan(5), endDate = jan(10))
        val daySessions = AttendanceEngine.remainingSessions(dayWise, null, emptyList(), emptySet(), today = jan(5))
        assertEquals(6, daySessions.size)
        assertTrue(daySessions.all { it.periods == 1 })
    }

    @Test
    fun `remaining sessions rejects foreign records and duplicate dates`() {
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceEngine.remainingSessions(
                semester,
                null,
                listOf(AttendanceRecord.present(2, jan(5), 6, 6, T0)),
                emptySet(),
                jan(5),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceEngine.remainingSessions(
                semester,
                null,
                listOf(present(jan(5)), absent(jan(5))),
                emptySet(),
                jan(5),
            )
        }
    }

    // =======================================================================================
    // Already-included marker
    // =======================================================================================

    @Test
    fun `already included marker resolves as conducted but consumes no periods`() {
        val marker = AttendanceRecord.alreadyIncluded(1, jan(5), T0)
        val day = AttendanceEngine.resolveDay(semester, null, jan(5), isHoliday = false, record = marker)
        assertEquals(DayKind.CONDUCTED, day.kind)
        assertEquals(AttendanceStatus.ALREADY_INCLUDED, day.effectiveStatus)
        assertFalse(day.isRecordCounted)
        assertEquals(6, day.scheduledPeriods)
        assertEquals(0, day.countedPeriodsTotal)
        assertEquals(0, day.countedPeriodsPresent)

        // On a non-conducted day the marker is inert like any other leftover record.
        val sunday = AttendanceEngine.resolveDay(
            semester,
            null,
            jan(11),
            isHoliday = false,
            record = AttendanceRecord.alreadyIncluded(1, jan(11), T0),
        )
        assertEquals(DayKind.NON_WORKING_DAY, sunday.kind)
        assertEquals(AttendanceStatus.UNMARKED, sunday.effectiveStatus)
        assertFalse(sunday.isRecordCounted)

        val holiday = AttendanceEngine.resolveDay(
            semester,
            null,
            jan(5),
            isHoliday = true,
            record = marker,
        )
        assertEquals(DayKind.HOLIDAY, holiday.kind)
        assertFalse(holiday.isRecordCounted)
    }

    @Test
    fun `already included day is excluded from remaining capacity and next session without changing totals`() {
        val withOpening = testSemester(openingAttendedPeriods = 30, openingConductedPeriods = 40)
        val baseline = summary(semester = withOpening, today = jan(12))
        val marker = AttendanceRecord.alreadyIncluded(1, jan(12), T0)
        val marked = summary(semester = withOpening, records = listOf(marker), today = jan(12))

        // Totals stay exactly the opening totals.
        assertEquals(40, marked.conductedPeriods)
        assertEquals(30, marked.attendedPeriods)
        assertEquals(75.0, marked.roundedAttendancePercent, 0.0)

        // Today is still conducted for UI purposes, but marked as already included.
        assertTrue(marked.isTodayConducted)
        assertEquals(DayKind.CONDUCTED, marked.todayKind)
        assertEquals(AttendanceStatus.ALREADY_INCLUDED, marked.todayStatus)
        assertEquals(6, marked.todayPeriods)

        // The day is consumed: one fewer remaining class day and six fewer remaining periods.
        assertEquals(baseline.remainingWorkingDays - 1, marked.remainingWorkingDays)
        assertEquals(baseline.remainingWorkingPeriods - 6, marked.remainingWorkingPeriods)
        assertEquals(jan(13), marked.nextSession.date)
        assertEquals(SessionCandidate(jan(13), 6, true), marked.nextSession)

        val sessions = AttendanceEngine.remainingSessions(
            semester = withOpening,
            timetable = null,
            records = listOf(marker),
            enabledHolidayDates = emptySet(),
            today = jan(12),
        )
        assertTrue(sessions.none { it.date == jan(12) })
        assertEquals(marked.remainingWorkingDays, sessions.size)
    }

    @Test
    fun `already included marker does not double count when day already passed`() {
        val withOpening = testSemester(openingAttendedPeriods = 30, openingConductedPeriods = 40)
        val marker = AttendanceRecord.alreadyIncluded(1, jan(9), T0)
        val s = summary(semester = withOpening, records = listOf(marker), today = jan(12))
        assertEquals(40, s.conductedPeriods)
        assertEquals(30, s.attendedPeriods)
        assertEquals(75.0, s.roundedAttendancePercent, 0.0)
    }

    // =======================================================================================
    // Defensive checks
    // =======================================================================================

    @Test
    fun `duplicate records for the same date are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            summary(records = listOf(present(jan(5)), absent(jan(5))), today = jan(5))
        }
    }

    @Test
    fun `records of another semester are rejected`() {
        val foreign = AttendanceRecord.present(2, jan(5), 6, 6, T0)
        assertThrows(IllegalArgumentException::class.java) { summary(records = listOf(foreign), today = jan(5)) }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceEngine.resolveDay(semester, null, jan(5), isHoliday = false, record = foreign)
        }
    }

    @Test
    fun `records outside the semester are ignored in totals`() {
        val outside = AttendanceRecord.present(1, LocalDate.of(2026, 2, 2), 6, 6, T0)
        val s = summary(records = listOf(outside), today = jan(5))
        assertEquals(0, s.conductedPeriods)
        assertEquals(0, s.attendedPeriods)
    }
}

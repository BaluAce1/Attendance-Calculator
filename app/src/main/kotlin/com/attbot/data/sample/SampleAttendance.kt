package com.attbot.data.sample

import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/**
 * Self-contained sample data for the Phase 1 Home preview.
 *
 * It is generated at runtime relative to "today" so the screen always looks alive regardless of
 * the date, and it is fed through the REAL [com.attbot.domain.calculator.AttendanceEngine] and
 * [com.attbot.domain.calculator.AttendanceCalculator] — nothing here is hard-coded into the UI.
 *
 * Scenario ("Semester 5", period-wise, 6 periods/day, Mon–Sat, target 75%):
 * - the 10 most recent class days before today: 8 full present days (48/48), 1 partial day
 *   (3/6) and 1 absent day (0/6) => 51 attended of 60 conducted = 85.00% (GREEN).
 * - today is left unmarked; the semester ends 75 days after today.
 *
 * Retained in Phase 2+ only as a deterministic fixture for `@Preview`s, UI tests and the screenshot
 * test — the production app never reads it (Home is backed by Room/DataStore repositories).
 */
object SampleAttendance {

    const val SEMESTER_ID = 1L
    const val SEMESTER_NAME = "Semester 5"
    const val PERIODS_PER_DAY = 6
    const val TARGET_PERCENTAGE = 75.0
    const val DAYS_LOOKBACK = 20
    const val DAYS_AHEAD = 75
    const val RECORDED_DAYS = 10

    val WORKING_DAYS: Set<DayOfWeek> = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
    )

    data class Snapshot(
        val semester: Semester,
        val timetable: WeeklyTimetable?,
        val records: List<AttendanceRecord>,
        val enabledHolidayDates: Set<LocalDate> = emptySet(),
    )

    fun snapshot(today: LocalDate, now: Instant): Snapshot {
        val startDate = today.minusDays(DAYS_LOOKBACK.toLong())
        val endDate = today.plusDays(DAYS_AHEAD.toLong())
        val semester = Semester(
            id = SEMESTER_ID,
            name = SEMESTER_NAME,
            startDate = startDate,
            endDate = endDate,
            isActive = true,
            trackingMode = TrackingMode.PERIOD_WISE,
            periodsPerDayDefault = PERIODS_PER_DAY,
            usesWeeklyTimetable = false,
            targetPercentage = TARGET_PERCENTAGE,
            workingDays = WORKING_DAYS,
            createdAt = now,
        )

        // The 10 most recent working days strictly before today.
        val pastClassDays = ArrayList<LocalDate>(DAYS_LOOKBACK + 1)
        var cursor = startDate
        val yesterday = today.minusDays(1)
        while (!cursor.isAfter(yesterday)) {
            if (cursor.dayOfWeek in WORKING_DAYS) pastClassDays += cursor
            cursor = cursor.plusDays(1)
        }
        val recordedDays = pastClassDays.takeLast(RECORDED_DAYS)

        val records = recordedDays.mapIndexed { index, date ->
            when {
                // 8 full days (indices 0..7).
                index < 8 -> AttendanceRecord.present(
                    semesterId = SEMESTER_ID,
                    date = date,
                    periodsTotal = PERIODS_PER_DAY,
                    periodsPresent = PERIODS_PER_DAY,
                    updatedAt = now,
                )
                // 1 partial day: attended 3 of 6.
                index == 8 -> AttendanceRecord.present(
                    semesterId = SEMESTER_ID,
                    date = date,
                    periodsTotal = PERIODS_PER_DAY,
                    periodsPresent = 3,
                    updatedAt = now,
                )
                // 1 absent day.
                else -> AttendanceRecord.absent(
                    semesterId = SEMESTER_ID,
                    date = date,
                    periodsTotal = PERIODS_PER_DAY,
                    updatedAt = now,
                )
            }
        }

        return Snapshot(
            semester = semester,
            timetable = null,
            records = records,
            enabledHolidayDates = emptySet(),
        )
    }
}

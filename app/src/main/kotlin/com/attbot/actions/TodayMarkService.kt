package com.attbot.actions

import com.attbot.domain.calculator.AttendanceEngine
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.DayKind
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.repository.AttendanceRepository
import com.attbot.domain.repository.HolidayRepository
import com.attbot.domain.repository.SemesterRepository
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.repository.TimetableRepository
import com.attbot.domain.time.TimeProvider
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** The three quick actions offered by the widget and the reminder notifications. */
enum class TodayMarkKind {
    PRESENT,
    ABSENT,
    NO_CLASS,
}

/** Outcome of a quick action; ignored actions leave every stored row untouched. */
enum class MarkOutcome {
    APPLIED,
    IGNORED,
}

/**
 * Shared quick-action writer used by the home-screen widget and reminder notifications.
 *
 * It mirrors the Home / Calendar rules exactly and validates that the action still targets the
 * *current* active semester and *today*, so tapping a stale notification or widget from another
 * day/semester can never modify the wrong date. Every write goes through
 * [AttendanceRepository.saveRecord], which recomputes the cached summary in the same Room
 * transaction.
 *
 * - [TodayMarkKind.PRESENT] / [TodayMarkKind.ABSENT]: only on a conducted, still unmarked day
 *   with at least one scheduled period. Counted marks are never overwritten from a quick action
 *   (the user must clear / edit in the app first).
 * - [TodayMarkKind.NO_CLASS]: the same rule as `CalendarViewModel.applyNoClassOverride`, applied
 *   to today — allowed on a working weekday inside the semester that is not an enabled holiday;
 *   replaces any existing record (present/absent), and is a no-op if today is already a stored
 *   `NO_CLASS` override.
 */
@Singleton
class TodayMarkService @Inject constructor(
    private val attendanceRepository: AttendanceRepository,
    private val semesterRepository: SemesterRepository,
    private val timetableRepository: TimetableRepository,
    private val holidayRepository: HolidayRepository,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider,
) {

    suspend fun mark(
        kind: TodayMarkKind,
        expectedSemesterId: Long,
        expectedDate: LocalDate,
    ): MarkOutcome {
        val semester = semesterRepository.getActiveSemester() ?: return MarkOutcome.IGNORED
        if (semester.id != expectedSemesterId) return MarkOutcome.IGNORED
        val today = timeProvider.today()
        if (today != expectedDate) return MarkOutcome.IGNORED

        val settings = settingsRepository.getSettings()
        val timetable = if (
            semester.trackingMode == TrackingMode.PERIOD_WISE && semester.usesWeeklyTimetable
        ) {
            timetableRepository.getTimetable(semester.id)
        } else {
            null
        }
        val enabledHolidayDates = holidayRepository
            .observeEnabledHolidayDates(settings.selectedStateCode)
            .first()
        val isHoliday = today in enabledHolidayDates
        val existing = attendanceRepository.getRecord(semester.id, today)

        when (kind) {
            TodayMarkKind.PRESENT, TodayMarkKind.ABSENT -> {
                val resolution = AttendanceEngine.resolveDay(
                    semester = semester,
                    timetable = timetable,
                    date = today,
                    isHoliday = isHoliday,
                    record = existing,
                )
                if (resolution.kind != DayKind.CONDUCTED) return MarkOutcome.IGNORED
                val total = resolution.scheduledPeriods
                if (total <= 0) return MarkOutcome.IGNORED
                if (resolution.effectiveStatus != AttendanceStatus.UNMARKED) return MarkOutcome.IGNORED
                val record = if (kind == TodayMarkKind.PRESENT) {
                    AttendanceRecord.present(
                        semesterId = semester.id,
                        date = today,
                        periodsTotal = total,
                        periodsPresent = total,
                        updatedAt = timeProvider.now(),
                        isAutoMarked = false,
                    )
                } else {
                    AttendanceRecord.absent(
                        semesterId = semester.id,
                        date = today,
                        periodsTotal = total,
                        updatedAt = timeProvider.now(),
                        isAutoMarked = false,
                    )
                }
                attendanceRepository.saveRecord(record)
            }

            TodayMarkKind.NO_CLASS -> {
                if (!isWorkingDayInsideSemester(semester.startDate, semester.endDate, today, semester.workingDays)) {
                    return MarkOutcome.IGNORED
                }
                if (isHoliday) return MarkOutcome.IGNORED
                if (existing?.status == AttendanceStatus.NO_CLASS) return MarkOutcome.IGNORED
                attendanceRepository.saveRecord(
                    AttendanceRecord.noClass(
                        semesterId = semester.id,
                        date = today,
                        updatedAt = timeProvider.now(),
                    ),
                )
            }
        }
        return MarkOutcome.APPLIED
    }

    private fun isWorkingDayInsideSemester(
        startDate: LocalDate,
        endDate: LocalDate,
        date: LocalDate,
        workingDays: Set<java.time.DayOfWeek>,
    ): Boolean {
        if (date.isBefore(startDate) || date.isAfter(endDate)) return false
        return date.dayOfWeek in workingDays
    }
}

package com.attbot.data.local.db

import com.attbot.domain.model.AttendanceLevel
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.AttendanceSummary
import com.attbot.domain.model.DayKind
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import com.attbot.domain.model.MissLimit
import com.attbot.domain.model.Semester
import com.attbot.domain.model.SessionCandidate
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** Pure entity <-> domain mapping. All dates/instants round-trip losslessly. */
object Mappers {

    fun SemesterEntity.toDomain(): Semester = Semester(
        id = id,
        name = name,
        startDate = LocalDate.ofEpochDay(startDateEpochDay),
        endDate = LocalDate.ofEpochDay(endDateEpochDay),
        isActive = isActive,
        trackingMode = TrackingMode.valueOf(trackingMode),
        periodsPerDayDefault = periodsPerDayDefault,
        usesWeeklyTimetable = usesWeeklyTimetable,
        targetPercentage = targetPercentage,
        workingDays = workingDays.split(',')
            .filter { it.isNotBlank() }
            .map { DayOfWeek.valueOf(it) }
            .toSet(),
        createdAt = Instant.ofEpochMilli(createdAtEpochMilli),
        openingAttendedPeriods = openingAttendedPeriods,
        openingConductedPeriods = openingConductedPeriods,
    )

    fun Semester.toEntity(): SemesterEntity = SemesterEntity(
        id = id,
        name = name,
        startDateEpochDay = startDate.toEpochDay(),
        endDateEpochDay = endDate.toEpochDay(),
        isActive = isActive,
        trackingMode = trackingMode.name,
        periodsPerDayDefault = periodsPerDayDefault,
        usesWeeklyTimetable = usesWeeklyTimetable,
        targetPercentage = targetPercentage,
        workingDays = workingDays.sortedBy { it.value }.joinToString(",") { it.name },
        createdAtEpochMilli = createdAt.toEpochMilli(),
        openingAttendedPeriods = openingAttendedPeriods,
        openingConductedPeriods = openingConductedPeriods,
    )

    fun AttendanceRecordEntity.toDomain(): AttendanceRecord = AttendanceRecord(
        semesterId = semesterId,
        date = LocalDate.ofEpochDay(dateEpochDay),
        // Unknown legacy status strings map to inert UNMARKED instead of crashing a dev install.
        status = AttendanceStatus.entries.firstOrNull { it.name == status } ?: AttendanceStatus.UNMARKED,
        periodsPresent = periodsPresent,
        periodsTotal = periodsTotal,
        isAutoMarked = isAutoMarked,
        updatedAt = Instant.ofEpochMilli(updatedAtEpochMilli),
    )

    fun AttendanceRecord.toEntity(): AttendanceRecordEntity = AttendanceRecordEntity(
        semesterId = semesterId,
        dateEpochDay = date.toEpochDay(),
        status = status.name,
        periodsPresent = periodsPresent,
        periodsTotal = periodsTotal,
        isAutoMarked = isAutoMarked,
        updatedAtEpochMilli = updatedAt.toEpochMilli(),
    )

    fun List<TimetableEntity>.toDomain(semesterId: Long): WeeklyTimetable = WeeklyTimetable(
        semesterId = semesterId,
        periodsByDay = associate { DayOfWeek.of(it.dayOfWeek) to it.periods },
    )

    fun WeeklyTimetable.toEntities(): List<TimetableEntity> = periodsByDay.map { (day, periods) ->
        TimetableEntity(semesterId = semesterId, dayOfWeek = day.value, periods = periods)
    }

    fun HolidayEntity.toDomain(): Holiday = Holiday(
        id = id,
        date = LocalDate.ofEpochDay(dateEpochDay),
        name = name,
        type = HolidayType.valueOf(type),
        stateCode = stateCode,
        year = year,
        enabled = enabled,
        source = HolidaySource.valueOf(source),
    )

    fun Holiday.toEntity(): HolidayEntity = HolidayEntity(
        id = id,
        dateEpochDay = date.toEpochDay(),
        name = name,
        type = type.name,
        stateCode = stateCode,
        year = year,
        enabled = enabled,
        source = source.name,
    )

    fun AttendanceSummary.toEntity(): SummaryEntity = SummaryEntity(
        semesterId = semesterId,
        trackingMode = trackingMode.name,
        conductedPeriods = conductedPeriods,
        attendedPeriods = attendedPeriods,
        attendancePercent = attendancePercent,
        roundedAttendancePercent = roundedAttendancePercent,
        targetPercent = targetPercent,
        status = status.name,
        neededPeriods = neededPeriods,
        targetMet = targetMet,
        safeMissableUnlimited = safeMissable is MissLimit.Unlimited,
        safeMissablePeriods = (safeMissable as? MissLimit.Limited)?.periods,
        nominalPeriodsPerDay = nominalPeriodsPerDay,
        daysNeededForTarget = daysNeededForTarget,
        safeMissableDays = safeMissableDays,
        remainingWorkingDays = remainingWorkingDays,
        remainingWorkingPeriods = remainingWorkingPeriods,
        maxPossiblePercent = maxPossiblePercent,
        roundedMaxPossiblePercent = roundedMaxPossiblePercent,
        canReachTarget = canReachTarget,
        nextSessionDateEpochDay = nextSession.date?.toEpochDay(),
        nextSessionPeriods = nextSession.periods,
        nextSessionIsScheduled = nextSession.isScheduled,
        todayEpochDay = today.toEpochDay(),
        todayKind = todayKind.name,
        todayStatus = todayStatus.name,
        todayPeriods = todayPeriods,
        isTodayConducted = isTodayConducted,
        isSemesterNotStarted = isSemesterNotStarted,
        isSemesterEnded = isSemesterEnded,
        amberMargin = amberMargin,
        lastComputedEpochMilli = lastComputed.toEpochMilli(),
    )

    fun SummaryEntity.toDomain(): AttendanceSummary = AttendanceSummary(
        semesterId = semesterId,
        trackingMode = TrackingMode.valueOf(trackingMode),
        conductedPeriods = conductedPeriods,
        attendedPeriods = attendedPeriods,
        attendancePercent = attendancePercent,
        roundedAttendancePercent = roundedAttendancePercent,
        targetPercent = targetPercent,
        status = AttendanceLevel.valueOf(status),
        neededPeriods = neededPeriods,
        targetMet = targetMet,
        safeMissable = if (safeMissableUnlimited) {
            MissLimit.Unlimited
        } else {
            MissLimit.Limited(safeMissablePeriods ?: 0)
        },
        nominalPeriodsPerDay = nominalPeriodsPerDay,
        daysNeededForTarget = daysNeededForTarget,
        safeMissableDays = safeMissableDays,
        remainingWorkingDays = remainingWorkingDays,
        remainingWorkingPeriods = remainingWorkingPeriods,
        maxPossiblePercent = maxPossiblePercent,
        roundedMaxPossiblePercent = roundedMaxPossiblePercent,
        canReachTarget = canReachTarget,
        nextSession = SessionCandidate(
            date = nextSessionDateEpochDay?.let(LocalDate::ofEpochDay),
            periods = nextSessionPeriods,
            isScheduled = nextSessionIsScheduled,
        ),
        today = LocalDate.ofEpochDay(todayEpochDay),
        todayKind = DayKind.valueOf(todayKind),
        todayStatus = AttendanceStatus.valueOf(todayStatus),
        todayPeriods = todayPeriods,
        isTodayConducted = isTodayConducted,
        isSemesterNotStarted = isSemesterNotStarted,
        isSemesterEnded = isSemesterEnded,
        amberMargin = amberMargin,
        lastComputed = Instant.ofEpochMilli(lastComputedEpochMilli),
    )
}

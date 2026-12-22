package com.attbot.domain

import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** Fixed timestamp so every engine result is fully deterministic. */
internal val T0: Instant = Instant.parse("2026-01-01T00:00:00Z")

internal val MON_SAT: Set<DayOfWeek> = setOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
    DayOfWeek.SATURDAY,
)

internal val MON_FRI: Set<DayOfWeek> = setOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
)

/** Shorthand for a 2026 date. */
internal fun jan(day: Int): LocalDate = LocalDate.of(2026, 1, day)

/**
 * Default fixture: "Semester 5", PERIOD_WISE, 6 periods/day, Mon-Sat working, target 75%,
 * 2026-01-05 (Monday) .. 2026-01-31 (Saturday) => 24 class days, 144 periods.
 */
internal fun testSemester(
    id: Long = 1L,
    name: String = "Semester 5",
    startDate: LocalDate = jan(5),
    endDate: LocalDate = jan(31),
    isActive: Boolean = true,
    trackingMode: TrackingMode = TrackingMode.PERIOD_WISE,
    periodsPerDayDefault: Int = if (trackingMode == TrackingMode.DAY_WISE) 1 else 6,
    usesWeeklyTimetable: Boolean = false,
    targetPercentage: Double = 75.0,
    workingDays: Set<DayOfWeek> = MON_SAT,
    openingAttendedPeriods: Int = 0,
    openingConductedPeriods: Int = 0,
    createdAt: Instant = T0,
): Semester = Semester(
    id = id,
    name = name,
    startDate = startDate,
    endDate = endDate,
    isActive = isActive,
    trackingMode = trackingMode,
    periodsPerDayDefault = periodsPerDayDefault,
    usesWeeklyTimetable = usesWeeklyTimetable,
    targetPercentage = targetPercentage,
    workingDays = workingDays,
    createdAt = createdAt,
    openingAttendedPeriods = openingAttendedPeriods,
    openingConductedPeriods = openingConductedPeriods,
)

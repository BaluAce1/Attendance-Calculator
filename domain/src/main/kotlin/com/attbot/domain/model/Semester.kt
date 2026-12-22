package com.attbot.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/**
 * A semester (the unit of tracking). v1 has exactly one active semester; previous semesters are
 * archived with their full per-day history.
 *
 * Invariants enforced here (the rest of the app may rely on them):
 * - `endDate >= startDate`, `workingDays` non-empty, target in `0..100`.
 * - DAY_WISE always uses [periodsPerDayDefault] == 1 and no weekly timetable: one day is one
 *   canonical period unit, which is what "days" means in day-wise mode.
 * - PERIOD_WISE uses [periodsPerDayDefault] >= 1, optionally overridden per weekday by a
 *   [WeeklyTimetable] when [usesWeeklyTimetable] is true.
 * - [openingAttendedPeriods] <= [openingConductedPeriods]: totals the user entered during
 *   onboarding for classes held before they started using AttBot.
 */
data class Semester(
    val id: Long,
    val name: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val isActive: Boolean,
    val trackingMode: TrackingMode,
    val periodsPerDayDefault: Int,
    val usesWeeklyTimetable: Boolean,
    val targetPercentage: Double,
    val workingDays: Set<DayOfWeek>,
    val createdAt: Instant,
    val openingAttendedPeriods: Int = 0,
    val openingConductedPeriods: Int = 0,
) {
    init {
        require(name.isNotBlank()) { "Semester name must not be blank" }
        require(!endDate.isBefore(startDate)) { "Semester end date ($endDate) is before start date ($startDate)" }
        require(targetPercentage.isFinite() && targetPercentage in MIN_TARGET..MAX_TARGET) {
            "Target percentage must be between 0 and 100, was $targetPercentage"
        }
        require(workingDays.isNotEmpty()) { "At least one working day is required" }
        require(periodsPerDayDefault >= 1) { "periodsPerDayDefault must be >= 1, was $periodsPerDayDefault" }
        if (trackingMode == TrackingMode.DAY_WISE) {
            require(periodsPerDayDefault == 1) {
                "DAY_WISE semesters must use periodsPerDayDefault = 1 (one day is one canonical period)"
            }
            require(!usesWeeklyTimetable) { "DAY_WISE semesters cannot use a weekly timetable" }
        }
        require(openingConductedPeriods >= 0 && openingAttendedPeriods >= 0) {
            "Opening totals must be >= 0"
        }
        require(openingAttendedPeriods <= openingConductedPeriods) {
            "Opening attended periods ($openingAttendedPeriods) cannot exceed opening conducted periods ($openingConductedPeriods)"
        }
    }

    /**
     * Nominal size of one "abstract day" used for display conversions such as
     * "days needed" / "safe missable days":
     * - DAY_WISE: 1 (the day itself is the unit).
     * - PERIOD_WISE: [periodsPerDayDefault], even when a weekly timetable is enabled.
     */
    val nominalPeriodsPerDay: Int
        get() = if (trackingMode == TrackingMode.DAY_WISE) 1 else periodsPerDayDefault

    companion object {
        const val MIN_TARGET = 0.0
        const val MAX_TARGET = 100.0
    }
}

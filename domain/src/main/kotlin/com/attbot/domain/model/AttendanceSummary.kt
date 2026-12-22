package com.attbot.domain.model

import java.time.Instant
import java.time.LocalDate

/**
 * Attendance standing shown by the gauge / status chip.
 * - [RED]: below target.
 * - [AMBER]: at or above target but within the amber margin (default 2 percentage points) —
 *   one bad day can push you below target.
 * - [GREEN]: safely above target (more than the amber margin above it), 100% attendance, or a
 *   0% target.
 */
enum class AttendanceLevel { RED, AMBER, GREEN }

/**
 * The next opportunity to attend or miss a class, used by Home's "what if" card and the
 * morning notification.
 *
 * @property date the real upcoming unmarked conducted day, or `null` when none remains.
 * @property periods periods that would be conducted (scheduled size, or the nominal day size).
 * @property isScheduled `true` when [date] is a real upcoming class day; `false` when the
 *   semester has no unmarked class day left and a *nominal* day ([Semester.nominalPeriodsPerDay])
 *   is used for abstract what-if previews.
 */
data class SessionCandidate(
    val date: LocalDate?,
    val periods: Int,
    val isScheduled: Boolean,
) {
    init {
        require(periods >= 0) { "Session periods must be >= 0, was $periods" }
        require(isScheduled == (date != null)) { "A scheduled session must have a date and vice versa" }
    }
}

/**
 * Everything Home, Calendar and the widget need to render attendance in O(1).
 *
 * All counts are canonical **periods** (day-wise mode uses 1 period per day). "Days" fields are
 * display conversions using [nominalPeriodsPerDay].
 *
 * Definitions used by [com.attbot.domain.calculator.AttendanceEngine.computeSummary]:
 * - `conductedPeriods` / `attendedPeriods`: classes held before today from onboarding (opening
 *   totals) plus every counted PRESENT/ABSENT record. Unmarked working days are NEVER silently
 *   counted as absent.
 * - `remainingWorkingDays` / `remainingWorkingPeriods`: unmarked conducted days from `today`
 *   (inclusive) through the semester end date, excluding non-working days, enabled holidays,
 *   NO_CLASS days and zero-period timetable days.
 * - `maxPossiblePercent`: percentage if every remaining period is attended.
 * - `canReachTarget`: true when the target is already met, or when the abstract needed periods
 *   fit into [remainingWorkingPeriods].
 */
data class AttendanceSummary(
    val semesterId: Long,
    val trackingMode: TrackingMode,
    val conductedPeriods: Int,
    val attendedPeriods: Int,
    /** Raw `attended * 100.0 / conducted` (0.0 when nothing was conducted). */
    val attendancePercent: Double,
    /** [attendancePercent] rounded HALF_UP to 2 decimals, exact (rational) rounding. */
    val roundedAttendancePercent: Double,
    val targetPercent: Double,
    val status: AttendanceLevel,
    /** Additional periods to attend to reach target, abstract. `null` = impossible (see docs). */
    val neededPeriods: Int?,
    val targetMet: Boolean,
    val safeMissable: MissLimit,
    val nominalPeriodsPerDay: Int,
    /** `ceil(neededPeriods / nominalPeriodsPerDay)`; `null` when [neededPeriods] is `null`. */
    val daysNeededForTarget: Int?,
    /** `floor(safeMissablePeriods / nominalPeriodsPerDay)`; 0 when unlimited. */
    val safeMissableDays: Int,
    val remainingWorkingDays: Int,
    val remainingWorkingPeriods: Int,
    val maxPossiblePercent: Double,
    val roundedMaxPossiblePercent: Double,
    val canReachTarget: Boolean,
    val nextSession: SessionCandidate,
    val today: LocalDate,
    val todayKind: DayKind,
    val todayStatus: AttendanceStatus,
    /** Scheduled periods for today when today is a conducted day, otherwise 0. */
    val todayPeriods: Int,
    /** True when today is inside the semester and is a conducted class day (marked or not). */
    val isTodayConducted: Boolean,
    val isSemesterNotStarted: Boolean,
    val isSemesterEnded: Boolean,
    val amberMargin: Double,
    val lastComputed: Instant,
) {
    val hasConductedPeriods: Boolean get() = conductedPeriods > 0

    /** True when the student can miss at least one period. Unlimited counts as missable. */
    val canMissAtLeastOne: Boolean
        get() = when (safeMissable) {
            MissLimit.Unlimited -> true
            is MissLimit.Limited -> safeMissable.periods > 0
        }
}

package com.attbot.domain.calculator

import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.DayKind
import com.attbot.domain.model.MissLimit
import java.time.LocalDate

/**
 * Result of "how many more periods must I attend to reach the target?".
 *
 * @property neededPeriods additional periods to attend. `null` means the target cannot be
 *   reached by attending more classes (target 100% after at least one absence: the student
 *   already has `conducted - attended` absences, and no amount of future attendance removes
 *   them from the ratio).
 */
data class RequiredPeriodsResult(
    val neededPeriods: Int?,
    val targetMet: Boolean,
    val conductedIsZero: Boolean,
    val currentPercent: Double,
    val targetPercent: Double,
) {
    val isReachableByAttending: Boolean get() = neededPeriods != null
}

/** Result of "how many periods can I safely miss?". */
data class SafeMissableResult(
    val limit: MissLimit,
    val currentlyBelowTarget: Boolean,
    val currentPercent: Double,
    val targetPercent: Double,
)

/**
 * Outcome of a "what if I attend / miss the next N periods" preview.
 *
 * [deltaPercent] is display-consistent: it equals [projectedPercentRounded] minus
 * [currentPercentRounded], so the numbers on screen always add up. [deltaPercentRaw] is the
 * unrounded difference of the raw percentages.
 */
data class Prediction(
    val attendNext: Boolean,
    val periodsAdded: Int,
    val attendedAfter: Int,
    val conductedAfter: Int,
    val currentPercent: Double,
    val currentPercentRounded: Double,
    val projectedPercent: Double,
    val projectedPercentRounded: Double,
    val deltaPercent: Double,
    val deltaPercentRaw: Double,
)

/**
 * One upcoming unmarked conducted class day, in chronological order (shared remaining schedule).
 *
 * @property periods scheduled periods for this day according to the semester schedule
 *   (weekly timetable / default / day-wise), always >= 1.
 */
data class PlannedSession(
    val date: LocalDate,
    val periods: Int,
) {
    init {
        require(periods >= 1) { "A planned session must have at least 1 period, was $periods" }
    }
}

/**
 * Final-standing projection after the remaining capacity of the semester is conducted, with
 * [missedPeriods] of those remaining periods missed and the rest attended.
 *
 * `attendedAfter = attended + (remainingPeriods - missedPeriods)` and
 * `conductedAfter = conducted + remainingPeriods`. [deltaPercent] is display-consistent with the
 * rounded percentages (same rule as [Prediction]).
 */
data class RemainingProjection(
    val remainingPeriods: Int,
    val missedPeriods: Int,
    val attendedAfter: Int,
    val conductedAfter: Int,
    val currentPercent: Double,
    val currentPercentRounded: Double,
    val projectedPercent: Double,
    val projectedPercentRounded: Double,
    val deltaPercent: Double,
    val deltaPercentRaw: Double,
)

/** A number of canonical periods split into whole nominal days plus leftover periods. */
data class DayPeriodBreakdown(
    val days: Int,
    val periods: Int,
)

/**
 * Fully resolved state of one calendar date.
 *
 * @property scheduledPeriods capacity according to the schedule (0 for non-conducted days).
 * @property record the stored record for the date, even if it is inert because the day is not
 *   conducted (holiday / non-working / outside semester / zero-period day).
 * @property isRecordCounted whether [record] contributed to conducted/attended totals.
 * @property effectiveStatus what the calendar should show: PRESENT/ABSENT for counted
 *   attendance, HOLIDAY, NO_CLASS, or UNMARKED. For non-working days and dates outside the
 *   semester it stays UNMARKED — use [kind] to style those.
 * @property countedPeriodsTotal conducted periods contributed by this day (0 when not counted).
 * @property countedPeriodsPresent attended periods contributed by this day.
 */
data class DayResolution(
    val date: LocalDate,
    val kind: DayKind,
    val scheduledPeriods: Int,
    val record: AttendanceRecord?,
    val isRecordCounted: Boolean,
    val effectiveStatus: AttendanceStatus,
    val countedPeriodsTotal: Int,
    val countedPeriodsPresent: Int,
) {
    val isPartial: Boolean
        get() = isRecordCounted && effectiveStatus == AttendanceStatus.PRESENT &&
            countedPeriodsPresent < countedPeriodsTotal
}

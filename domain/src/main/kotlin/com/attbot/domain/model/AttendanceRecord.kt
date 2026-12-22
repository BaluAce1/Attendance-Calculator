package com.attbot.domain.model

import java.time.Instant
import java.time.LocalDate

/**
 * One day of the semester calendar as stored by the user.
 *
 * Periods are the single canonical unit across the whole app:
 * - PERIOD_WISE: `periodsTotal` is the number of periods conducted that day (a snapshot taken
 *   when the day was marked), `periodsPresent` the number attended (0..periodsTotal).
 * - DAY_WISE: one day == one canonical period unit, so totals are 1 (or 0 for non-conducted days).
 *
 * A record for a day that later becomes non-conducted (holiday, non-working day, zero-period
 * timetable day) is *kept* but becomes inert: [com.attbot.domain.calculator.AttendanceEngine]
 * simply does not count it. Nothing is silently deleted.
 *
 * The `init` block is the single validation gate for the "attended > conducted" rule:
 * `periodsPresent` can never exceed `periodsTotal`, so no layer can persist or calculate with
 * an impossible record.
 */
data class AttendanceRecord(
    val semesterId: Long,
    val date: LocalDate,
    val status: AttendanceStatus,
    val periodsPresent: Int,
    val periodsTotal: Int,
    val isAutoMarked: Boolean = false,
    val updatedAt: Instant,
) {
    init {
        require(periodsTotal >= 0) { "periodsTotal must be >= 0, was $periodsTotal" }
        require(periodsPresent >= 0) { "periodsPresent must be >= 0, was $periodsPresent" }
        require(periodsPresent <= periodsTotal) {
            "Attended periods ($periodsPresent) cannot exceed conducted periods ($periodsTotal)"
        }
        when (status) {
            AttendanceStatus.PRESENT -> require(periodsPresent > 0) {
                "PRESENT requires at least one attended period"
            }
            AttendanceStatus.ABSENT -> require(periodsPresent == 0) {
                "ABSENT must have zero attended periods"
            }
            AttendanceStatus.ALREADY_INCLUDED -> require(periodsTotal == 0 && periodsPresent == 0) {
                "ALREADY_INCLUDED is a marker for opening totals and cannot carry periods"
            }
            AttendanceStatus.HOLIDAY,
            AttendanceStatus.NO_CLASS,
            AttendanceStatus.UNMARKED,
            -> require(periodsTotal == 0 && periodsPresent == 0) {
                "$status is a non-conducted state and cannot carry periods"
            }
        }
    }

    /** True when this record represents real attendance (full or partial). */
    val isCounted: Boolean
        get() = status.isAttendanceMarked

    /** True for a PRESENT record where at least one period was missed. */
    val isPartial: Boolean
        get() = status == AttendanceStatus.PRESENT && periodsPresent < periodsTotal

    companion object {
        /** Full or partial present day. Throws if [periodsPresent] is not in `1..periodsTotal`. */
        fun present(
            semesterId: Long,
            date: LocalDate,
            periodsTotal: Int,
            periodsPresent: Int = periodsTotal,
            updatedAt: Instant,
            isAutoMarked: Boolean = false,
        ): AttendanceRecord = AttendanceRecord(
            semesterId = semesterId,
            date = date,
            status = AttendanceStatus.PRESENT,
            periodsPresent = periodsPresent,
            periodsTotal = periodsTotal,
            isAutoMarked = isAutoMarked,
            updatedAt = updatedAt,
        )

        /** Absent day: 0 of [periodsTotal] periods. */
        fun absent(
            semesterId: Long,
            date: LocalDate,
            periodsTotal: Int,
            updatedAt: Instant,
            isAutoMarked: Boolean = false,
        ): AttendanceRecord = AttendanceRecord(
            semesterId = semesterId,
            date = date,
            status = AttendanceStatus.ABSENT,
            periodsPresent = 0,
            periodsTotal = periodsTotal,
            isAutoMarked = isAutoMarked,
            updatedAt = updatedAt,
        )

        /**
         * Marker for a conducted day that is already part of the opening totals. Stores 0/0
         * periods so it can never contribute attended/conducted counts itself.
         */
        fun alreadyIncluded(semesterId: Long, date: LocalDate, updatedAt: Instant): AttendanceRecord =
            AttendanceRecord(
                semesterId = semesterId,
                date = date,
                status = AttendanceStatus.ALREADY_INCLUDED,
                periodsPresent = 0,
                periodsTotal = 0,
                updatedAt = updatedAt,
            )

        /** User-declared holiday for a single date (day override). */
        fun holiday(semesterId: Long, date: LocalDate, updatedAt: Instant): AttendanceRecord =
            AttendanceRecord(
                semesterId = semesterId,
                date = date,
                status = AttendanceStatus.HOLIDAY,
                periodsPresent = 0,
                periodsTotal = 0,
                updatedAt = updatedAt,
            )

        /** No-class day override (e.g. teacher absent, exam break). */
        fun noClass(semesterId: Long, date: LocalDate, updatedAt: Instant): AttendanceRecord =
            AttendanceRecord(
                semesterId = semesterId,
                date = date,
                status = AttendanceStatus.NO_CLASS,
                periodsPresent = 0,
                periodsTotal = 0,
                updatedAt = updatedAt,
            )
    }
}

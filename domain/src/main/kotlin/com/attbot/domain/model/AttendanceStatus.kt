package com.attbot.domain.model

/**
 * Status stored on an [AttendanceRecord] for one date.
 *
 * - [PRESENT]: the student attended at least one period of a conducted day. A record with
 *   `periodsPresent < periodsTotal` is a *partial* day (period-wise mode).
 * - [ABSENT]: the student attended none of the conducted periods.
 * - [ALREADY_INCLUDED]: marker on a conducted day that is already part of the opening totals
 *   entered during setup. It carries 0/0 periods and is not a counted attendance record — the
 *   present/absent truth stays unknown by design; it only stops the day being counted twice or
 *   queued as an unmarked class.
 * - [HOLIDAY] / [NO_CLASS]: day overrides. They mark the day as non-conducted, carry no periods,
 *   and are the only statuses a user can pick for "classes didn't happen" (e.g. from the
 *   evening reminder's "Holiday / No class" action).
 * - [UNMARKED]: placeholder status. Never persisted as a counted record; an unmarked day simply
 *   has no record.
 */
enum class AttendanceStatus {
    UNMARKED,
    PRESENT,
    ABSENT,
    ALREADY_INCLUDED,
    HOLIDAY,
    NO_CLASS;

    /** True for the two statuses that represent real attendance being taken. */
    val isAttendanceMarked: Boolean
        get() = this == PRESENT || this == ABSENT
}

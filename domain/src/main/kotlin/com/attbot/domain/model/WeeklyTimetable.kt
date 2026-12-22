package com.attbot.domain.model

import java.time.DayOfWeek

/**
 * Weekly periods-per-day schedule for a PERIOD_WISE semester.
 *
 * - A weekday missing from [periodsByDay] falls back to [Semester.periodsPerDayDefault].
 * - A weekday mapped to `0` explicitly means "no class that day": it is treated as a
 *   non-conducted day (the same effect as a NO_CLASS override) and never enters totals.
 * - Entries for weekdays that are not in [Semester.workingDays] are ignored.
 */
data class WeeklyTimetable(
    val semesterId: Long,
    val periodsByDay: Map<DayOfWeek, Int>,
) {
    init {
        require(periodsByDay.values.all { it >= 0 }) {
            "Timetable periods must be >= 0 (use 0 for 'no class'); got ${periodsByDay.values}"
        }
    }

    fun periodsFor(dayOfWeek: DayOfWeek): Int? = periodsByDay[dayOfWeek]

    companion object {
        fun empty(semesterId: Long): WeeklyTimetable = WeeklyTimetable(semesterId, emptyMap())
    }
}

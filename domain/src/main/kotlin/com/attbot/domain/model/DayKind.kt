package com.attbot.domain.model

/**
 * Why a calendar date is (or is not) a conducted class day. Precedence, highest first:
 *
 * 1. [OUTSIDE_SEMESTER] – before start date or after end date.
 * 2. [NON_WORKING_DAY] – weekday not in the semester's working-day mask (Sunday by default).
 * 3. [HOLIDAY] – enabled holiday for the date (national / selected state / custom) or a stored
 *    HOLIDAY day-override record.
 * 4. [NO_CLASS] – stored NO_CLASS day-override record, or a weekly timetable entry of 0 periods.
 * 5. [CONDUCTED] – classes are scheduled; the day may be unmarked, present, partial or absent.
 */
enum class DayKind {
    CONDUCTED,
    NON_WORKING_DAY,
    HOLIDAY,
    NO_CLASS,
    OUTSIDE_SEMESTER,
}

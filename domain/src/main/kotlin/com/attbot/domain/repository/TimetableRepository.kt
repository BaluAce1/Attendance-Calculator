package com.attbot.domain.repository

import com.attbot.domain.model.WeeklyTimetable
import kotlinx.coroutines.flow.Flow

/** Stores the optional weekly periods-per-day timetable of a PERIOD_WISE semester. */
interface TimetableRepository {
    /** Emits the stored timetable, or an empty timetable (all weekdays fall back to default). */
    fun observeTimetable(semesterId: Long): Flow<WeeklyTimetable>

    suspend fun getTimetable(semesterId: Long): WeeklyTimetable

    /** Replaces all timetable rows of the semester with [timetable]. */
    suspend fun replaceTimetable(timetable: WeeklyTimetable)
}

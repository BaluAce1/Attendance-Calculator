package com.attbot.widget

import com.attbot.domain.model.TrackingMode
import com.attbot.domain.repository.AttendanceRepository
import com.attbot.domain.repository.HolidayRepository
import com.attbot.domain.repository.SemesterRepository
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.repository.TimetableRepository
import com.attbot.domain.time.TimeProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Reads the real Room/DataStore state for the widget (and recomputes through the pure engine).
 * Only flows are read with `first()`, so the widget never depends on Home being open.
 */
@Singleton
class WidgetStateLoader @Inject constructor(
    private val attendanceRepository: AttendanceRepository,
    private val semesterRepository: SemesterRepository,
    private val timetableRepository: TimetableRepository,
    private val holidayRepository: HolidayRepository,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider,
) {

    suspend fun load(): WidgetUiState {
        val today = timeProvider.today()
        val now = timeProvider.now()
        val semester = semesterRepository.getActiveSemester()
            ?: return WidgetStateFactory.build(null, null, emptyList(), emptySet(), today, now)
        val settings = settingsRepository.getSettings()
        val timetable = if (
            semester.trackingMode == TrackingMode.PERIOD_WISE && semester.usesWeeklyTimetable
        ) {
            timetableRepository.getTimetable(semester.id)
        } else {
            null
        }
        val records = attendanceRepository.observeRecords(semester.id).first()
        val holidays = holidayRepository.observeEnabledHolidayDates(settings.selectedStateCode).first()
        return WidgetStateFactory.build(semester, timetable, records, holidays, today, now)
    }
}

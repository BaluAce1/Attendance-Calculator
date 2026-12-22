package com.attbot.data.local.db

import com.attbot.data.local.db.Mappers.toDomain
import com.attbot.data.local.db.Mappers.toEntity
import com.attbot.domain.calculator.AttendanceEngine
import com.attbot.domain.model.Semester
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.time.TimeProvider
import javax.inject.Inject

/**
 * Recomputes and persists the cached [com.attbot.domain.model.AttendanceSummary] for a semester
 * using the pure domain engine. Callers run it **inside** the same Room transaction as the
 * mutation that invalidated the summary, so records and summary can never disagree.
 */
class SummaryCache @Inject constructor(
    private val semesterDao: SemesterDao,
    private val attendanceDao: AttendanceDao,
    private val timetableDao: TimetableDao,
    private val holidayDao: HolidayDao,
    private val summaryDao: SummaryDao,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider,
) {
    suspend fun recompute(semesterId: Long) {
        val semester = semesterDao.getById(semesterId)?.toDomain() ?: run {
            summaryDao.deleteBySemester(semesterId)
            return
        }
        val records = attendanceDao.getBySemester(semesterId).map { it.toDomain() }
        val timetable = if (semester.trackingMode == com.attbot.domain.model.TrackingMode.PERIOD_WISE && semester.usesWeeklyTimetable) {
            timetableDao.get(semesterId).toDomain(semesterId)
        } else {
            null
        }
        val stateCode = settingsRepository.getSettings().selectedStateCode
        val holidayDates = holidayDao.getAll()
            .map { it.toDomain() }
            .filter { it.enabled && it.appliesTo(stateCode) }
            .map { it.date }
            .toSet()
        val summary = AttendanceEngine.computeSummary(
            semester = semester,
            timetable = timetable,
            records = records,
            enabledHolidayDates = holidayDates,
            today = timeProvider.today(),
            lastComputed = timeProvider.now(),
        )
        summaryDao.upsert(summary.toEntity())
    }
}

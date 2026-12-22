package com.attbot.domain.repository

import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceSummary
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Single source of truth for per-day attendance records and the cached
 * [AttendanceSummary] that Home and the widget read in O(1).
 *
 * Contract for implementations:
 * - `saveRecord` / `deleteRecord` upsert/delete the record for `(semesterId, date)` and
 *   recompute + persist the semester's summary **in the same transaction**, so observers of
 *   records and of the summary never see a half-updated state.
 * - Records are unique per `(semesterId, date)`; saving the same date replaces the old record
 *   (no double counting).
 */
interface AttendanceRepository {
    fun observeRecords(semesterId: Long): Flow<List<AttendanceRecord>>

    /** Records with `date in startDate..endDate` (inclusive), for calendar month views. */
    fun observeRecordsInRange(
        semesterId: Long,
        startDate: LocalDate,
        endDate: LocalDate,
    ): Flow<List<AttendanceRecord>>

    suspend fun getRecord(semesterId: Long, date: LocalDate): AttendanceRecord?

    /** Every stored record of the semester (used by backups and semester edits). */
    suspend fun getRecords(semesterId: Long): List<AttendanceRecord>

    /** Inserts or replaces the record for `(record.semesterId, record.date)`. */
    suspend fun saveRecord(record: AttendanceRecord)

    suspend fun deleteRecord(semesterId: Long, date: LocalDate)

    fun observeSummary(semesterId: Long): Flow<AttendanceSummary?>

    suspend fun getSummary(semesterId: Long): AttendanceSummary?

    /**
     * Recomputes and caches the summary for [semesterId] in one transaction (e.g. after the
     * selected holiday state changes in settings, or at app start to refresh `today` fields).
     */
    suspend fun recomputeSummary(semesterId: Long)
}

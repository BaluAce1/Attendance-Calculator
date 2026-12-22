package com.attbot.data.repository

import androidx.room.withTransaction
import com.attbot.data.local.db.AttBotDatabase
import com.attbot.data.local.db.Mappers.toDomain
import com.attbot.data.local.db.Mappers.toEntity
import com.attbot.data.local.db.SummaryCache
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceSummary
import com.attbot.domain.repository.AttendanceRepository
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Room-backed attendance records. Every mutation and the summary recomputation it triggers run
 * inside one `withTransaction`, so observers never see records and summary out of sync.
 */
@Singleton
class RoomAttendanceRepository @Inject constructor(
    private val db: AttBotDatabase,
    private val summaryCache: SummaryCache,
) : AttendanceRepository {

    private val dao = db.attendanceDao()

    override fun observeRecords(semesterId: Long): Flow<List<AttendanceRecord>> =
        dao.observeBySemester(semesterId).map { list -> list.map { it.toDomain() } }

    override fun observeRecordsInRange(
        semesterId: Long,
        startDate: LocalDate,
        endDate: LocalDate,
    ): Flow<List<AttendanceRecord>> =
        dao.observeInRange(semesterId, startDate.toEpochDay(), endDate.toEpochDay())
            .map { list -> list.map { it.toDomain() } }

    override suspend fun getRecord(semesterId: Long, date: LocalDate): AttendanceRecord? =
        dao.getByDate(semesterId, date.toEpochDay())?.toDomain()

    override suspend fun getRecords(semesterId: Long): List<AttendanceRecord> =
        dao.getBySemester(semesterId).map { it.toDomain() }

    override suspend fun saveRecord(record: AttendanceRecord) {
        db.withTransaction {
            dao.upsert(record.toEntity())
            summaryCache.recompute(record.semesterId)
        }
    }

    override suspend fun deleteRecord(semesterId: Long, date: LocalDate) {
        db.withTransaction {
            dao.delete(semesterId, date.toEpochDay())
            summaryCache.recompute(semesterId)
        }
    }

    override fun observeSummary(semesterId: Long): Flow<AttendanceSummary?> =
        db.summaryDao().observe(semesterId).map { it?.toDomain() }

    override suspend fun getSummary(semesterId: Long): AttendanceSummary? =
        db.summaryDao().get(semesterId)?.toDomain()

    override suspend fun recomputeSummary(semesterId: Long) {
        db.withTransaction { summaryCache.recompute(semesterId) }
    }
}

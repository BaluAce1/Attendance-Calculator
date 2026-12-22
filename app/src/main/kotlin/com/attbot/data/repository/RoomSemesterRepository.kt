package com.attbot.data.repository

import androidx.room.withTransaction
import com.attbot.data.local.db.AttBotDatabase
import com.attbot.data.local.db.Mappers.toDomain
import com.attbot.data.local.db.Mappers.toEntity
import com.attbot.data.local.db.SummaryCache
import com.attbot.domain.model.Semester
import com.attbot.domain.repository.SemesterRepository
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Singleton
class RoomSemesterRepository @Inject constructor(
    private val db: AttBotDatabase,
    private val summaryCache: SummaryCache,
) : SemesterRepository {

    private val dao = db.semesterDao()

    override fun observeActiveSemester(): Flow<Semester?> =
        dao.observeActive().map { it?.toDomain() }

    override fun observeSemesters(): Flow<List<Semester>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getSemester(id: Long): Semester? = dao.getById(id)?.toDomain()

    override suspend fun getActiveSemester(): Semester? = dao.getActive()?.toDomain()

    override suspend fun getSemesters(): List<Semester> =
        dao.observeAll().first().map { it.toDomain() }

    override suspend fun createActiveSemester(semester: Semester): Long =
        db.withTransaction {
            dao.deactivateAll()
            val newId = dao.insert(semester.copy(id = 0, isActive = true).toEntity())
            // Seed the cached summary so Home has a value before the first mark.
            summaryCache.recompute(newId)
            newId
        }

    override suspend fun activateSemester(semesterId: Long) {
        db.withTransaction {
            dao.deactivateAll()
            dao.activate(semesterId)
            summaryCache.recompute(semesterId)
        }
    }

    override suspend fun updateSemester(semester: Semester) {
        db.withTransaction {
            dao.update(semester.toEntity())
            summaryCache.recompute(semester.id)
        }
    }

    override suspend fun archiveSemester(semesterId: Long, archivedAt: Instant) {
        db.withTransaction {
            dao.deactivate(semesterId)
            dao.getById(semesterId)?.let { summaryCache.recompute(it.id) }
        }
    }

    override suspend fun deleteSemester(semesterId: Long) {
        db.withTransaction {
            db.summaryDao().deleteBySemester(semesterId)
            db.timetableDao().deleteBySemester(semesterId)
            dao.deleteById(semesterId)
        }
    }
}

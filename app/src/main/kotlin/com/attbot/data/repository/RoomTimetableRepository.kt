package com.attbot.data.repository

import androidx.room.withTransaction
import com.attbot.data.local.db.AttBotDatabase
import com.attbot.data.local.db.Mappers.toDomain
import com.attbot.data.local.db.Mappers.toEntities
import com.attbot.data.local.db.SummaryCache
import com.attbot.domain.model.WeeklyTimetable
import com.attbot.domain.repository.TimetableRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class RoomTimetableRepository @Inject constructor(
    private val db: AttBotDatabase,
    private val summaryCache: SummaryCache,
) : TimetableRepository {

    private val dao = db.timetableDao()

    override fun observeTimetable(semesterId: Long): Flow<WeeklyTimetable> =
        dao.observe(semesterId).map { it.toDomain(semesterId) }

    override suspend fun getTimetable(semesterId: Long): WeeklyTimetable =
        dao.get(semesterId).toDomain(semesterId)

    override suspend fun replaceTimetable(timetable: WeeklyTimetable) {
        db.withTransaction {
            dao.deleteBySemester(timetable.semesterId)
            val rows = timetable.toEntities()
            if (rows.isNotEmpty()) dao.upsertAll(rows)
            // Period counts affect future conducted days, so keep the cached summary in step.
            summaryCache.recompute(timetable.semesterId)
        }
    }
}

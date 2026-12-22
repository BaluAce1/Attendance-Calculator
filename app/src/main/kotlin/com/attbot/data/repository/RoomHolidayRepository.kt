package com.attbot.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.attbot.data.local.db.AttBotDatabase
import com.attbot.data.local.db.Mappers.toDomain
import com.attbot.data.local.db.Mappers.toEntity
import com.attbot.data.local.db.SummaryCache
import com.attbot.data.local.seed.HolidaySeedMarker
import com.attbot.data.local.seed.HolidaySeedParser
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.repository.HolidayRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Room-backed holiday store.
 *
 * - Reads filter to holidays that apply to the selected state (national + matching state +
 *   custom all-India/state), keeping disabled rows visible to management.
 * - Every mutation (including bundled seeding) recomputes the active semester's cached summary
 *   in the same transaction, so toggling a holiday immediately updates Home/widget numbers.
 * - Bundled data is seeded idempotently with INSERT OR IGNORE: user toggles survive re-seeding.
 * - [HolidaySeedMarker] short-circuits re-seeding after the first launch, so normal app starts
 *   skip the asset read, JSON parse, inserts and summary recompute entirely.
 */
@Singleton
class RoomHolidayRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AttBotDatabase,
    private val summaryCache: SummaryCache,
    private val seedMarker: HolidaySeedMarker,
) : HolidayRepository {

    private val dao = db.holidayDao()

    override fun observeHolidays(stateCode: String?): Flow<List<Holiday>> =
        dao.observeAll().map { rows ->
            rows.map { it.toDomain() }
                .filter { it.appliesTo(stateCode) }
                .sortedWith(compareBy<Holiday> { it.date }.thenBy { it.id })
        }

    override fun observeEnabledHolidayDates(stateCode: String?): Flow<Set<LocalDate>> =
        observeHolidays(stateCode).map { list ->
            list.asSequence().filter { it.enabled }.map { it.date }.toSet()
        }

    override suspend fun getHoliday(id: String): Holiday? = dao.getById(id)?.toDomain()

    override suspend fun getAllHolidays(): List<Holiday> = dao.getAll().map { it.toDomain() }

    override suspend fun upsertHoliday(holiday: Holiday) {
        db.withTransaction {
            dao.upsert(holiday.toEntity())
            recomputeActiveSummary()
        }
    }

    override suspend fun setHolidayEnabled(holidayId: String, enabled: Boolean) {
        db.withTransaction {
            dao.setEnabled(holidayId, enabled)
            recomputeActiveSummary()
        }
    }

    override suspend fun deleteHoliday(holidayId: String) {
        db.withTransaction {
            val existing = dao.getById(holidayId) ?: return@withTransaction
            // Bundled rows are shared reference data: they can be toggled off, never deleted.
            if (existing.source == HolidaySource.BUNDLED.name) return@withTransaction
            dao.deleteById(holidayId)
            recomputeActiveSummary()
        }
    }

    override suspend fun ensureBundledHolidaysLoaded() {
        val version = HolidaySeedParser.SUPPORTED_SCHEMA_VERSION
        // Fast path after the first launch: no asset I/O, no JSON parse, no writes, no recompute.
        // Bump SUPPORTED_SCHEMA_VERSION whenever holidays.json changes so new rows get merged.
        if (seedMarker.seededVersion() >= version) return

        val source = withContext(Dispatchers.IO) {
            context.assets.open(HolidaySeedParser.BUNDLED_ASSET_NAME)
                .bufferedReader()
                .use { it.readText() }
        }
        val bundled = HolidaySeedParser.parse(source)
        db.withTransaction {
            val inserted = dao.insertIgnoreAll(bundled.map { it.toEntity() })
            // Recomputing is only needed when this launch actually added rows. The summary's
            // "today" fields are refreshed by AppStartViewModel when stale and by the first
            // resume of each process.
            if (inserted.any { it != -1L }) recomputeActiveSummary()
        }
        seedMarker.markSeeded(version)
    }

    /** Must be called inside a Room transaction; refreshes the active semester when present. */
    private suspend fun recomputeActiveSummary() {
        db.semesterDao().getActive()?.let { summaryCache.recompute(it.id) }
    }
}

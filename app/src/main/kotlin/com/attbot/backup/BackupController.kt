package com.attbot.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.attbot.data.local.db.AttBotDatabase
import com.attbot.data.local.db.Mappers.toDomain
import com.attbot.data.local.db.Mappers.toEntities
import com.attbot.data.local.db.Mappers.toEntity
import com.attbot.data.local.db.SummaryCache
import com.attbot.data.local.seed.HolidaySeedMarker
import com.attbot.domain.model.WeeklyTimetable
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.time.TimeProvider
import com.attbot.reminders.ReminderScheduler
import com.attbot.widget.WidgetUpdater
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.DayOfWeek
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Backup/restore boundary used by Settings. Keeps SAF stream I/O, JSON encoding, Room restore
 * transactions, reminder resync and widget refreshes behind one testable contract.
 */
interface BackupController {
    /** Suggested SAF file name, e.g. `attbot-backup-2026-12-22.json`. */
    fun suggestedFileName(): String

    /** Builds a full portable snapshot of the current database and settings (no derived summaries). */
    suspend fun buildBackup(): BackupFile

    /** Encodes and writes the current backup snapshot to [uri]. */
    suspend fun writeBackup(uri: Uri): Result<Unit>

    /** Reads, decodes and validates a backup JSON file from [uri]. */
    suspend fun readBackup(uri: Uri): BackupReadResult

    /**
     * Replaces all current AttBot data with [file] in one transaction, restores settings before
     * recomputing cached summaries, then resyncs reminders and refreshes widgets.
     */
    suspend fun restore(file: BackupFile): Result<Unit>

    /** Counts shown in the restore confirmation preview. */
    fun preview(file: BackupFile): BackupPreview
}

@Singleton
class RoomBackupController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val db: AttBotDatabase,
    private val settingsRepository: SettingsRepository,
    private val summaryCache: SummaryCache,
    private val reminderScheduler: ReminderScheduler,
    private val widgetUpdater: WidgetUpdater,
    private val timeProvider: TimeProvider,
    private val holidaySeedMarker: HolidaySeedMarker,
) : BackupController {

    override fun suggestedFileName(): String = "attbot-backup-${timeProvider.today()}.json"

    override suspend fun buildBackup(): BackupFile = withContext(Dispatchers.IO) {
        val semesters = db.semesterDao().observeAll().first().map { it.toDomain() }
        val records = ArrayList<AttendanceRecordBackup>()
        val timetables = ArrayList<TimetableBackup>()
        for (semester in semesters) {
            db.attendanceDao().getBySemester(semester.id).forEach { entity ->
                records += entity.toDomain().toBackup()
            }
            val timetableRows = db.timetableDao().get(semester.id)
            if (timetableRows.isNotEmpty()) {
                timetables += TimetableBackup(
                    semesterId = semester.id,
                    periodsByDay = timetableRows.associate { it.dayOfWeek to it.periods },
                )
            }
        }
        val holidays = db.holidayDao().getAll().map { it.toDomain().toBackup() }
        val settings = settingsRepository.getSettings().toBackup()
        val appVersion = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().takeUnless { it.isNullOrBlank() } ?: "unknown"

        BackupFile(
            schemaVersion = BackupCodec.CURRENT_SCHEMA_VERSION,
            appVersion = appVersion,
            exportedAt = timeProvider.now().toString(),
            semesters = semesters.map { it.toBackup() },
            records = records,
            timetables = timetables,
            holidays = holidays,
            settings = settings,
        )
    }

    override suspend fun writeBackup(uri: Uri): Result<Unit> = runCatching {
        withContext(Dispatchers.IO) {
            val encoded = BackupCodec.encode(buildBackup())
            val outputStream = context.contentResolver.openOutputStream(uri)
                ?: error("Couldn't open the selected file.")
            outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write(encoded)
            }
        }
    }.onFailure { error ->
        if (error is CancellationException) throw error
    }

    override suspend fun readBackup(uri: Uri): BackupReadResult = withContext(Dispatchers.IO) {
        val text = try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext BackupReadResult.Failure("Couldn't open the selected file.")
            inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return@withContext BackupReadResult.Failure("Couldn't read the selected file.")
        }
        BackupCodec.decode(text)
    }

    override suspend fun restore(file: BackupFile): Result<Unit> = runCatching {
        val issues = BackupCodec.validate(file)
        require(issues.isEmpty()) { issues.first() }
        val normalized = BackupCodec.normalize(file)

        // Parse and enforce all domain invariants before clearing any existing rows.
        val semesters = normalized.semesters.map { it.toDomain() }
        val records = normalized.records.map { it.toDomain() }
        val timetableEntities = normalized.timetables.flatMap { timetable ->
            WeeklyTimetable(
                semesterId = timetable.semesterId,
                periodsByDay = timetable.periodsByDay.mapKeys { (day, _) -> DayOfWeek.of(day) },
            ).toEntities()
        }
        val holidays = normalized.holidays.map { it.toDomain() }
        val settings = normalized.settings.toDomain()

        withContext(Dispatchers.IO) {
            db.withTransaction {
                db.semesterDao().deleteAll()
                db.holidayDao().deleteAll()
                semesters.forEach { db.semesterDao().insert(it.toEntity()) }
                records.forEach { db.attendanceDao().upsert(it.toEntity()) }
                if (timetableEntities.isNotEmpty()) {
                    db.timetableDao().upsertAll(timetableEntities)
                }
                if (holidays.isNotEmpty()) {
                    db.holidayDao().upsertAll(holidays.map { it.toEntity() })
                }
            }

            // The holiday table was replaced: forget the seed marker so the next app start merges
            // any bundled rows this backup predates (INSERT OR IGNORE keeps the restored toggles).
            runCatching { holidaySeedMarker.reset() }

            // SummaryCache reads selectedStateCode from settings, so restore settings first.
            settingsRepository.updateSettings { settings }

            db.withTransaction {
                semesters.forEach { summaryCache.recompute(it.id) }
            }

            runCatching { reminderScheduler.sync(settings, true) }
            runCatching { widgetUpdater.updateAll() }
            Unit
        }
    }.onFailure { error ->
        if (error is CancellationException) throw error
    }

    override fun preview(file: BackupFile): BackupPreview = BackupCodec.preview(file)
}

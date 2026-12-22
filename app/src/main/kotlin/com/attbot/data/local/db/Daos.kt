package com.attbot.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SemesterDao {
    @Query("SELECT * FROM semesters WHERE isActive = 1 LIMIT 1")
    fun observeActive(): Flow<SemesterEntity?>

    @Query("SELECT * FROM semesters ORDER BY isActive DESC, createdAtEpochMilli DESC, id DESC")
    fun observeAll(): Flow<List<SemesterEntity>>

    @Query("SELECT * FROM semesters WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SemesterEntity?

    @Query("SELECT * FROM semesters WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): SemesterEntity?

    @Query("UPDATE semesters SET isActive = 0 WHERE isActive = 1")
    suspend fun deactivateAll()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: SemesterEntity): Long

    @Update
    suspend fun update(entity: SemesterEntity)

    @Query("UPDATE semesters SET isActive = 0 WHERE id = :id")
    suspend fun deactivate(id: Long)

    @Query("UPDATE semesters SET isActive = 1 WHERE id = :id")
    suspend fun activate(id: Long)

    @Query("DELETE FROM semesters WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Used by backup restore only; cascades to records, timetable and cached summaries. */
    @Query("DELETE FROM semesters")
    suspend fun deleteAll()
}

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM attendance_records WHERE semesterId = :semesterId ORDER BY dateEpochDay ASC")
    fun observeBySemester(semesterId: Long): Flow<List<AttendanceRecordEntity>>

    @Query(
        "SELECT * FROM attendance_records WHERE semesterId = :semesterId " +
            "AND dateEpochDay BETWEEN :startEpochDay AND :endEpochDay ORDER BY dateEpochDay ASC",
    )
    fun observeInRange(
        semesterId: Long,
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records WHERE semesterId = :semesterId ORDER BY dateEpochDay ASC")
    suspend fun getBySemester(semesterId: Long): List<AttendanceRecordEntity>

    @Query("SELECT * FROM attendance_records WHERE semesterId = :semesterId AND dateEpochDay = :dateEpochDay LIMIT 1")
    suspend fun getByDate(semesterId: Long, dateEpochDay: Long): AttendanceRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AttendanceRecordEntity)

    @Query("DELETE FROM attendance_records WHERE semesterId = :semesterId AND dateEpochDay = :dateEpochDay")
    suspend fun delete(semesterId: Long, dateEpochDay: Long)
}

@Dao
interface TimetableDao {
    @Query("SELECT * FROM weekly_timetable WHERE semesterId = :semesterId ORDER BY dayOfWeek ASC")
    fun observe(semesterId: Long): Flow<List<TimetableEntity>>

    @Query("SELECT * FROM weekly_timetable WHERE semesterId = :semesterId ORDER BY dayOfWeek ASC")
    suspend fun get(semesterId: Long): List<TimetableEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TimetableEntity>)

    @Query("DELETE FROM weekly_timetable WHERE semesterId = :semesterId")
    suspend fun deleteBySemester(semesterId: Long)
}

@Dao
interface HolidayDao {
    @Query("SELECT * FROM holidays ORDER BY dateEpochDay ASC, id ASC")
    fun observeAll(): Flow<List<HolidayEntity>>

    @Query("SELECT * FROM holidays ORDER BY dateEpochDay ASC, id ASC")
    suspend fun getAll(): List<HolidayEntity>

    @Query("SELECT * FROM holidays WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): HolidayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: HolidayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<HolidayEntity>)

    /**
     * Seeds bundled rows without overwriting user toggles or edits (existing ids are kept).
     * Returns the row ids: `-1` means the row already existed and nothing changed.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreAll(entities: List<HolidayEntity>): List<Long>

    @Query("UPDATE holidays SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM holidays WHERE id = :id")
    suspend fun deleteById(id: String)

    /** Used by backup restore only; bundled rows are re-seeded on the next app start. */
    @Query("DELETE FROM holidays")
    suspend fun deleteAll()
}

@Dao
interface SummaryDao {
    @Query("SELECT * FROM attendance_summaries WHERE semesterId = :semesterId LIMIT 1")
    fun observe(semesterId: Long): Flow<SummaryEntity?>

    @Query("SELECT * FROM attendance_summaries WHERE semesterId = :semesterId LIMIT 1")
    suspend fun get(semesterId: Long): SummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SummaryEntity)

    @Query("DELETE FROM attendance_summaries WHERE semesterId = :semesterId")
    suspend fun deleteBySemester(semesterId: Long)
}

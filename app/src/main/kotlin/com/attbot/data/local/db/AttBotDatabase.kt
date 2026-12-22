package com.attbot.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase

/** Single app database. Version 1 is the Phase 2 schema (Phase 3 adds bundled holiday data only). */
@Database(
    entities = [
        SemesterEntity::class,
        AttendanceRecordEntity::class,
        TimetableEntity::class,
        HolidayEntity::class,
        SummaryEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AttBotDatabase : RoomDatabase() {
    abstract fun semesterDao(): SemesterDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun timetableDao(): TimetableDao
    abstract fun holidayDao(): HolidayDao
    abstract fun summaryDao(): SummaryDao

    companion object {
        const val NAME = "attbot.db"
    }
}

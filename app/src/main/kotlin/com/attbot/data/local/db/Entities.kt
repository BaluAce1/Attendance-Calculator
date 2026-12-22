package com.attbot.data.local.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Room row for a semester. Dates are stored as epoch days (timezone-proof), instants as epoch millis. */
@Entity(tableName = "semesters")
data class SemesterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startDateEpochDay: Long,
    val endDateEpochDay: Long,
    val isActive: Boolean,
    val trackingMode: String,
    val periodsPerDayDefault: Int,
    val usesWeeklyTimetable: Boolean,
    val targetPercentage: Double,
    /** Comma-separated ISO day names, e.g. "MONDAY,TUESDAY". */
    val workingDays: String,
    val createdAtEpochMilli: Long,
    val openingAttendedPeriods: Int,
    val openingConductedPeriods: Int,
)

/**
 * Room row for one marked day. The composite primary key `(semesterId, date)` is the database-level
 * guarantee that a date can only ever have one record per semester (upsert replaces, never doubles).
 */
@Entity(
    tableName = "attendance_records",
    primaryKeys = ["semesterId", "dateEpochDay"],
    foreignKeys = [
        ForeignKey(
            entity = SemesterEntity::class,
            parentColumns = ["id"],
            childColumns = ["semesterId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["semesterId", "dateEpochDay"])],
)
data class AttendanceRecordEntity(
    val semesterId: Long,
    val dateEpochDay: Long,
    val status: String,
    val periodsPresent: Int,
    val periodsTotal: Int,
    val isAutoMarked: Boolean,
    val updatedAtEpochMilli: Long,
)

/** Weekly timetable rows: one row per weekday that is explicitly configured (0 = no class). */
@Entity(
    tableName = "weekly_timetable",
    primaryKeys = ["semesterId", "dayOfWeek"],
    foreignKeys = [
        ForeignKey(
            entity = SemesterEntity::class,
            parentColumns = ["id"],
            childColumns = ["semesterId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class TimetableEntity(
    val semesterId: Long,
    /** java.time.DayOfWeek.value (1 = Monday .. 7 = Sunday). */
    val dayOfWeek: Int,
    val periods: Int,
)

@Entity(tableName = "holidays")
data class HolidayEntity(
    @PrimaryKey val id: String,
    val dateEpochDay: Long,
    val name: String,
    val type: String,
    val stateCode: String?,
    val year: Int,
    val enabled: Boolean,
    val source: String,
)

/** Cached [com.attbot.domain.model.AttendanceSummary] so Home and the widget read in O(1). */
@Entity(
    tableName = "attendance_summaries",
    foreignKeys = [
        ForeignKey(
            entity = SemesterEntity::class,
            parentColumns = ["id"],
            childColumns = ["semesterId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class SummaryEntity(
    @PrimaryKey val semesterId: Long,
    val trackingMode: String,
    val conductedPeriods: Int,
    val attendedPeriods: Int,
    val attendancePercent: Double,
    val roundedAttendancePercent: Double,
    val targetPercent: Double,
    val status: String,
    val neededPeriods: Int?,
    val targetMet: Boolean,
    val safeMissableUnlimited: Boolean,
    val safeMissablePeriods: Int?,
    val nominalPeriodsPerDay: Int,
    val daysNeededForTarget: Int?,
    val safeMissableDays: Int,
    val remainingWorkingDays: Int,
    val remainingWorkingPeriods: Int,
    val maxPossiblePercent: Double,
    val roundedMaxPossiblePercent: Double,
    val canReachTarget: Boolean,
    val nextSessionDateEpochDay: Long?,
    val nextSessionPeriods: Int,
    val nextSessionIsScheduled: Boolean,
    val todayEpochDay: Long,
    val todayKind: String,
    val todayStatus: String,
    val todayPeriods: Int,
    val isTodayConducted: Boolean,
    val isSemesterNotStarted: Boolean,
    val isSemesterEnded: Boolean,
    val amberMargin: Double,
    val lastComputedEpochMilli: Long,
)

package com.attbot.backup

import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import com.attbot.domain.model.Semester
import com.attbot.domain.model.ThemeMode
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.UserSettings
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable

/**
 * Portable, versioned backup format.
 *
 * The DTOs are deliberately separate from Room entities and domain models so the on-disk format
 * can stay stable while the database or the domain evolves. Dates are ISO-8601 local dates and
 * instants are ISO-8601 instants; enums are stored by name.
 *
 * Derived data (cached summaries) is **not** exported: it is recomputed from the restored
 * semesters, records, timetable and holidays after import.
 */
@Serializable
data class BackupFile(
    val schemaVersion: Int = BackupCodec.CURRENT_SCHEMA_VERSION,
    val appVersion: String,
    /** ISO-8601 instant, e.g. `2026-12-22T18:30:00Z`. */
    val exportedAt: String,
    val semesters: List<SemesterBackup>,
    val records: List<AttendanceRecordBackup>,
    val timetables: List<TimetableBackup>,
    val holidays: List<HolidayBackup>,
    val settings: SettingsBackup,
)

@Serializable
data class SemesterBackup(
    val id: Long,
    val name: String,
    val startDate: String,
    val endDate: String,
    val isActive: Boolean,
    val trackingMode: String,
    val periodsPerDayDefault: Int,
    val usesWeeklyTimetable: Boolean,
    val targetPercentage: Double,
    val workingDays: List<String>,
    val createdAt: String,
    val openingAttendedPeriods: Int,
    val openingConductedPeriods: Int,
)

@Serializable
data class AttendanceRecordBackup(
    val semesterId: Long,
    val date: String,
    val status: String,
    val periodsPresent: Int,
    val periodsTotal: Int,
    val isAutoMarked: Boolean,
    val updatedAt: String,
)

@Serializable
data class TimetableBackup(
    val semesterId: Long,
    /** `java.time.DayOfWeek.value` (1 = Monday .. 7 = Sunday) to periods. */
    val periodsByDay: Map<Int, Int>,
)

@Serializable
data class HolidayBackup(
    val id: String,
    val date: String,
    val name: String,
    val type: String,
    val stateCode: String?,
    val year: Int,
    val enabled: Boolean,
    val source: String,
)

@Serializable
data class SettingsBackup(
    val onboardingCompleted: Boolean,
    val activeSemesterId: Long?,
    val selectedStateCode: String?,
    val morningReminderEnabled: Boolean,
    val morningReminderMinuteOfDay: Int,
    val eveningReminderEnabled: Boolean,
    val eveningReminderMinuteOfDay: Int,
    val notificationsAsked: Boolean,
    val themeMode: String,
)

/** Human-facing counts shown in the restore confirmation dialog. */
data class BackupPreview(
    val semesterCount: Int,
    val recordCount: Int,
    val holidayCount: Int,
    /** ISO-8601 instant from the file, or null when it could not be parsed. */
    val exportedAt: String?,
    val appVersion: String,
)

/** Result of parsing a backup file. */
sealed interface BackupReadResult {
    data class Success(val file: BackupFile) : BackupReadResult
    data class Failure(val reason: String) : BackupReadResult
}

// ---------------------------------------------------------------------------------------------
// Domain -> backup
// ---------------------------------------------------------------------------------------------

fun Semester.toBackup(): SemesterBackup = SemesterBackup(
    id = id,
    name = name,
    startDate = startDate.toString(),
    endDate = endDate.toString(),
    isActive = isActive,
    trackingMode = trackingMode.name,
    periodsPerDayDefault = periodsPerDayDefault,
    usesWeeklyTimetable = usesWeeklyTimetable,
    targetPercentage = targetPercentage,
    workingDays = workingDays.sortedBy { it.value }.map { it.name },
    createdAt = createdAt.toString(),
    openingAttendedPeriods = openingAttendedPeriods,
    openingConductedPeriods = openingConductedPeriods,
)

fun AttendanceRecord.toBackup(): AttendanceRecordBackup = AttendanceRecordBackup(
    semesterId = semesterId,
    date = date.toString(),
    status = status.name,
    periodsPresent = periodsPresent,
    periodsTotal = periodsTotal,
    isAutoMarked = isAutoMarked,
    updatedAt = updatedAt.toString(),
)

fun Holiday.toBackup(): HolidayBackup = HolidayBackup(
    id = id,
    date = date.toString(),
    name = name,
    type = type.name,
    stateCode = stateCode,
    year = year,
    enabled = enabled,
    source = source.name,
)

fun UserSettings.toBackup(): SettingsBackup = SettingsBackup(
    onboardingCompleted = onboardingCompleted,
    activeSemesterId = activeSemesterId,
    selectedStateCode = selectedStateCode,
    morningReminderEnabled = morningReminderEnabled,
    morningReminderMinuteOfDay = morningReminderMinuteOfDay,
    eveningReminderEnabled = eveningReminderEnabled,
    eveningReminderMinuteOfDay = eveningReminderMinuteOfDay,
    notificationsAsked = notificationsAsked,
    themeMode = themeMode.name,
)

// ---------------------------------------------------------------------------------------------
// Backup -> domain (throws IllegalArgumentException on invalid values, which the caller turns
// into a readable restore failure and a rolled-back transaction)
// ---------------------------------------------------------------------------------------------

fun SemesterBackup.toDomain(): Semester = Semester(
    id = id,
    name = name,
    startDate = LocalDate.parse(startDate),
    endDate = LocalDate.parse(endDate),
    isActive = isActive,
    trackingMode = TrackingMode.valueOf(trackingMode),
    periodsPerDayDefault = periodsPerDayDefault,
    usesWeeklyTimetable = usesWeeklyTimetable,
    targetPercentage = targetPercentage,
    workingDays = workingDays.map { DayOfWeek.valueOf(it) }.toSet(),
    createdAt = Instant.parse(createdAt),
    openingAttendedPeriods = openingAttendedPeriods,
    openingConductedPeriods = openingConductedPeriods,
)

fun AttendanceRecordBackup.toDomain(): AttendanceRecord = AttendanceRecord(
    semesterId = semesterId,
    date = LocalDate.parse(date),
    status = AttendanceStatus.valueOf(status),
    periodsPresent = periodsPresent,
    periodsTotal = periodsTotal,
    isAutoMarked = isAutoMarked,
    updatedAt = Instant.parse(updatedAt),
)

fun HolidayBackup.toDomain(): Holiday = Holiday(
    id = id,
    date = LocalDate.parse(date),
    name = name,
    type = HolidayType.valueOf(type),
    stateCode = stateCode,
    year = year,
    enabled = enabled,
    source = HolidaySource.valueOf(source),
)

fun SettingsBackup.toDomain(): UserSettings = UserSettings(
    onboardingCompleted = onboardingCompleted,
    activeSemesterId = activeSemesterId,
    selectedStateCode = selectedStateCode,
    morningReminderEnabled = morningReminderEnabled,
    morningReminderMinuteOfDay = morningReminderMinuteOfDay,
    eveningReminderEnabled = eveningReminderEnabled,
    eveningReminderMinuteOfDay = eveningReminderMinuteOfDay,
    notificationsAsked = notificationsAsked,
    themeMode = ThemeMode.entries.firstOrNull { it.name == themeMode } ?: ThemeMode.SYSTEM,
)

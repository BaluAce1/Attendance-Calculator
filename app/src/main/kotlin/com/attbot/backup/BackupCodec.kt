package com.attbot.backup

import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import com.attbot.domain.model.ThemeMode
import com.attbot.domain.model.TrackingMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Pure JSON encode/decode + validation for [BackupFile]. No Android or Room APIs, so the whole
 * format is unit-testable on the JVM.
 */
object BackupCodec {

    const val CURRENT_SCHEMA_VERSION: Int = 1

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    fun decode(text: String): BackupReadResult {
        if (text.isBlank()) return BackupReadResult.Failure("This file is empty.")
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (_: SerializationException) {
            return BackupReadResult.Failure("This file isn't an AttBot backup.")
        } catch (_: IllegalArgumentException) {
            return BackupReadResult.Failure("This file isn't an AttBot backup.")
        }
        if (file.schemaVersion < 1 || file.schemaVersion > CURRENT_SCHEMA_VERSION) {
            return BackupReadResult.Failure(
                "This backup was made by a newer AttBot version. Update the app and try again.",
            )
        }
        val issues = validate(file)
        return if (issues.isEmpty()) {
            BackupReadResult.Success(file)
        } else {
            BackupReadResult.Failure(issues.first())
        }
    }

    /**
     * Returns readable problems with [file]; an empty list means it is safe to restore. Domain
     * constructors still enforce the final invariants inside the restore transaction, so anything
     * that slips through is rolled back rather than persisted.
     */
    fun validate(file: BackupFile): List<String> {
        val issues = ArrayList<String>()

        if (file.semesters.isEmpty()) issues += "This backup has no semesters."

        val semesterIds = HashSet<Long>()
        file.semesters.forEach { semester ->
            if (!semesterIds.add(semester.id)) issues += "Two semesters share id ${semester.id}."
            if (semester.name.isBlank()) issues += "A semester in this backup has no name."
            if (!isDate(semester.startDate) || !isDate(semester.endDate)) {
                issues += "A semester in this backup has an invalid date."
            }
            if (!isInstant(semester.createdAt)) {
                issues += "A semester in this backup has an invalid creation time."
            }
            if (!semester.targetPercentage.isFinite() || semester.targetPercentage !in 0.0..100.0) {
                issues += "A semester in this backup has an invalid target."
            }
            if (semester.periodsPerDayDefault < 1) {
                issues += "A semester in this backup has an invalid periods-per-day value."
            }
            if (semester.openingAttendedPeriods < 0 || semester.openingConductedPeriods < 0 ||
                semester.openingAttendedPeriods > semester.openingConductedPeriods
            ) {
                issues += "A semester in this backup has invalid opening totals."
            }
            if (semester.workingDays.isEmpty() ||
                semester.workingDays.any { runCatching { DayOfWeek.valueOf(it) }.isFailure }
            ) {
                issues += "A semester in this backup has invalid working days."
            }
            if (runCatching { TrackingMode.valueOf(semester.trackingMode) }.isFailure) {
                issues += "A semester in this backup uses an unknown tracking mode."
            }
        }

        file.records.forEach { record ->
            if (record.semesterId !in semesterIds) {
                issues += "A day in this backup belongs to a missing semester."
            }
            if (!isDate(record.date)) issues += "A day in this backup has an invalid date."
            if (runCatching { AttendanceStatus.valueOf(record.status) }.isFailure) {
                issues += "A day in this backup has an unknown status."
            }
            if (!isInstant(record.updatedAt)) issues += "A day in this backup has an invalid timestamp."
            if (record.periodsPresent < 0 || record.periodsTotal < 0 ||
                record.periodsPresent > record.periodsTotal
            ) {
                issues += "A day in this backup has impossible period counts."
            }
        }

        file.timetables.forEach { timetable ->
            if (timetable.semesterId !in semesterIds) {
                issues += "A timetable in this backup belongs to a missing semester."
            }
            timetable.periodsByDay.forEach { (day, periods) ->
                if (day !in 1..7 || periods < 0) {
                    issues += "A timetable in this backup has invalid period counts."
                }
            }
        }

        file.holidays.forEach { holiday ->
            if (holiday.id.isBlank() || holiday.name.isBlank()) {
                issues += "A holiday in this backup is missing its name."
            }
            if (!isDate(holiday.date)) issues += "A holiday in this backup has an invalid date."
            if (runCatching { HolidayType.valueOf(holiday.type) }.isFailure) {
                issues += "A holiday in this backup has an unknown type."
            }
            if (runCatching { HolidaySource.valueOf(holiday.source) }.isFailure) {
                issues += "A holiday in this backup has an unknown source."
            }
        }

        if (file.settings.morningReminderMinuteOfDay !in 0 until 24 * 60 ||
            file.settings.eveningReminderMinuteOfDay !in 0 until 24 * 60
        ) {
            issues += "This backup has invalid reminder times."
        }
        if (ThemeMode.entries.none { it.name == file.settings.themeMode }) {
            issues += "This backup has an unknown theme setting."
        }

        return issues
    }

    /**
     * Guarantees exactly one active semester and a matching `activeSemesterId`, so a hand-edited
     * or older file cannot leave the app with zero/multiple active semesters.
     */
    fun normalize(file: BackupFile): BackupFile {
        if (file.semesters.isEmpty()) return file
        val activeId = file.semesters.firstOrNull { it.isActive }?.id ?: file.semesters.first().id
        return file.copy(
            semesters = file.semesters.map { it.copy(isActive = it.id == activeId) },
            settings = file.settings.copy(
                activeSemesterId = activeId,
                onboardingCompleted = true,
            ),
        )
    }

    fun preview(file: BackupFile): BackupPreview = BackupPreview(
        semesterCount = file.semesters.size,
        recordCount = file.records.size,
        holidayCount = file.holidays.size,
        exportedAt = file.exportedAt.takeIf { isInstant(it) },
        appVersion = file.appVersion,
    )

    private fun isDate(text: String): Boolean = try {
        LocalDate.parse(text)
        true
    } catch (_: DateTimeParseException) {
        false
    }

    private fun isInstant(text: String): Boolean = try {
        Instant.parse(text)
        true
    } catch (_: DateTimeParseException) {
        false
    }
}

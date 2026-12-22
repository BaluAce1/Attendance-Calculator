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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private val now = Instant.parse("2026-12-22T06:00:00Z")

    private fun sampleBackup(): BackupFile {
        val sem1 = Semester(
            id = 1L,
            name = "Semester 5",
            startDate = LocalDate.of(2026, 1, 5),
            endDate = LocalDate.of(2026, 5, 15),
            isActive = true,
            trackingMode = TrackingMode.PERIOD_WISE,
            periodsPerDayDefault = 6,
            usesWeeklyTimetable = true,
            targetPercentage = 75.0,
            workingDays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
            createdAt = now,
            openingAttendedPeriods = 12,
            openingConductedPeriods = 18,
        )
        val sem2 = Semester(
            id = 2L,
            name = "Semester 4",
            startDate = LocalDate.of(2025, 7, 1),
            endDate = LocalDate.of(2025, 11, 30),
            isActive = false,
            trackingMode = TrackingMode.DAY_WISE,
            periodsPerDayDefault = 1,
            usesWeeklyTimetable = false,
            targetPercentage = 80.0,
            workingDays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
            createdAt = now.minusSeconds(10_000),
        )
        val records = listOf(
            AttendanceRecord(1L, LocalDate.of(2026, 1, 5), AttendanceStatus.PRESENT, 4, 6, false, now),
            AttendanceRecord.alreadyIncluded(1L, LocalDate.of(2026, 1, 6), now),
            AttendanceRecord(2L, LocalDate.of(2025, 7, 2), AttendanceStatus.ABSENT, 0, 1, false, now),
        )
        val timetables = listOf(
            TimetableBackup(semesterId = 1L, periodsByDay = mapOf(1 to 6, 2 to 5, 3 to 6, 4 to 4, 5 to 6, 6 to 0)),
        )
        val holidays = listOf(
            Holiday("in-2026-01-26", LocalDate.of(2026, 1, 26), "Republic Day", HolidayType.NATIONAL, null, 2026, false, HolidaySource.BUNDLED),
            Holiday("custom-1", LocalDate.of(2026, 2, 14), "College Fest", HolidayType.CUSTOM, null, 2026, true, HolidaySource.USER),
        )
        val settings = UserSettings(
            onboardingCompleted = true,
            activeSemesterId = 1L,
            selectedStateCode = "KA",
            morningReminderEnabled = true,
            morningReminderMinuteOfDay = 8 * 60 + 15,
            eveningReminderEnabled = false,
            eveningReminderMinuteOfDay = 19 * 60,
            notificationsAsked = true,
            themeMode = ThemeMode.DARK,
        )
        return BackupFile(
            schemaVersion = BackupCodec.CURRENT_SCHEMA_VERSION,
            appVersion = "0.1.0",
            exportedAt = now.toString(),
            semesters = listOf(sem1.toBackup(), sem2.toBackup()),
            records = records.map { it.toBackup() },
            timetables = timetables,
            holidays = holidays.map { it.toBackup() },
            settings = settings.toBackup(),
        )
    }

    @Test
    fun `round-trip preserves semesters records timetables holidays and settings`() {
        val original = sampleBackup()
        val encoded = BackupCodec.encode(original)
        val decoded = BackupCodec.decode(encoded)

        assertTrue(decoded is BackupReadResult.Success)
        val file = (decoded as BackupReadResult.Success).file
        assertEquals(original, file)
        assertEquals(AttendanceStatus.ALREADY_INCLUDED.name, file.records[1].status)
        assertEquals(ThemeMode.DARK.name, file.settings.themeMode)
        assertFalse(file.holidays[0].enabled)
    }

    @Test
    fun `rejects empty blank malformed and foreign schema versions`() {
        assertTrue(BackupCodec.decode("") is BackupReadResult.Failure)
        assertTrue(BackupCodec.decode("   ") is BackupReadResult.Failure)
        assertTrue(BackupCodec.decode("{not-json") is BackupReadResult.Failure)

        val future = BackupCodec.encode(sampleBackup().copy(schemaVersion = 99))
        val futureResult = BackupCodec.decode(future)
        assertTrue(futureResult is BackupReadResult.Failure)
        assertTrue((futureResult as BackupReadResult.Failure).reason.contains("newer AttBot version"))

        val zero = BackupCodec.encode(sampleBackup().copy(schemaVersion = 0))
        assertTrue(BackupCodec.decode(zero) is BackupReadResult.Failure)
    }

    @Test
    fun `validate catches broken references dates enums counts and settings`() {
        val base = sampleBackup()

        assertTrue(BackupCodec.validate(base).isEmpty())
        assertTrue(BackupCodec.validate(base.copy(semesters = emptyList())).any { it.contains("no semesters") })
        assertTrue(
            BackupCodec.validate(base.copy(semesters = listOf(base.semesters[0], base.semesters[0])))
                .any { it.contains("share id") },
        )
        assertTrue(
            BackupCodec.validate(base.copy(semesters = listOf(base.semesters[0].copy(name = " "))))
                .any { it.contains("no name") },
        )
        assertTrue(
            BackupCodec.validate(base.copy(semesters = listOf(base.semesters[0].copy(startDate = "bad-date"))))
                .any { it.contains("invalid date") },
        )
        assertTrue(
            BackupCodec.validate(base.copy(semesters = listOf(base.semesters[0].copy(openingAttendedPeriods = 20, openingConductedPeriods = 10))))
                .any { it.contains("opening totals") },
        )
        assertTrue(
            BackupCodec.validate(base.copy(semesters = listOf(base.semesters[0].copy(workingDays = emptyList()))))
                .any { it.contains("working days") },
        )
        assertTrue(
            BackupCodec.validate(base.copy(records = listOf(base.records[0].copy(semesterId = 999L))))
                .any { it.contains("missing semester") },
        )
        assertTrue(
            BackupCodec.validate(base.copy(records = listOf(base.records[0].copy(periodsPresent = 7, periodsTotal = 6))))
                .any { it.contains("impossible period counts") },
        )
        assertTrue(
            BackupCodec.validate(base.copy(records = listOf(base.records[0].copy(status = "BOGUS"))))
                .any { it.contains("unknown status") },
        )
        assertTrue(
            BackupCodec.validate(base.copy(timetables = listOf(TimetableBackup(999L, mapOf(1 to 4)))))
                .any { it.contains("missing semester") },
        )
        assertTrue(
            BackupCodec.validate(base.copy(timetables = listOf(TimetableBackup(1L, mapOf(8 to 4)))))
                .any { it.contains("invalid period counts") },
        )
        assertTrue(
            BackupCodec.validate(base.copy(holidays = listOf(base.holidays[0].copy(type = "NOPE"))))
                .any { it.contains("unknown type") },
        )
        assertTrue(
            BackupCodec.validate(base.copy(settings = base.settings.copy(morningReminderMinuteOfDay = 24 * 60)))
                .any { it.contains("reminder times") },
        )
        assertTrue(
            BackupCodec.validate(base.copy(settings = base.settings.copy(themeMode = "NEON")))
                .any { it.contains("unknown theme") },
        )
    }

    @Test
    fun `normalize enforces single active semester and matching settings`() {
        val base = sampleBackup()
        val noneActive = base.copy(
            semesters = base.semesters.map { it.copy(isActive = false) },
            settings = base.settings.copy(activeSemesterId = null, onboardingCompleted = false),
        )
        val normalizedNone = BackupCodec.normalize(noneActive)
        assertEquals(1, normalizedNone.semesters.count { it.isActive })
        assertEquals(normalizedNone.semesters.first().id, normalizedNone.settings.activeSemesterId)
        assertTrue(normalizedNone.settings.onboardingCompleted)

        val bothActive = base.copy(
            semesters = base.semesters.map { it.copy(isActive = true) },
            settings = base.settings.copy(activeSemesterId = 999L),
        )
        val normalizedBoth = BackupCodec.normalize(bothActive)
        assertEquals(1, normalizedBoth.semesters.count { it.isActive })
        assertEquals(1L, normalizedBoth.settings.activeSemesterId)
    }

    @Test
    fun `preview reports counts and handles invalid exportedAt`() {
        val base = sampleBackup()
        val preview = BackupCodec.preview(base)
        assertEquals(2, preview.semesterCount)
        assertEquals(3, preview.recordCount)
        assertEquals(2, preview.holidayCount)
        assertEquals(now.toString(), preview.exportedAt)
        assertEquals("0.1.0", preview.appVersion)

        val badDatePreview = BackupCodec.preview(base.copy(exportedAt = "not-an-instant"))
        assertNull(badDatePreview.exportedAt)
    }
}

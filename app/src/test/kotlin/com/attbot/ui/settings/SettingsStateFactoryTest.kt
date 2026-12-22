package com.attbot.ui.settings

import com.attbot.backup.BackupPreview
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Semester
import com.attbot.domain.model.ThemeMode
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.UserSettings
import com.attbot.reminders.ReminderKind
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure formatting, validation and banner/status rules for the Settings screen. */
class SettingsStateFactoryTest {

    private val now = Instant.parse("2026-01-12T08:00:00Z")

    private fun semester(
        id: Long = 1L,
        name: String = "Semester 5",
        isActive: Boolean = true,
        start: LocalDate = LocalDate.of(2026, 1, 5),
        end: LocalDate = LocalDate.of(2026, 5, 15),
        openingAttended: Int = 10,
        openingConducted: Int = 20,
    ) = Semester(
        id = id,
        name = name,
        startDate = start,
        endDate = end,
        isActive = isActive,
        trackingMode = TrackingMode.DAY_WISE,
        periodsPerDayDefault = 1,
        usesWeeklyTimetable = false,
        targetPercentage = 75.0,
        workingDays = SettingsStateFactory.DEFAULT_WORKING_DAYS,
        createdAt = now,
        openingAttendedPeriods = openingAttended,
        openingConductedPeriods = openingConducted,
    )

    @Test
    fun `opt-in false shows off state regardless of default toggle values`() {
        val state = SettingsStateFactory.build(
            settings = UserSettings(),
            semesterName = "Semester 5",
            notificationsAllowed = true,
            widgetPinSupported = true,
            locale = Locale.US,
        )
        assertFalse(state.remindersOptedIn)
        assertEquals("Off", state.reminderStatusChip)
        assertFalse(state.showPermissionBanner)
        assertEquals("AttBot · Semester 5", state.subtitle)
        assertEquals("8:00 AM", state.morningTimeText)
        assertEquals("6:30 PM", state.eveningTimeText)
        assertTrue(state.widgetPinSupported)
        assertEquals("Add widget", state.widgetButtonLabel)
    }

    @Test
    fun `opted in with permission is on and hides the banner`() {
        val state = SettingsStateFactory.build(
            settings = UserSettings(notificationsAsked = true),
            semesterName = "",
            notificationsAllowed = true,
            widgetPinSupported = false,
            locale = Locale.US,
        )
        assertEquals("On", state.reminderStatusChip)
        assertFalse(state.showPermissionBanner)
        assertEquals("AttBot · Settings", state.subtitle)
        assertFalse(state.widgetPinSupported)
        assertEquals("", state.widgetButtonLabel)
        assertTrue(state.widgetHint.contains("Long-press"))
    }

    @Test
    fun `blocked permission with any enabled reminder shows banner and blocked chip`() {
        val state = SettingsStateFactory.build(
            settings = UserSettings(notificationsAsked = true),
            semesterName = "Semester 5",
            notificationsAllowed = false,
            widgetPinSupported = true,
            locale = Locale.US,
        )
        assertEquals("Blocked", state.reminderStatusChip)
        assertTrue(state.showPermissionBanner)
    }

    @Test
    fun `both toggles off shows paused and no permission banner`() {
        val state = SettingsStateFactory.build(
            settings = UserSettings(
                notificationsAsked = true,
                morningReminderEnabled = false,
                eveningReminderEnabled = false,
            ),
            semesterName = "Semester 5",
            notificationsAllowed = false,
            widgetPinSupported = true,
            locale = Locale.US,
        )
        assertEquals("Paused", state.reminderStatusChip)
        assertFalse(state.showPermissionBanner)
    }

    @Test
    fun `theme options and semester rows format accurately`() {
        val active = semester(id = 2L, name = "Semester 5", isActive = true)
        val archived = semester(id = 1L, name = "Semester 4", isActive = false)
        val single = SettingsStateFactory.build(
            settings = UserSettings(themeMode = ThemeMode.DARK),
            semesterName = active.name,
            notificationsAllowed = true,
            widgetPinSupported = true,
            activeSemester = active,
            semesters = listOf(active),
            locale = Locale.US,
        )
        assertEquals(ThemeMode.DARK, single.themeMode)
        assertTrue(single.themeOptions.single { it.mode == ThemeMode.DARK }.selected)
        assertFalse(single.themeOptions.single { it.mode == ThemeMode.LIGHT }.selected)
        assertFalse(single.semesters.single().canDelete)
        assertTrue(single.openingTotalsText.contains("10 / 20 days"))
        assertTrue(single.openingTotalsText.contains("Target 75%"))

        val multi = SettingsStateFactory.build(
            settings = UserSettings(themeMode = ThemeMode.LIGHT),
            semesterName = active.name,
            notificationsAllowed = true,
            widgetPinSupported = true,
            activeSemester = active,
            semesters = listOf(active, archived),
            locale = Locale.US,
        )
        assertTrue(multi.semesters.all { it.canDelete })
        assertEquals("Active", multi.semesters[0].statusChip)
        assertEquals("Archived", multi.semesters[1].statusChip)
        assertEquals("Delete Semester 4", multi.semesters[1].deleteContentDescription)
    }

    @Test
    fun `restore preview formats singular plural and invalid timestamps`() {
        val preview = SettingsStateFactory.formatRestorePreview(
            fileName = "attbot.json",
            preview = BackupPreview(
                semesterCount = 1,
                recordCount = 12,
                holidayCount = 1,
                exportedAt = "2026-01-12T08:00:00Z",
                appVersion = "0.1.0",
            ),
            zoneId = ZoneOffset.UTC,
        )
        assertEquals("attbot.json", preview.fileName)
        assertEquals("1 semester, 12 records, 1 holiday", preview.summaryText)
        assertEquals("Exported 12 Jan 2026, 8:00 AM · v0.1.0", preview.exportedAtText)
        assertEquals("This replaces all current AttBot data.", preview.warning)

        val unknown = SettingsStateFactory.formatRestorePreview(
            fileName = "old.json",
            preview = BackupPreview(2, 0, 3, null, "0.1.0"),
        )
        assertEquals("2 semesters, 0 records, 3 holidays", unknown.summaryText)
        assertTrue(unknown.exportedAtText.contains("Unknown date"))
    }

    @Test
    fun `semester editor computes breakdown and warnings for marker clearing and outside dates`() {
        val sem = semester(
            start = LocalDate.of(2026, 1, 5),
            end = LocalDate.of(2026, 1, 31),
            openingAttended = 5,
            openingConducted = 10,
        )
        val records = listOf(
            AttendanceRecord.present(1L, LocalDate.of(2026, 1, 5), periodsTotal = 1, periodsPresent = 1, updatedAt = now),
            AttendanceRecord.absent(1L, LocalDate.of(2026, 1, 6), periodsTotal = 1, updatedAt = now),
            AttendanceRecord.alreadyIncluded(1L, LocalDate.of(2026, 1, 7), now),
            AttendanceRecord.present(1L, LocalDate.of(2026, 2, 2), periodsTotal = 1, periodsPresent = 1, updatedAt = now),
        )
        val editor = SettingsStateFactory.editSemesterEditor(sem, records)
        assertEquals("Base 5 / 10 + Calendar 1 / 2 = 6 / 12 days", editor.breakdownText)
        assertTrue(editor.warnings.any { it.contains("outside this date range") })
        assertFalse(editor.warnings.any { it.contains("Already included") })

        val zeroed = SettingsStateFactory.enrichEditor(editor.copy(attended = "0", conducted = "0"), records)
        assertEquals("Base 0 / 0 + Calendar 1 / 2 = 1 / 2 days", zeroed.breakdownText)
        assertTrue(zeroed.warnings.any { it.contains("clear 1 \"Already included\" mark") })
    }

    @Test
    fun `validateEditor enforces all invariants with clear error strings`() {
        val valid = SettingsStateFactory.newSemesterEditor(
            existingCount = 1,
            today = LocalDate.of(2026, 1, 12),
            defaultTarget = 75.0,
        )
        val (parsed, noErrors) = SettingsStateFactory.validateEditor(valid)
        assertNotNull(parsed)
        assertTrue(noErrors.isEmpty())
        assertEquals("Semester 2", parsed!!.name)

        val invalid = valid.copy(
            name = " ",
            startDate = "2026-05-01",
            endDate = "2026-04-01",
            target = "120",
            attended = "5",
            conducted = "3",
            workingDays = emptySet(),
        )
        val (nullParsed, errors) = SettingsStateFactory.validateEditor(invalid)
        assertNull(nullParsed)
        assertTrue(errors.contains("Enter a semester name."))
        assertTrue(errors.contains("End date can't be before start date."))
        assertTrue(errors.contains("Target must be between 0 and 100."))
        assertTrue(errors.contains("Attended can't be more than conducted."))
        assertTrue(errors.contains("Pick at least one working day."))

        val neg = valid.copy(attended = "-1", conducted = "-2", startDate = "nope")
        val (_, negErrors) = SettingsStateFactory.validateEditor(neg)
        assertTrue(negErrors.contains("Attended must be 0 or more."))
        assertTrue(negErrors.contains("Conducted must be 0 or more."))
        assertTrue(negErrors.contains("Enter start date as YYYY-MM-DD."))
    }

    @Test
    fun `deleteConfirm copy distinguishes active and archived semesters`() {
        val activeConfirm = SettingsStateFactory.deleteConfirm(semester(name = "Sem 5", isActive = true))
        assertTrue(activeConfirm.warning.contains("Another semester will become active."))
        val archivedConfirm = SettingsStateFactory.deleteConfirm(semester(name = "Sem 4", isActive = false))
        assertFalse(archivedConfirm.warning.contains("Another semester will become active."))
    }

    @Test
    fun `time formatting follows the locale and wraps within a day`() {
        assertEquals("8:00 AM", SettingsStateFactory.formatTime(480, Locale.US))
        assertEquals("6:30 PM", SettingsStateFactory.formatTime(1110, Locale.US))
        assertEquals("12:00 AM", SettingsStateFactory.formatTime(0, Locale.US))
        assertEquals("12:05 PM", SettingsStateFactory.formatTime(725, Locale.US))
        assertEquals("11:55 PM", SettingsStateFactory.formatTime(1435, Locale.US))
    }

    @Test
    fun `time dialog snaps to five minutes and steps wrap`() {
        val roundedDown = SettingsStateFactory.timeDialog(ReminderKind.MORNING, 8 * 60 + 32)
        assertEquals(8, roundedDown.hour)
        assertEquals(30, roundedDown.minute)
        assertEquals("8:30 AM", roundedDown.timeText)

        val roundedUp = SettingsStateFactory.timeDialog(ReminderKind.MORNING, 8 * 60 + 33)
        assertEquals(8, roundedUp.hour)
        assertEquals(35, roundedUp.minute)
        assertEquals("8:35 AM", roundedUp.timeText)

        val wrapped = SettingsStateFactory.timeDialog(ReminderKind.MORNING, 23 * 60 + 58)
        assertEquals(0, wrapped.hour)
        assertEquals(0, wrapped.minute)
        assertEquals("12:00 AM", wrapped.timeText)

        val dialog = SettingsStateFactory.timeDialog(ReminderKind.MORNING, 8 * 60 + 35)
        assertEquals("Morning reminder time", dialog.title)
        assertEquals(8, dialog.hour)
        assertEquals(35, dialog.minute)
        assertEquals("8:35 AM", dialog.timeText)
        assertTrue(dialog.subtitle.contains("conducted class days"))

        val evening = SettingsStateFactory.timeDialog(ReminderKind.EVENING, 18 * 60 + 30)
        assertEquals("Evening reminder time", evening.title)
        assertEquals(18, evening.hour)
        assertEquals(30, evening.minute)
        assertTrue(evening.subtitle.contains("still unmarked"))

        assertEquals(0, SettingsStateFactory.adjustHour(23, 1))
        assertEquals(23, SettingsStateFactory.adjustHour(0, -1))
        assertEquals(0, SettingsStateFactory.adjustMinute(55, 1))
        assertEquals(55, SettingsStateFactory.adjustMinute(0, -1))

        val updated = SettingsStateFactory.timeDialogAfter(dialog, 23, 55)
        assertEquals("11:55 PM", updated.timeText)
        assertEquals(23, updated.hour)
        assertEquals(55, updated.minute)
    }

    @Test
    fun `dayShortLabel returns three letter weekday`() {
        assertEquals("Mon", SettingsStateFactory.dayShortLabel(DayOfWeek.MONDAY))
        assertEquals("Sun", SettingsStateFactory.dayShortLabel(DayOfWeek.SUNDAY))
    }
}

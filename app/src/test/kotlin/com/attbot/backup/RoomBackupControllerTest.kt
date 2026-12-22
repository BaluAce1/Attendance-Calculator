package com.attbot.backup

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import com.attbot.domain.model.Semester
import com.attbot.domain.model.ThemeMode
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomBackupControllerTest {

    private val today = LocalDate.of(2026, 1, 15)
    private val now = Instant.parse("2026-01-15T08:00:00Z")
    private val clock = FixedTimeProvider(today, now)
    private lateinit var graph: TestGraph
    private lateinit var controller: RoomBackupController
    private lateinit var tempFile: File

    @Before
    fun setUp() {
        graph = TestGraph(clock)
        controller = RoomBackupController(
            context = ApplicationProvider.getApplicationContext(),
            db = graph.db,
            settingsRepository = graph.settingsRepository,
            summaryCache = graph.summaryCache,
            reminderScheduler = graph.reminderScheduler,
            widgetUpdater = graph.widgetUpdater,
            timeProvider = clock,
            holidaySeedMarker = graph.holidaySeedMarker,
        )
        tempFile = File.createTempFile("attbot-backup-test", ".json")
    }

    @After
    fun tearDown() {
        tempFile.delete()
        graph.close()
    }

    @Test
    fun `suggestedFileName uses current date`() {
        assertEquals("attbot-backup-2026-01-15.json", controller.suggestedFileName())
    }

    @Test
    fun `build encode decode and restore round-trips all data and replaces extra rows`() = runBlocking {
        // Seed two semesters (one archived, one active), records incl. ALREADY_INCLUDED,
        // a weekly timetable, holidays (one disabled bundled + one custom), and settings.
        val oldId = graph.semesterRepository.createActiveSemester(
            Semester(
                id = 0,
                name = "Semester 4",
                startDate = LocalDate.of(2025, 7, 1),
                endDate = LocalDate.of(2025, 11, 30),
                isActive = true,
                trackingMode = TrackingMode.DAY_WISE,
                periodsPerDayDefault = 1,
                usesWeeklyTimetable = false,
                targetPercentage = 80.0,
                workingDays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                createdAt = now.minusSeconds(86_400),
            ),
        )
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(oldId, LocalDate.of(2025, 7, 2), periodsTotal = 1, periodsPresent = 1, updatedAt = now),
        )
        val activeId = graph.semesterRepository.createActiveSemester(
            Semester(
                id = 0,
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
                openingAttendedPeriods = 6,
                openingConductedPeriods = 12,
            ),
        )
        graph.timetableRepository.replaceTimetable(
            WeeklyTimetable(
                semesterId = activeId,
                periodsByDay = mapOf(
                    DayOfWeek.MONDAY to 6,
                    DayOfWeek.TUESDAY to 5,
                    DayOfWeek.WEDNESDAY to 6,
                    DayOfWeek.THURSDAY to 4,
                    DayOfWeek.FRIDAY to 6,
                ),
            ),
        )
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(activeId, LocalDate.of(2026, 1, 5), periodsTotal = 6, periodsPresent = 5, updatedAt = now),
        )
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.alreadyIncluded(activeId, LocalDate.of(2026, 1, 6), now),
        )
        graph.holidayRepository.upsertHoliday(
            Holiday(
                id = "custom-fest",
                date = LocalDate.of(2026, 1, 14),
                name = "State Holiday",
                type = HolidayType.STATE,
                stateCode = "KA",
                year = 2026,
                enabled = true,
                source = HolidaySource.USER,
            ),
        )
        graph.holidayRepository.setHolidayEnabled("custom-fest", true)
        graph.settingsRepository.updateSettings {
            it.copy(
                onboardingCompleted = true,
                activeSemesterId = activeId,
                selectedStateCode = "KA",
                morningReminderEnabled = true,
                morningReminderMinuteOfDay = 8 * 60 + 20,
                eveningReminderEnabled = false,
                eveningReminderMinuteOfDay = 19 * 60 + 10,
                notificationsAsked = true,
                themeMode = ThemeMode.DARK,
            )
        }

        // Write snapshot to a real file URI and read it back.
        val uri = Uri.fromFile(tempFile)
        val writeResult = controller.writeBackup(uri)
        assertTrue(writeResult.isSuccess)
        val readResult = controller.readBackup(uri)
        assertTrue(readResult is BackupReadResult.Success)
        val backup = (readResult as BackupReadResult.Success).file

        // Mutate the database and settings with extra data to verify replace-all restore.
        val extraId = graph.semesterRepository.createActiveSemester(
            Semester(
                id = 0,
                name = "Extra Semester",
                startDate = LocalDate.of(2026, 6, 1),
                endDate = LocalDate.of(2026, 8, 1),
                isActive = true,
                trackingMode = TrackingMode.DAY_WISE,
                periodsPerDayDefault = 1,
                usesWeeklyTimetable = false,
                targetPercentage = 75.0,
                workingDays = setOf(DayOfWeek.MONDAY),
                createdAt = now.plusSeconds(3_600),
            ),
        )
        graph.holidayRepository.upsertHoliday(
            Holiday("extra-hol", LocalDate.of(2026, 6, 2), "Extra", HolidayType.CUSTOM, null, 2026, true, HolidaySource.USER),
        )
        graph.settingsRepository.updateSettings {
            it.copy(themeMode = ThemeMode.LIGHT, selectedStateCode = "MH", activeSemesterId = extraId)
        }
        graph.reminderScheduler.clear()
        val widgetsBefore = graph.widgetUpdater.updateCount

        val restoreResult = controller.restore(backup)
        assertTrue(restoreResult.isSuccess)

        val restoredSemesters = graph.semesterRepository.getSemesters()
        assertEquals(2, restoredSemesters.size)
        assertEquals(setOf("Semester 4", "Semester 5"), restoredSemesters.map { it.name }.toSet())
        assertEquals("Semester 5", graph.semesterRepository.getActiveSemester()?.name)

        val restoredRecords = graph.attendanceRepository.getRecords(activeId)
        assertEquals(2, restoredRecords.size)
        assertTrue(restoredRecords.any { it.status == AttendanceStatus.ALREADY_INCLUDED })

        val restoredTimetable = graph.timetableRepository.getTimetable(activeId)
        assertEquals(5, restoredTimetable.periodsByDay[DayOfWeek.TUESDAY])

        val restoredHolidays = graph.holidayRepository.getAllHolidays()
        assertEquals(1, restoredHolidays.size)
        assertEquals("custom-fest", restoredHolidays.single().id)
        assertFalse(restoredHolidays.any { it.id == "extra-hol" })

        val restoredSettings = graph.settingsRepository.getSettings()
        assertEquals(ThemeMode.DARK, restoredSettings.themeMode)
        assertEquals("KA", restoredSettings.selectedStateCode)
        assertEquals(activeId, restoredSettings.activeSemesterId)
        assertEquals(8 * 60 + 20, restoredSettings.morningReminderMinuteOfDay)
        assertFalse(restoredSettings.eveningReminderEnabled)

        val summary = graph.db.summaryDao().get(activeId)
        assertNotNull(summary)
        // Opening 6/12 + Jan 5 present 5/6 = 11/18.
        assertEquals(11, summary!!.attendedPeriods)
        assertEquals(18, summary.conductedPeriods)

        assertEquals(1, graph.reminderScheduler.syncCalls.size)
        assertTrue(graph.reminderScheduler.syncCalls.single().second)
        assertEquals(widgetsBefore + 1, graph.widgetUpdater.updateCount)
    }

    @Test
    fun `readBackup returns readable failure for missing file`() = runBlocking {
        val missing = Uri.fromFile(File(tempFile.parentFile, "does-not-exist-attbot.json"))
        val result = controller.readBackup(missing)
        assertTrue(result is BackupReadResult.Failure)
        assertEquals("Couldn't read the selected file.", (result as BackupReadResult.Failure).reason)
    }
}

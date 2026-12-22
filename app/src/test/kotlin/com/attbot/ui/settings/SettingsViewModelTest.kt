package com.attbot.ui.settings

import android.net.Uri
import com.attbot.backup.BackupCodec
import com.attbot.backup.BackupFile
import com.attbot.backup.BackupReadResult
import com.attbot.backup.toBackup
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.Semester
import com.attbot.domain.model.ThemeMode
import com.attbot.domain.model.TrackingMode
import com.attbot.reminders.ReminderKind
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ViewModel tests for Settings: state formatting, reminder opt-in, per-kind toggles, the 5-minute
 * time editor, permission/pin refresh, and the guarantee that every persisted change triggers an
 * immediate WorkManager sync with the active-semester flag.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsViewModelTest {

    private val today = LocalDate.of(2026, 1, 12)
    private val now = Instant.parse("2026-01-12T08:00:00Z")
    private val clock = FixedTimeProvider(today, now)
    private lateinit var graph: TestGraph
    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        Dispatchers.setMain(Dispatchers.Unconfined)
        graph = TestGraph(clock)
    }

    @After
    fun tearDown() {
        graph.close()
        Dispatchers.resetMain()
        Locale.setDefault(previousLocale)
    }

    private fun createSemester(): Long = runBlocking {
        graph.semesterRepository.createActiveSemester(
            Semester(
                id = 0,
                name = "Semester 5",
                startDate = LocalDate.of(2026, 1, 5),
                endDate = LocalDate.of(2026, 1, 31),
                isActive = true,
                trackingMode = TrackingMode.DAY_WISE,
                periodsPerDayDefault = 1,
                usesWeeklyTimetable = false,
                targetPercentage = 75.0,
                workingDays = setOf(
                    DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
                ),
                createdAt = now,
            ),
        )
    }

    private suspend fun SettingsViewModel.awaitState(
        predicate: (SettingsUiState) -> Boolean,
    ): SettingsUiState = withTimeout(5_000) { uiState.filterNotNull().first(predicate) }

    private suspend fun SettingsViewModel.awaitDialog(
        predicate: (ReminderTimeDialogUi) -> Boolean = { true },
    ): ReminderTimeDialogUi = withTimeout(5_000) { timeDialog.filterNotNull().first(predicate) }

    /**
     * The persisted state can reach `uiState` a moment before the launched sync appends to the
     * fake's list (the same coroutine does both), so tests that assert sync calls wait for them too.
     */
    private suspend fun awaitSync(predicate: (List<Pair<com.attbot.domain.model.UserSettings, Boolean>>) -> Boolean) {
        withTimeout(5_000) {
            while (!predicate(graph.reminderScheduler.syncCalls)) yield()
        }
    }

    @Test
    fun `starts in off state with default times and syncs on creation`() = runBlocking {
        val vm = graph.settingsViewModel()
        val state = vm.awaitState { it.subtitle == "AttBot · Settings" }
        assertFalse(state.remindersOptedIn)
        assertEquals("Off", state.reminderStatusChip)
        assertEquals("8:00 AM", state.morningTimeText)
        assertEquals("6:30 PM", state.eveningTimeText)
        assertTrue(state.notificationsAllowed)
        assertFalse(state.showPermissionBanner)
        assertTrue(state.widgetPinSupported)
        assertEquals("Add widget", state.widgetButtonLabel)
        // Init sync fired once with defaults + no active semester yet.
        awaitSync { it.size == 1 }
        assertFalse(graph.reminderScheduler.syncCalls.single().second)
    }

    @Test
    fun `enable reminders persists opt-in and syncs with active semester flag`() = runBlocking {
        createSemester()
        val vm = graph.settingsViewModel()
        vm.awaitState { it.subtitle == "AttBot · Semester 5" }
        awaitSync { it.size == 1 }
        graph.reminderScheduler.clear()

        vm.enableReminders()

        val state = vm.awaitState { it.remindersOptedIn }
        assertEquals("On", state.reminderStatusChip)
        assertTrue(graph.settingsRepository.current.notificationsAsked)
        awaitSync { it.size == 1 }
        val sync = graph.reminderScheduler.syncCalls.single()
        assertTrue(sync.second)
        assertTrue(sync.first.notificationsAsked)
        assertTrue(sync.first.morningReminderEnabled)
        assertTrue(sync.first.eveningReminderEnabled)
    }

    @Test
    fun `toggles each reminder independently and syncs every change`() = runBlocking {
        createSemester()
        val vm = graph.settingsViewModel()
        vm.awaitState { it.subtitle == "AttBot · Semester 5" }
        vm.enableReminders()
        vm.awaitState { it.remindersOptedIn }
        awaitSync { it.size == 2 }
        graph.reminderScheduler.clear()

        vm.setReminderEnabled(ReminderKind.MORNING, false)
        vm.awaitState { it.remindersOptedIn && !it.morningEnabled }
        assertFalse(graph.settingsRepository.current.morningReminderEnabled)
        assertTrue(graph.settingsRepository.current.eveningReminderEnabled)
        awaitSync { it.size == 1 }

        vm.setReminderEnabled(ReminderKind.EVENING, false)
        val paused = vm.awaitState { it.remindersOptedIn && !it.eveningEnabled }
        assertEquals("Paused", paused.reminderStatusChip)
        awaitSync { it.size == 2 }
        assertTrue(graph.reminderScheduler.syncCalls.all { it.second })

        vm.setReminderEnabled(ReminderKind.MORNING, true)
        val on = vm.awaitState { it.morningEnabled }
        assertEquals("On", on.reminderStatusChip)
        awaitSync { it.size == 3 }
        assertTrue(graph.reminderScheduler.syncCalls.last().first.morningReminderEnabled)
        assertFalse(graph.reminderScheduler.syncCalls.last().first.eveningReminderEnabled)
    }

    @Test
    fun `time editor steps hour and minute with wrapping and saves`() = runBlocking {
        createSemester()
        val vm = graph.settingsViewModel()
        vm.awaitState { it.subtitle == "AttBot · Semester 5" }
        vm.enableReminders()
        vm.awaitState { it.remindersOptedIn }
        awaitSync { it.size == 2 }
        graph.reminderScheduler.clear()

        vm.openTimeEditor(ReminderKind.MORNING)
        val opened = vm.awaitDialog()
        assertEquals(ReminderKind.MORNING, opened.kind)
        assertEquals(8, opened.hour)
        assertEquals(0, opened.minute)
        assertEquals("8:00 AM", opened.timeText)

        vm.incrementMinute()
        assertEquals("8:05 AM", vm.awaitDialog { it.minute == 5 }.timeText)
        vm.decrementMinute()
        vm.decrementMinute()
        // Minute wraps within the hour; the independent hour stepper changes the hour.
        assertEquals("8:55 AM", vm.awaitDialog { it.minute == 55 }.timeText)
        vm.incrementHour()
        assertEquals("9:55 AM", vm.awaitDialog { it.hour == 9 }.timeText)
        vm.incrementMinute()
        assertEquals("9:00 AM", vm.awaitDialog { it.minute == 0 && it.hour == 9 }.timeText)

        // Move to 12:00 AM and then one step earlier on each wheel -> 11:55 PM.
        repeat(9) { vm.decrementHour() }
        val midnight = vm.awaitDialog { it.hour == 0 }
        assertEquals("12:00 AM", midnight.timeText)
        vm.decrementHour()
        vm.decrementMinute()
        val wrapped = vm.awaitDialog { it.hour == 23 && it.minute == 55 }
        assertEquals("11:55 PM", wrapped.timeText)

        vm.saveTime()
        vm.awaitState { it.morningTimeText == "11:55 PM" }
        assertNull(vm.timeDialog.value)
        assertEquals(23 * 60 + 55, graph.settingsRepository.current.morningReminderMinuteOfDay)
        awaitSync { it.lastOrNull()?.first?.morningReminderMinuteOfDay == 23 * 60 + 55 }
    }

    @Test
    fun `dismissing the editor discards changes`() = runBlocking {
        val vm = graph.settingsViewModel()
        vm.awaitState { it.subtitle == "AttBot · Settings" }
        vm.enableReminders()
        vm.awaitState { it.remindersOptedIn }

        vm.openTimeEditor(ReminderKind.EVENING)
        vm.awaitDialog()
        vm.incrementHour()
        vm.awaitDialog { it.hour == 19 }
        vm.dismissTimeEditor()

        assertNull(vm.timeDialog.value)
        assertEquals(18 * 60 + 30, graph.settingsRepository.current.eveningReminderMinuteOfDay)
    }

    @Test
    fun `editor snaps stored times to five minute steps`() = runBlocking {
        graph.settingsRepository.updateSettings {
            it.copy(notificationsAsked = true, morningReminderMinuteOfDay = 8 * 60 + 33)
        }
        val vm = graph.settingsViewModel()
        vm.awaitState { it.remindersOptedIn }
        vm.openTimeEditor(ReminderKind.MORNING)
        val dialog = vm.awaitDialog()
        assertEquals(35, dialog.minute)
        assertEquals("8:35 AM", dialog.timeText)
    }

    @Test
    fun `refresh picks up permission and launcher pin changes and re-syncs`() = runBlocking {
        createSemester()
        val vm = graph.settingsViewModel()
        vm.awaitState { it.subtitle == "AttBot · Semester 5" }
        vm.enableReminders()
        vm.awaitState { it.remindersOptedIn }

        graph.notificationGate.allowed = false
        vm.onNotificationPermissionResult()
        val blocked = vm.awaitState { it.showPermissionBanner }
        assertEquals("Blocked", blocked.reminderStatusChip)
        assertFalse(blocked.notificationsAllowed)

        graph.notificationGate.allowed = true
        vm.refresh()
        val restored = vm.awaitState { !it.showPermissionBanner }
        assertEquals("On", restored.reminderStatusChip)

        graph.widgetPinManager.supported = false
        vm.refresh()
        val unpinned = vm.awaitState { !it.widgetPinSupported }
        assertEquals("", unpinned.widgetButtonLabel)
        assertTrue(unpinned.widgetHint.startsWith("Long-press your home screen"))
    }

    @Test
    fun `banner hides when reminders are paused even if notifications are blocked`() = runBlocking {
        val vm = graph.settingsViewModel()
        vm.awaitState { it.subtitle == "AttBot · Settings" }
        vm.enableReminders()
        vm.awaitState { it.remindersOptedIn }
        vm.setReminderEnabled(ReminderKind.MORNING, false)
        vm.setReminderEnabled(ReminderKind.EVENING, false)
        vm.awaitState { !it.morningEnabled && !it.eveningEnabled }

        graph.notificationGate.allowed = false
        vm.refresh()
        val paused = vm.awaitState { it.reminderStatusChip == "Paused" }
        assertFalse(paused.showPermissionBanner)
        assertEquals("Paused", paused.reminderStatusChip)
    }

    @Test
    fun `open notification settings and widget pin delegate to platform abstractions`() = runBlocking {
        val vm = graph.settingsViewModel()
        vm.awaitState { it.subtitle == "AttBot · Settings" }

        vm.openNotificationSettings()
        assertEquals(1, graph.systemSettingsNavigator.openCount)

        vm.requestWidgetPin()
        assertEquals(1, graph.widgetPinManager.requestCount)
        val state = vm.awaitState { it.widgetPinSupported }
        assertEquals("Add widget", state.widgetButtonLabel)
    }

    @Test
    fun `theme mode persists without triggering reminder resync`() = runBlocking {
        createSemester()
        val vm = graph.settingsViewModel()
        vm.awaitState { it.subtitle == "AttBot · Semester 5" }
        awaitSync { it.size == 1 }
        graph.reminderScheduler.clear()

        vm.setThemeMode(ThemeMode.DARK)
        val dark = vm.awaitState { it.themeMode == ThemeMode.DARK }
        assertTrue(dark.themeOptions.single { it.mode == ThemeMode.DARK }.selected)
        assertEquals(ThemeMode.DARK, graph.settingsRepository.current.themeMode)
        assertTrue(graph.reminderScheduler.syncCalls.isEmpty())
    }

    @Test
    fun `editing semester base totals updates db and clears already included when conducted is zero`() = runBlocking {
        val semId = runBlocking {
            graph.semesterRepository.createActiveSemester(
                Semester(
                    id = 0,
                    name = "Semester 5",
                    startDate = LocalDate.of(2026, 1, 5),
                    endDate = LocalDate.of(2026, 1, 31),
                    isActive = true,
                    trackingMode = TrackingMode.DAY_WISE,
                    periodsPerDayDefault = 1,
                    usesWeeklyTimetable = false,
                    targetPercentage = 75.0,
                    workingDays = SettingsStateFactory.DEFAULT_WORKING_DAYS,
                    createdAt = now,
                    openingAttendedPeriods = 4,
                    openingConductedPeriods = 6,
                ),
            )
        }
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.alreadyIncluded(semId, LocalDate.of(2026, 1, 6), now),
        )
        val vm = graph.settingsViewModel()
        vm.awaitState { it.subtitle == "AttBot · Semester 5" }
        awaitSync { it.size == 1 }
        graph.reminderScheduler.clear()
        val widgetsBefore = graph.widgetUpdater.updateCount

        vm.openSemesterEditor()
        val opened = vm.awaitState { it.semesterEditor != null }.semesterEditor!!
        assertEquals("4", opened.attended)
        assertEquals("6", opened.conducted)

        vm.onSemesterEditorEvent(SemesterEditorEvent.NameChanged("Spring 2026"))
        vm.onSemesterEditorEvent(SemesterEditorEvent.AttendedChanged("0"))
        vm.onSemesterEditorEvent(SemesterEditorEvent.ConductedChanged("0"))
        val warned = vm.awaitState { it.semesterEditor?.conducted == "0" }.semesterEditor!!
        assertTrue(warned.warnings.any { it.contains("Already included") })

        vm.onSemesterEditorEvent(SemesterEditorEvent.Save)
        val saved = vm.awaitState { it.semesterEditor == null && it.semesterMessage != null }
        assertTrue(saved.semesterMessage!!.contains("Cleared 1 \"Already included\" mark"))
        assertEquals("Spring 2026", graph.semesterRepository.getActiveSemester()?.name)
        assertEquals(0, graph.semesterRepository.getActiveSemester()?.openingConductedPeriods)
        assertTrue(graph.attendanceRepository.getRecords(semId).none { it.status == AttendanceStatus.ALREADY_INCLUDED })
        assertTrue(graph.widgetUpdater.updateCount > widgetsBefore)
        awaitSync { it.isNotEmpty() }
    }

    @Test
    fun `create switch and delete semester flows enforce guards and keep active semester consistent`() = runBlocking {
        val sem1Id = createSemester()
        val vm = graph.settingsViewModel()
        vm.awaitState { it.semesters.size == 1 }

        // Guard: refuse deleting the last remaining semester.
        vm.requestDeleteSemester(sem1Id)
        val refused = vm.awaitState { it.semesterMessageIsError }
        assertEquals("You need at least one semester.", refused.semesterMessage)
        assertNull(refused.pendingDeleteSemester)

        // Create a second semester (becomes active).
        vm.openNewSemesterEditor()
        vm.awaitState { it.semesterEditor?.mode == SemesterEditorMode.CREATE }
        vm.onSemesterEditorEvent(SemesterEditorEvent.NameChanged("Semester 6"))
        vm.onSemesterEditorEvent(SemesterEditorEvent.Save)
        val created = vm.awaitState { it.semesters.size == 2 && it.semesterEditor == null }
        val sem2Id = graph.semesterRepository.getActiveSemester()!!.id
        assertEquals("Semester 6", graph.semesterRepository.getActiveSemester()?.name)
        assertEquals(sem2Id, graph.settingsRepository.current.activeSemesterId)
        assertTrue(created.semesters.all { it.canDelete })

        // Switch back to Semester 5.
        vm.activateSemester(sem1Id)
        vm.awaitState { it.semesterTitle == "Semester 5" }
        assertEquals(sem1Id, graph.settingsRepository.current.activeSemesterId)

        // Delete the currently active semester -> Semester 6 becomes active automatically.
        vm.requestDeleteSemester(sem1Id)
        val confirm = vm.awaitState { it.pendingDeleteSemester?.semesterId == sem1Id }
        assertNotNull(confirm.pendingDeleteSemester)
        vm.confirmDeleteSemester()
        vm.awaitState { it.semesters.size == 1 && it.semesterTitle == "Semester 6" }
        assertEquals(sem2Id, graph.settingsRepository.current.activeSemesterId)
        assertEquals(sem2Id, graph.semesterRepository.getActiveSemester()?.id)
    }

    @Test
    fun `backup export prepare restore and error flows delegate to BackupController`() = runBlocking {
        val semId = createSemester()
        val sem = graph.semesterRepository.getSemester(semId)!!
        val fakeBackup = BackupFile(
            schemaVersion = BackupCodec.CURRENT_SCHEMA_VERSION,
            appVersion = "0.1.0",
            exportedAt = now.toString(),
            semesters = listOf(sem.toBackup()),
            records = emptyList(),
            timetables = emptyList(),
            holidays = emptyList(),
            settings = graph.settingsRepository.current.toBackup(),
        )
        val vm = graph.settingsViewModel()
        vm.awaitState { it.subtitle == "AttBot · Semester 5" }

        val exportUri = Uri.parse("content://test/export.json")
        vm.exportBackup(exportUri)
        val exported = vm.awaitState { it.backupMessage == "Backup exported." }
        assertFalse(exported.backupMessageIsError)
        assertEquals(listOf(exportUri), graph.backupController.exportedUris)

        // Invalid read shows readable error.
        val importUri = Uri.parse("content://test/attbot-backup-2026-01-12.json")
        graph.backupController.readResult = BackupReadResult.Failure("This file isn't an AttBot backup.")
        vm.prepareRestore(importUri)
        val failed = vm.awaitState { it.backupMessageIsError }
        assertEquals("This file isn't an AttBot backup.", failed.backupMessage)
        assertNull(failed.restorePreview)

        // Valid read shows preview; dismiss clears it without restoring.
        graph.backupController.readResult = BackupReadResult.Success(fakeBackup)
        vm.prepareRestore(importUri)
        val previewed = vm.awaitState { it.restorePreview != null }
        assertEquals("1 semester, 0 records, 0 holidays", previewed.restorePreview!!.summaryText)
        vm.dismissRestore()
        vm.awaitState { it.restorePreview == null }
        assertTrue(graph.backupController.restoredFiles.isEmpty())

        // Valid read + confirm calls restore.
        vm.prepareRestore(importUri)
        vm.awaitState { it.restorePreview != null }
        vm.confirmRestore()
        val restored = vm.awaitState { it.backupMessage == "Backup restored." }
        assertFalse(restored.backupMessageIsError)
        assertEquals(1, graph.backupController.restoredFiles.size)
    }
}

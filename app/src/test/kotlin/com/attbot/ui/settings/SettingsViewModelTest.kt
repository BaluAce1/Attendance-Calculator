package com.attbot.ui.settings

import com.attbot.domain.model.Semester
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
}

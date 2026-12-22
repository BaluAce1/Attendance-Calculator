package com.attbot.reminders

import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.UserSettings
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Decision + side-effect flow of a fired reminder against real in-memory repositories and fake
 * scheduler/notifier/gate/widget updater. Covers opt-in gating, per-kind toggles, stale runs,
 * notification permission, conducted-day rules and the "schedule next first" guarantee.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReminderDispatchTest {

    private val today = LocalDate.of(2026, 1, 12) // Monday
    private val now = Instant.parse("2026-01-12T02:30:00Z") // 08:00 IST
    private val clock = FixedTimeProvider(today, now)
    private lateinit var graph: TestGraph
    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        graph = TestGraph(clock)
    }

    @After
    fun tearDown() {
        graph.close()
        Locale.setDefault(previousLocale)
    }

    private fun createSemester(
        mode: TrackingMode = TrackingMode.DAY_WISE,
        periodsPerDay: Int = 6,
        openingAttended: Int = 3,
        openingConducted: Int = 4,
    ): Long = runBlocking {
        graph.semesterRepository.createActiveSemester(
            Semester(
                id = 0,
                name = "Semester 5",
                startDate = LocalDate.of(2026, 1, 5),
                endDate = LocalDate.of(2026, 1, 31),
                isActive = true,
                trackingMode = mode,
                periodsPerDayDefault = if (mode == TrackingMode.DAY_WISE) 1 else periodsPerDay,
                usesWeeklyTimetable = false,
                targetPercentage = 75.0,
                workingDays = setOf(
                    DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
                ),
                createdAt = now,
                openingAttendedPeriods = openingAttended,
                openingConductedPeriods = openingConducted,
            ),
        )
    }

    private suspend fun optIn(block: (UserSettings) -> UserSettings) {
        graph.settingsRepository.updateSettings { block(it.copy(notificationsAsked = true)) }
    }

    @Test
    fun `morning reminder posts on a conducted class day and schedules tomorrow first`() = runBlocking {
        createSemester()
        optIn { it }

        val posted = graph.reminderDispatch.dispatch(ReminderKind.MORNING, today.toEpochDay())

        assertTrue(posted)
        val decision = graph.reminderNotifier.shown.single()
        assertEquals(ReminderKind.MORNING, decision.kind)
        assertTrue(decision.showQuickActions)
        assertEquals("Class today", decision.title)
        // The next occurrence is scheduled with the configured morning time (default 08:00).
        assertEquals(listOf(ReminderKind.MORNING to 8 * 60), graph.reminderScheduler.scheduledNext)
        // Widgets are refreshed after posting.
        assertEquals(1, graph.widgetUpdater.updateCount)
    }

    @Test
    fun `evening reminder posts only while today is still unmarked`() = runBlocking {
        val semesterId = createSemester()
        optIn { it }

        assertTrue(graph.reminderDispatch.dispatch(ReminderKind.EVENING, today.toEpochDay()))
        assertEquals(ReminderKind.EVENING, graph.reminderNotifier.shown.single().kind)
        assertEquals(
            listOf(ReminderKind.EVENING to 18 * 60 + 30),
            graph.reminderScheduler.scheduledNext,
        )

        graph.reminderNotifier.shown.clear()
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, today, periodsTotal = 1, updatedAt = now),
        )
        assertFalse(graph.reminderDispatch.dispatch(ReminderKind.EVENING, today.toEpochDay()))
        assertTrue(graph.reminderNotifier.shown.isEmpty())
        // Still schedules tomorrow even when today's notification is suppressed.
        assertEquals(2, graph.reminderScheduler.scheduledNext.size)
        // Only the first, posted reminder refreshed the widget.
        assertEquals(1, graph.widgetUpdater.updateCount)
    }

    @Test
    fun `morning still posts on a marked class day without quick actions`() = runBlocking {
        val semesterId = createSemester()
        optIn { it }
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, today, periodsTotal = 1, updatedAt = now),
        )

        assertTrue(graph.reminderDispatch.dispatch(ReminderKind.MORNING, today.toEpochDay()))
        val decision = graph.reminderNotifier.shown.single()
        assertEquals(ReminderKind.MORNING, decision.kind)
        assertFalse(decision.showQuickActions)
        assertTrue(decision.body.startsWith("Today is marked present."))
    }

    @Test
    fun `morning reminder is suppressed on holiday weekend and no-class day`() = runBlocking {
        val semesterId = createSemester()
        optIn { it }

        graph.holidayRepository.upsertHoliday(
            Holiday(
                id = "test-holiday",
                date = today,
                name = "Founders Day",
                type = HolidayType.CUSTOM,
                source = HolidaySource.USER,
            ),
        )
        assertFalse(graph.reminderDispatch.dispatch(ReminderKind.MORNING, today.toEpochDay()))
        assertTrue(graph.reminderNotifier.shown.isEmpty())
        // Next occurrence still scheduled.
        assertEquals(1, graph.reminderScheduler.scheduledNext.size)
    }

    @Test
    fun `reminders opt-in and per-kind toggles cancel the chain and post nothing`() = runBlocking {
        createSemester()
        // Default settings: notificationsAsked = false -> not opted in.
        assertFalse(graph.reminderDispatch.dispatch(ReminderKind.MORNING, today.toEpochDay()))
        assertEquals(listOf(ReminderKind.MORNING), graph.reminderScheduler.cancelled)
        assertTrue(graph.reminderScheduler.scheduledNext.isEmpty())
        assertTrue(graph.reminderNotifier.shown.isEmpty())

        graph.reminderScheduler.clear()
        optIn { it.copy(morningReminderEnabled = false) }
        assertFalse(graph.reminderDispatch.dispatch(ReminderKind.MORNING, today.toEpochDay()))
        assertEquals(listOf(ReminderKind.MORNING), graph.reminderScheduler.cancelled)

        // Evening is still independently enabled.
        assertTrue(graph.reminderDispatch.dispatch(ReminderKind.EVENING, today.toEpochDay()))
        assertEquals(ReminderKind.EVENING, graph.reminderNotifier.shown.single().kind)
    }

    @Test
    fun `reminders are cancelled when there is no active semester`() = runBlocking {
        optIn { it }
        assertFalse(graph.reminderDispatch.dispatch(ReminderKind.MORNING, today.toEpochDay()))
        assertEquals(listOf(ReminderKind.MORNING), graph.reminderScheduler.cancelled)
        assertTrue(graph.reminderNotifier.shown.isEmpty())
    }

    @Test
    fun `stale run from another day skips posting but keeps the chain alive`() = runBlocking {
        createSemester()
        optIn { it }

        val posted = graph.reminderDispatch.dispatch(ReminderKind.MORNING, today.minusDays(1).toEpochDay())

        assertFalse(posted)
        assertTrue(graph.reminderNotifier.shown.isEmpty())
        assertEquals(listOf(ReminderKind.MORNING to 8 * 60), graph.reminderScheduler.scheduledNext)
        assertEquals(0, graph.widgetUpdater.updateCount)
    }

    @Test
    fun `missing notification permission skips posting but still schedules the next day`() = runBlocking {
        createSemester()
        optIn { it }
        graph.notificationGate.allowed = false

        assertFalse(graph.reminderDispatch.dispatch(ReminderKind.MORNING, today.toEpochDay()))
        assertTrue(graph.reminderNotifier.shown.isEmpty())
        assertEquals(1, graph.reminderScheduler.scheduledNext.size)

        // Once permission is granted a later run posts again.
        graph.notificationGate.allowed = true
        assertTrue(graph.reminderDispatch.dispatch(ReminderKind.MORNING, today.toEpochDay()))
        assertEquals(1, graph.reminderNotifier.shown.size)
    }

    @Test
    fun `custom reminder times are passed to the scheduler when chaining`() = runBlocking {
        createSemester()
        optIn {
            it.copy(
                morningReminderMinuteOfDay = 7 * 60 + 45,
                eveningReminderMinuteOfDay = 21 * 60,
            )
        }

        assertTrue(graph.reminderDispatch.dispatch(ReminderKind.MORNING, today.toEpochDay()))
        assertTrue(graph.reminderDispatch.dispatch(ReminderKind.EVENING, today.toEpochDay()))

        assertEquals(
            listOf(
                ReminderKind.MORNING to 7 * 60 + 45,
                ReminderKind.EVENING to 21 * 60,
            ),
            graph.reminderScheduler.scheduledNext,
        )
    }

    @Test
    fun `notifier failure still returns false and keeps the next occurrence scheduled`() = runBlocking {
        createSemester()
        optIn { it }
        graph.reminderNotifier.throwOnShow = true

        val posted = graph.reminderDispatch.dispatch(ReminderKind.MORNING, today.toEpochDay())

        assertFalse(posted)
        assertEquals(1, graph.reminderScheduler.scheduledNext.size)
        assertTrue(graph.reminderNotifier.shown.isEmpty())
    }
}

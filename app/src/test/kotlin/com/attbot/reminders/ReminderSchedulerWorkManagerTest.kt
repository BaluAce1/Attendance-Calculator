package com.attbot.reminders

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.attbot.domain.model.UserSettings
import com.attbot.testing.FixedTimeProvider
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * WorkManager contract tests (Robolectric + work-testing): unique chain names, tags, input data,
 * initial-delay wall-clock math, per-kind enable/cancel syncing and append-next semantics.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReminderSchedulerWorkManagerTest {

    private val now = Instant.parse("2026-01-12T02:30:00Z")
    private val clock = FixedTimeProvider(LocalDate.of(2026, 1, 12), now)
    private lateinit var context: Context
    private lateinit var workManager: WorkManager
    private lateinit var scheduler: WorkManagerReminderScheduler

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        workManager = WorkManager.getInstance(context)
        scheduler = WorkManagerReminderScheduler(context, clock)
    }

    @After
    fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    private fun workInfos(kind: ReminderKind): List<WorkInfo> =
        workManager.getWorkInfosForUniqueWork(WorkManagerReminderScheduler.uniqueWorkName(kind))
            .get()

    private fun optedIn(
        morning: Boolean = true,
        evening: Boolean = true,
        morningMinute: Int = 8 * 60,
        eveningMinute: Int = 18 * 60 + 30,
    ) = UserSettings(
        notificationsAsked = true,
        morningReminderEnabled = morning,
        eveningReminderEnabled = evening,
        morningReminderMinuteOfDay = morningMinute,
        eveningReminderMinuteOfDay = eveningMinute,
    )

    private fun expectedEpochDay(minuteOfDay: Int, reference: Instant = now): Long {
        val zone = ZoneId.systemDefault()
        val trigger = ReminderSchedule.nextTrigger(reference, minuteOfDay, zone)
        return trigger.atZone(zone).toLocalDate().toEpochDay()
    }

    private fun expectedDelayMillis(minuteOfDay: Int, reference: Instant = now): Long =
        ReminderSchedule.nextTriggerDelayMillis(
            reference,
            minuteOfDay,
            ZoneId.systemDefault(),
        )

    @Test
    fun `request carries the worker input tags and wall-clock delay`() {
        for (kind in ReminderKind.entries) {
            val minute = kind.minuteOfDay(optedIn())
            val request = scheduler.buildRequest(kind, minute)

            assertEquals(ReminderWorker::class.java.name, request.workSpec.workerClassName)
            assertEquals(expectedDelayMillis(minute), request.workSpec.initialDelay)
            assertTrue(request.tags.contains(WorkManagerReminderScheduler.TAG_REMINDER))
            assertTrue(request.tags.contains(WorkManagerReminderScheduler.tagFor(kind)))
            assertEquals(
                kind.storageKey,
                request.workSpec.input.getString(WorkManagerReminderScheduler.KEY_REMINDER_KIND),
            )
            assertEquals(
                expectedEpochDay(minute),
                request.workSpec.input.getLong(
                    WorkManagerReminderScheduler.KEY_SCHEDULED_EPOCH_DAY,
                    Long.MIN_VALUE,
                ),
            )
        }
        assertEquals(
            "attbot_reminder_morning",
            WorkManagerReminderScheduler.uniqueWorkName(ReminderKind.MORNING),
        )
        assertEquals(
            "attbot_reminder_evening",
            WorkManagerReminderScheduler.uniqueWorkName(ReminderKind.EVENING),
        )
    }

    @Test
    fun `sync enqueues one unique delayed request per enabled reminder`() = runBlocking {
        scheduler.sync(optedIn(), hasActiveSemester = true)

        for (kind in ReminderKind.entries) {
            val infos = workInfos(kind)
            assertEquals(1, infos.size)
            val info = infos.single()
            assertEquals(WorkInfo.State.ENQUEUED, info.state)
            assertEquals(expectedDelayMillis(kind.minuteOfDay(optedIn())), info.initialDelayMillis)
            assertTrue(info.tags.contains(WorkManagerReminderScheduler.TAG_REMINDER))
            assertTrue(info.tags.contains(WorkManagerReminderScheduler.tagFor(kind)))
            assertEquals(ReminderWorker::class.java.name, info.workerClassName)
        }
    }

    @Test
    fun `sync does not enqueue anything when reminders are not opted in`() = runBlocking {
        scheduler.sync(optedIn().copy(notificationsAsked = false), hasActiveSemester = true)

        for (kind in ReminderKind.entries) {
            assertTrue(workInfos(kind).none { it.state == WorkInfo.State.ENQUEUED })
        }
    }

    @Test
    fun `sync cancels both chains when there is no active semester`() = runBlocking {
        scheduler.sync(optedIn(), hasActiveSemester = true)
        assertEquals(1, workInfos(ReminderKind.MORNING).size)
        assertEquals(1, workInfos(ReminderKind.EVENING).size)

        scheduler.sync(optedIn(), hasActiveSemester = false)

        for (kind in ReminderKind.entries) {
            assertTrue(workInfos(kind).all { it.state == WorkInfo.State.CANCELLED })
        }
    }

    @Test
    fun `sync toggles each reminder independently`() = runBlocking {
        scheduler.sync(optedIn(morning = false, evening = true), hasActiveSemester = true)

        assertTrue(workInfos(ReminderKind.MORNING).all { it.state == WorkInfo.State.CANCELLED })
        assertEquals(WorkInfo.State.ENQUEUED, workInfos(ReminderKind.EVENING).single().state)

        scheduler.sync(optedIn(morning = true, evening = false), hasActiveSemester = true)
        assertEquals(WorkInfo.State.ENQUEUED, workInfos(ReminderKind.MORNING).last().state)
        assertEquals(WorkInfo.State.CANCELLED, workInfos(ReminderKind.EVENING).last().state)
    }

    @Test
    fun `sync replaces the existing chain with the new reminder time`() = runBlocking {
        scheduler.sync(optedIn(morningMinute = 8 * 60), hasActiveSemester = true)
        assertEquals(
            expectedDelayMillis(8 * 60),
            workInfos(ReminderKind.MORNING).single().initialDelayMillis,
        )

        scheduler.sync(optedIn(morningMinute = 9 * 60 + 30), hasActiveSemester = true)
        val active = workInfos(ReminderKind.MORNING).filter { it.state == WorkInfo.State.ENQUEUED }
        assertEquals(1, active.size)
        assertEquals(expectedDelayMillis(9 * 60 + 30), active.single().initialDelayMillis)
    }

    @Test
    fun `scheduleNext appends the next occurrence without replacing the current chain`() = runBlocking {
        scheduler.sync(optedIn(morningMinute = 8 * 60), hasActiveSemester = true)
        val before = workInfos(ReminderKind.MORNING).single()

        clock.fixedNow = now.plusSeconds(24 * 60 * 60)
        scheduler.scheduleNext(ReminderKind.MORNING, 8 * 60)

        val all = workInfos(ReminderKind.MORNING)
        assertEquals(2, all.size)
        val original = all.first { it.id == before.id }
        assertEquals(WorkInfo.State.ENQUEUED, original.state)
        val appended = all.first { it.id != before.id }
        assertEquals(WorkInfo.State.BLOCKED, appended.state)
        assertEquals(
            expectedDelayMillis(8 * 60, clock.fixedNow),
            appended.initialDelayMillis,
        )
        assertTrue(appended.tags.contains(WorkManagerReminderScheduler.tagFor(ReminderKind.MORNING)))
        // The appended request is really scheduled for the next day (timestamp sanity check).
        assertEquals(
            expectedEpochDay(8 * 60, clock.fixedNow),
            expectedEpochDay(8 * 60, now) + 1,
        )
    }

    @Test
    fun `cancel removes only the requested reminder`() = runBlocking {
        scheduler.sync(optedIn(), hasActiveSemester = true)

        scheduler.cancel(ReminderKind.EVENING)

        assertTrue(workInfos(ReminderKind.EVENING).all { it.state == WorkInfo.State.CANCELLED })
        assertEquals(WorkInfo.State.ENQUEUED, workInfos(ReminderKind.MORNING).single().state)
        assertNotEquals(
            WorkManagerReminderScheduler.uniqueWorkName(ReminderKind.MORNING),
            WorkManagerReminderScheduler.uniqueWorkName(ReminderKind.EVENING),
        )
    }
}

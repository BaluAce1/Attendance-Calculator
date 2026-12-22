package com.attbot.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.attbot.testing.FixedTimeProvider
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * WorkManager contract for the midnight widget refresh: one unique request, exact wall-clock delay
 * to just after the next local midnight, and append-next semantics so a running worker never
 * cancels itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetRefreshSchedulerWorkManagerTest {

    private val now = Instant.parse("2026-01-12T02:30:00Z")
    private val today = LocalDate.of(2026, 1, 12)
    private val clock = FixedTimeProvider(today, now)
    private lateinit var context: Context
    private lateinit var workManager: WorkManager
    private lateinit var scheduler: WorkManagerWidgetRefreshScheduler

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        workManager = WorkManager.getInstance(context)
        scheduler = WorkManagerWidgetRefreshScheduler(context, clock)
    }

    @After
    fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    private fun infos(): List<WorkInfo> =
        workManager.getWorkInfosForUniqueWork(WorkManagerWidgetRefreshScheduler.UNIQUE_WORK_NAME).get()

    private fun expectedDelay(reference: Instant, date: LocalDate): Long {
        val trigger = date.plusDays(1)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .plusSeconds(WorkManagerWidgetRefreshScheduler.GRACE_SECONDS)
        return Duration.between(reference, trigger).toMillis().coerceAtLeast(0L)
    }

    @Test
    fun `request fires the worker just after the next local midnight`() {
        val request = scheduler.buildRequest()

        assertEquals(WidgetRefreshWorker::class.java.name, request.workSpec.workerClassName)
        assertEquals(expectedDelay(now, today), request.workSpec.initialDelay)
        assertTrue(request.tags.contains(WorkManagerWidgetRefreshScheduler.TAG))
    }

    @Test
    fun `sync leaves exactly one queued request after repeated app starts`() = runBlocking {
        scheduler.sync()
        scheduler.sync()

        val enqueued = infos().filter { it.state == WorkInfo.State.ENQUEUED }
        assertEquals(1, enqueued.size)
        assertEquals(expectedDelay(now, today), enqueued.single().initialDelayMillis)
        assertEquals(WidgetRefreshWorker::class.java.name, enqueued.single().workerClassName)
    }

    @Test
    fun `scheduleNext appends tomorrow without cancelling the current request`() = runBlocking {
        scheduler.sync()
        val before = infos().single()

        clock.fixedToday = today.plusDays(1)
        clock.fixedNow = now.plusSeconds(24 * 60 * 60)
        scheduler.scheduleNext()

        val all = infos()
        assertEquals(2, all.size)
        assertEquals(WorkInfo.State.ENQUEUED, all.first { it.id == before.id }.state)
        val appended = all.first { it.id != before.id }
        assertEquals(WorkInfo.State.BLOCKED, appended.state)
        assertEquals(expectedDelay(clock.fixedNow, clock.fixedToday), appended.initialDelayMillis)
    }
}

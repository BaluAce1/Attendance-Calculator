package com.attbot.widget

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.await
import com.attbot.domain.time.TimeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps one WorkManager request queued for just after the next local midnight.
 *
 * Why this exists: `updatePeriodMillis` in `attbot_widget_info.xml` is only a best-effort hint
 * (launchers throttle or ignore it, and Doze batches broadcasts), so "today" could still show
 * yesterday's mark in the morning. A one-shot worker with an exact wall-clock delay refreshes the
 * widget once the date has actually rolled over, then queues the following midnight. WorkManager
 * persists the request across reboots and runs it when the device wakes from Doze, with no exact
 * alarm permission.
 *
 * Two enqueue paths, mirroring the reminder scheduler:
 * - [sync] uses `REPLACE` from app start (safe: no worker is running then).
 * - [scheduleNext] uses `APPEND_OR_REPLACE` from inside the running worker, so the worker does not
 *   cancel itself while it is still finishing.
 */
interface WidgetRefreshScheduler {
    /** Ensures exactly one refresh is queued for the next midnight. */
    suspend fun sync()

    /** Queues the midnight after the one that just ran. */
    suspend fun scheduleNext()
}

@Singleton
class WorkManagerWidgetRefreshScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val timeProvider: TimeProvider,
) : WidgetRefreshScheduler {

    override suspend fun sync() {
        enqueue(ExistingWorkPolicy.REPLACE)
    }

    override suspend fun scheduleNext() {
        enqueue(ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    private suspend fun enqueue(policy: ExistingWorkPolicy) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            policy,
            buildRequest(),
        ).await()
    }

    /** Visible for tests: the request fires a little after the next local midnight. */
    internal fun buildRequest(
        now: Instant = timeProvider.now(),
        today: LocalDate = timeProvider.today(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): OneTimeWorkRequest {
        val trigger = today.plusDays(1)
            .atStartOfDay(zone)
            .toInstant()
            .plusSeconds(GRACE_SECONDS)
        val delayMillis = Duration.between(now, trigger).toMillis().coerceAtLeast(0L)
        return OneTimeWorkRequest.Builder(WidgetRefreshWorker::class.java)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .addTag(TAG)
            .build()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "attbot_widget_refresh"
        const val TAG = "attbot_widget_refresh"

        /**
         * Refresh shortly after midnight rather than exactly on it, so `LocalDate.now()` is
         * guaranteed to be the new day even if the device's clock settles a little late.
         */
        const val GRACE_SECONDS = 30L
    }
}

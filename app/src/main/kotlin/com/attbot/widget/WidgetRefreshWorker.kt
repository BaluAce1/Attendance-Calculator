package com.attbot.widget

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Midnight widget refresh: recomputes "today" from Room and redraws every placed widget, then
 * queues the following midnight. It never reports failure — the next request is already appended
 * by the scheduler, so retrying would duplicate the chain and the update is best effort anyway.
 */
@HiltWorker
class WidgetRefreshWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val widgetUpdater: WidgetUpdater,
    private val scheduler: WidgetRefreshScheduler,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        runCatching { widgetUpdater.updateAll() }
            .onFailure { error -> Log.w(TAG, "Scheduled widget refresh failed", error) }
        runCatching { scheduler.scheduleNext() }
            .onFailure { error -> Log.w(TAG, "Could not queue tomorrow's widget refresh", error) }
        return Result.success()
    }

    private companion object {
        const val TAG = "WidgetRefreshWorker"
    }
}

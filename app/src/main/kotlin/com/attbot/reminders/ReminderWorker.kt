package com.attbot.reminders

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

/**
 * Hilt-injected WorkManager worker for one reminder firing. All logic lives in
 * [ReminderDispatch]; the worker only decodes its input and never asks WorkManager to retry
 * (the next day's request is already appended, so a retry would duplicate the chain).
 */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val dispatch: ReminderDispatch,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val kind = ReminderKind.fromKey(
            inputData.getString(WorkManagerReminderScheduler.KEY_REMINDER_KIND),
        ) ?: return Result.failure()
        val scheduledEpochDay = inputData.getLong(
            WorkManagerReminderScheduler.KEY_SCHEDULED_EPOCH_DAY,
            Long.MIN_VALUE,
        )
        if (scheduledEpochDay == Long.MIN_VALUE) return Result.failure()
        return try {
            dispatch.dispatch(kind, scheduledEpochDay)
            Result.success()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            Result.success()
        }
    }
}

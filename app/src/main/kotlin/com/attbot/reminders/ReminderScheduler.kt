package com.attbot.reminders

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import com.attbot.domain.model.UserSettings
import com.attbot.domain.time.TimeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the WorkManager side of the two reminders.
 *
 * Each reminder is a unique one-time chain (`attbot_reminder_morning` / `attbot_reminder_evening`):
 * [sync] replaces the chain at the next wall-clock trigger whenever settings, the active semester
 * or the app start change; when the worker fires it calls [scheduleNext], which appends the next
 * day's request with `APPEND_OR_REPLACE` so the currently running worker is never cancelled. Work
 * is persisted by WorkManager across reboots and Doze, without exact-alarm permissions.
 *
 * [scheduleNext] and [sync] are the only two enqueue paths; both compute the delay with the pure
 * [ReminderSchedule] helper so the wall-clock rules are unit tested without Android.
 */
interface ReminderScheduler {
    /** Enables / disables / re-times both reminders from persisted settings. */
    suspend fun sync(settings: UserSettings, hasActiveSemester: Boolean)

    /** Appends the next occurrence of [kind] (called by the worker that just fired). */
    suspend fun scheduleNext(kind: ReminderKind, minuteOfDay: Int)

    /** Cancels [kind]'s pending chain. */
    suspend fun cancel(kind: ReminderKind)
}

@Singleton
class WorkManagerReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val timeProvider: TimeProvider,
) : ReminderScheduler {

    override suspend fun sync(settings: UserSettings, hasActiveSemester: Boolean) {
        val workManager = WorkManager.getInstance(context)
        ReminderKind.entries.forEach { kind ->
            val enabled = settings.notificationsAsked && hasActiveSemester && kind.isEnabled(settings)
            if (!enabled) {
                workManager.cancelUniqueWork(uniqueWorkName(kind)).await()
            } else {
                val request = buildRequest(kind, kind.minuteOfDay(settings))
                workManager.enqueueUniqueWork(
                    uniqueWorkName(kind),
                    ExistingWorkPolicy.REPLACE,
                    request,
                ).await()
            }
        }
    }

    override suspend fun scheduleNext(kind: ReminderKind, minuteOfDay: Int) {
        val request = buildRequest(kind, minuteOfDay)
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName(kind),
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        ).await()
    }

    override suspend fun cancel(kind: ReminderKind) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(kind)).await()
    }

    /** Builds the one-shot request for the next wall-clock [minuteOfDay]; visible for tests. */
    internal fun buildRequest(kind: ReminderKind, minuteOfDay: Int): OneTimeWorkRequest {
        val now = timeProvider.now()
        val zone = ZoneId.systemDefault()
        val trigger = ReminderSchedule.nextTrigger(now, minuteOfDay, zone)
        val delayMillis = Duration.between(now, trigger).toMillis().coerceAtLeast(0L)
        val scheduledEpochDay = trigger.atZone(zone).toLocalDate().toEpochDay()
        return OneTimeWorkRequest.Builder(ReminderWorker::class.java)
            .setInputData(
                workDataOf(
                    KEY_REMINDER_KIND to kind.storageKey,
                    KEY_SCHEDULED_EPOCH_DAY to scheduledEpochDay,
                ),
            )
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .addTag(TAG_REMINDER)
            .addTag(tagFor(kind))
            .build()
    }

    companion object {
        const val KEY_REMINDER_KIND = "com.attbot.reminder.kind"
        const val KEY_SCHEDULED_EPOCH_DAY = "com.attbot.reminder.scheduled_epoch_day"
        const val TAG_REMINDER = "attbot_reminder"

        fun uniqueWorkName(kind: ReminderKind): String = "attbot_reminder_${kind.storageKey}"

        fun tagFor(kind: ReminderKind): String = "attbot_reminder_${kind.storageKey}"
    }
}

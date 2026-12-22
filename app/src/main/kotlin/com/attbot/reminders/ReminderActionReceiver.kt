package com.attbot.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.attbot.actions.TodayMarkKind
import com.attbot.di.AttBotEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles the Present / Absent / No class buttons on a reminder notification. Explicit,
 * non-exported broadcast: the notification's PendingIntent carries the reminder kind, action,
 * active semester and date so a stale notification from another day/semester is ignored by
 * [com.attbot.actions.TodayMarkService]. The notification is cancelled after any action.
 */
class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val entryPoint = EntryPointAccessors.fromApplication(appContext, AttBotEntryPoint::class.java)
                val reminderKind = ReminderKind.fromKey(intent.getStringExtra(EXTRA_REMINDER_KIND))
                val markKind = TodayMarkKind.entries.firstOrNull {
                    it.name == intent.getStringExtra(EXTRA_MARK_KIND)
                }
                val semesterId = intent.getLongExtra(EXTRA_SEMESTER_ID, -1L)
                val epochDay = intent.getLongExtra(EXTRA_DATE_EPOCH_DAY, Long.MIN_VALUE)
                if (markKind != null && semesterId > 0 && epochDay != Long.MIN_VALUE) {
                    entryPoint.todayActionHandler().mark(markKind, semesterId, epochDay)
                }
                reminderKind?.let { entryPoint.reminderNotifier().cancel(it) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REMINDER_MARK = "com.attbot.action.REMINDER_MARK"
        const val EXTRA_REMINDER_KIND = "com.attbot.extra.REMINDER_KIND"
        const val EXTRA_MARK_KIND = "com.attbot.extra.MARK_KIND"
        const val EXTRA_SEMESTER_ID = "com.attbot.extra.SEMESTER_ID"
        const val EXTRA_DATE_EPOCH_DAY = "com.attbot.extra.DATE_EPOCH_DAY"
        const val EXTRA_NOTIFICATION_ID = "com.attbot.extra.NOTIFICATION_ID"

        fun createIntent(
            context: Context,
            reminderKind: ReminderKind,
            markKind: TodayMarkKind,
            semesterId: Long,
            dateEpochDay: Long,
            notificationId: Int,
        ): Intent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ACTION_REMINDER_MARK
            putExtra(EXTRA_REMINDER_KIND, reminderKind.storageKey)
            putExtra(EXTRA_MARK_KIND, markKind.name)
            putExtra(EXTRA_SEMESTER_ID, semesterId)
            putExtra(EXTRA_DATE_EPOCH_DAY, dateEpochDay)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
    }
}

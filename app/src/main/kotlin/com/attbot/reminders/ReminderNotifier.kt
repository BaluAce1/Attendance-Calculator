package com.attbot.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.attbot.MainActivity
import com.attbot.R
import com.attbot.actions.TodayMarkKind
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Posts and cancels the two daily reminder notifications (one channel and one id per kind). */
interface ReminderNotifier {
    fun show(decision: ReminderDecision)

    fun cancel(kind: ReminderKind)
}

@Singleton
class AndroidReminderNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) : ReminderNotifier {

    override fun show(decision: ReminderDecision) {
        ensureChannels()
        val notificationId = notificationId(decision.kind)
        val builder = NotificationCompat.Builder(context, channelId(decision.kind))
            .setSmallIcon(R.drawable.ic_stat_attbot)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(decision.title)
            .setContentText(decision.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(decision.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setContentIntent(openAppIntent(notificationId))

        if (decision.showQuickActions) {
            val actions = listOf(
                TodayMarkKind.PRESENT to "Present",
                TodayMarkKind.ABSENT to "Absent",
                TodayMarkKind.NO_CLASS to "No class",
            )
            actions.forEachIndexed { index, (markKind, label) ->
                val actionIntent = ReminderActionReceiver.createIntent(
                    context = context,
                    reminderKind = decision.kind,
                    markKind = markKind,
                    semesterId = decision.semesterId,
                    dateEpochDay = decision.dateEpochDay,
                    notificationId = notificationId,
                )
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    notificationId * 10 + index,
                    actionIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                builder.addAction(0, label, pendingIntent)
            }
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission was revoked between the gate check and notify(); nothing to post.
        }
    }

    override fun cancel(kind: ReminderKind) {
        NotificationManagerCompat.from(context).cancel(notificationId(kind))
    }

    private fun openAppIntent(notificationId: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            action = "${context.packageName}.OPEN_FROM_REMINDER.$notificationId"
        }
        return PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannels() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ReminderKind.entries.forEach { kind ->
            val existing = manager.getNotificationChannel(channelId(kind))
            if (existing == null) {
                val channel = NotificationChannel(
                    channelId(kind),
                    channelName(kind),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = channelDescription(kind)
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        const val MORNING_CHANNEL_ID = "attbot_reminders_morning"
        const val EVENING_CHANNEL_ID = "attbot_reminders_evening"
        const val MORNING_NOTIFICATION_ID = 4101
        const val EVENING_NOTIFICATION_ID = 4102

        fun channelId(kind: ReminderKind): String = when (kind) {
            ReminderKind.MORNING -> MORNING_CHANNEL_ID
            ReminderKind.EVENING -> EVENING_CHANNEL_ID
        }

        fun notificationId(kind: ReminderKind): Int = when (kind) {
            ReminderKind.MORNING -> MORNING_NOTIFICATION_ID
            ReminderKind.EVENING -> EVENING_NOTIFICATION_ID
        }

        fun channelName(kind: ReminderKind): String = when (kind) {
            ReminderKind.MORNING -> "Morning reminder"
            ReminderKind.EVENING -> "Evening reminder"
        }

        fun channelDescription(kind: ReminderKind): String = when (kind) {
            ReminderKind.MORNING -> "Reminds you before class on conducted class days."
            ReminderKind.EVENING -> "Reminds you only when today is still unmarked."
        }
    }
}

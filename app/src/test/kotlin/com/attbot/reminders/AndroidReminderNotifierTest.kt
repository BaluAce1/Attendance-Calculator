package com.attbot.reminders

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.attbot.MainActivity
import com.attbot.actions.TodayMarkKind
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Robolectric notification tests: separate channels and ids per reminder kind, the three quick
 * action buttons with explicit ReminderActionReceiver intents, tap-to-open content intent, hiding
 * actions when today is already marked, and cancellation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidReminderNotifierTest {

    private val today = LocalDate.of(2026, 1, 12)
    private lateinit var context: Context
    private lateinit var manager: NotificationManager
    private lateinit var notifier: AndroidReminderNotifier

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        context = app
        manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(manager).setNotificationsEnabled(true)
        notifier = AndroidReminderNotifier(app)
    }

    private fun decision(
        kind: ReminderKind,
        showQuickActions: Boolean = true,
        title: String = "Class today",
        body: String = "You're at 75.00% (3 / 4 days attended).",
        semesterId: Long = 42L,
        dateEpochDay: Long = today.toEpochDay(),
    ) = ReminderDecision(
        kind = kind,
        title = title,
        body = body,
        showQuickActions = showQuickActions,
        semesterId = semesterId,
        dateEpochDay = dateEpochDay,
    )

    @Test
    fun `show creates both channels and posts a morning reminder with three actions`() {
        notifier.show(decision(ReminderKind.MORNING))

        val morningChannel = manager.getNotificationChannel(AndroidReminderNotifier.MORNING_CHANNEL_ID)
        assertNotNull(morningChannel)
        assertEquals("Morning reminder", morningChannel!!.name)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, morningChannel.importance)
        assertEquals(
            AndroidReminderNotifier.channelDescription(ReminderKind.MORNING),
            morningChannel.description,
        )
        val eveningChannel = manager.getNotificationChannel(AndroidReminderNotifier.EVENING_CHANNEL_ID)
        assertNotNull(eveningChannel)
        assertEquals("Evening reminder", eveningChannel!!.name)

        val notification = shadowOf(manager).getNotification(AndroidReminderNotifier.MORNING_NOTIFICATION_ID)
        assertNotNull(notification)
        assertEquals(AndroidReminderNotifier.MORNING_CHANNEL_ID, notification!!.channelId)
        assertEquals("Class today", notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals(
            "You're at 75.00% (3 / 4 days attended).",
            notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
        )
        assertTrue(notification.flags and Notification.FLAG_AUTO_CANCEL != 0)

        val actions = notification.actions
        assertNotNull(actions)
        assertEquals(listOf("Present", "Absent", "No class"), actions!!.map { it.title.toString() })
        val expectedKinds = listOf(
            TodayMarkKind.PRESENT,
            TodayMarkKind.ABSENT,
            TodayMarkKind.NO_CLASS,
        )
        actions.forEachIndexed { index, action ->
            val intent = shadowOf(action.actionIntent).savedIntent
            assertEquals(ReminderActionReceiver::class.java.name, intent.component?.className)
            assertEquals(ReminderActionReceiver.ACTION_REMINDER_MARK, intent.action)
            assertEquals(
                ReminderKind.MORNING.storageKey,
                intent.getStringExtra(ReminderActionReceiver.EXTRA_REMINDER_KIND),
            )
            assertEquals(
                expectedKinds[index].name,
                intent.getStringExtra(ReminderActionReceiver.EXTRA_MARK_KIND),
            )
            assertEquals(42L, intent.getLongExtra(ReminderActionReceiver.EXTRA_SEMESTER_ID, -1L))
            assertEquals(
                today.toEpochDay(),
                intent.getLongExtra(ReminderActionReceiver.EXTRA_DATE_EPOCH_DAY, Long.MIN_VALUE),
            )
            assertEquals(
                AndroidReminderNotifier.MORNING_NOTIFICATION_ID,
                intent.getIntExtra(ReminderActionReceiver.EXTRA_NOTIFICATION_ID, -1),
            )
        }
        // Android 12+ requires every PendingIntent to be immutable; Robolectric's saved intent
        // check above proves the broadcast is explicit and targets our non-exported receiver.
    }

    @Test
    fun `tapping the notification body opens MainActivity`() {
        notifier.show(decision(ReminderKind.EVENING))
        val notification = shadowOf(manager).getNotification(AndroidReminderNotifier.EVENING_NOTIFICATION_ID)!!
        assertEquals(AndroidReminderNotifier.EVENING_CHANNEL_ID, notification.channelId)
        val contentIntent = shadowOf(notification.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, contentIntent.component?.className)
        assertTrue(contentIntent.flags and android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
    }

    @Test
    fun `already marked reminder hides quick actions`() {
        notifier.show(decision(ReminderKind.MORNING, showQuickActions = false, title = "6 periods today"))
        val notification = shadowOf(manager).getNotification(AndroidReminderNotifier.MORNING_NOTIFICATION_ID)!!
        assertTrue(notification.actions == null || notification.actions.isEmpty())
        assertEquals("6 periods today", notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
    }

    @Test
    fun `evening reminder uses its own id and replaces itself instead of stacking`() {
        notifier.show(decision(ReminderKind.MORNING))
        notifier.show(decision(ReminderKind.EVENING, title = "Still unmarked for today"))
        notifier.show(decision(ReminderKind.EVENING, title = "Still unmarked for today"))

        assertEquals(2, shadowOf(manager).size())
        val evening = shadowOf(manager).getNotification(AndroidReminderNotifier.EVENING_NOTIFICATION_ID)
        assertNotNull(evening)
        assertEquals("Still unmarked for today", evening!!.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertNotNull(shadowOf(manager).getNotification(AndroidReminderNotifier.MORNING_NOTIFICATION_ID))
    }

    @Test
    fun `cancel removes only the requested reminder`() {
        notifier.show(decision(ReminderKind.MORNING))
        notifier.show(decision(ReminderKind.EVENING))

        notifier.cancel(ReminderKind.MORNING)

        assertNull(shadowOf(manager).getNotification(AndroidReminderNotifier.MORNING_NOTIFICATION_ID))
        assertNotNull(shadowOf(manager).getNotification(AndroidReminderNotifier.EVENING_NOTIFICATION_ID))
    }

    @Test
    fun `receiver intent factory is explicit and carries every action extra`() {
        val intent = ReminderActionReceiver.createIntent(
            context = context,
            reminderKind = ReminderKind.EVENING,
            markKind = TodayMarkKind.NO_CLASS,
            semesterId = 7L,
            dateEpochDay = 20_467L,
            notificationId = AndroidReminderNotifier.EVENING_NOTIFICATION_ID,
        )
        assertEquals(ReminderActionReceiver::class.java.name, intent.component?.className)
        assertEquals(ReminderActionReceiver.ACTION_REMINDER_MARK, intent.action)
        assertEquals("evening", intent.getStringExtra(ReminderActionReceiver.EXTRA_REMINDER_KIND))
        assertEquals("NO_CLASS", intent.getStringExtra(ReminderActionReceiver.EXTRA_MARK_KIND))
        assertEquals(7L, intent.getLongExtra(ReminderActionReceiver.EXTRA_SEMESTER_ID, -1L))
        assertEquals(20_467L, intent.getLongExtra(ReminderActionReceiver.EXTRA_DATE_EPOCH_DAY, -1L))
        assertEquals(
            AndroidReminderNotifier.EVENING_NOTIFICATION_ID,
            intent.getIntExtra(ReminderActionReceiver.EXTRA_NOTIFICATION_ID, -1),
        )
    }
}

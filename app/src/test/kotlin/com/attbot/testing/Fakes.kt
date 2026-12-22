package com.attbot.testing

import com.attbot.domain.model.UserSettings
import com.attbot.reminders.NotificationGate
import com.attbot.reminders.ReminderDecision
import com.attbot.reminders.ReminderKind
import com.attbot.reminders.ReminderNotifier
import com.attbot.reminders.ReminderScheduler
import com.attbot.settings.SystemSettingsNavigator
import com.attbot.widget.WidgetPinManager
import com.attbot.widget.WidgetUpdater

/** Records every scheduler interaction instead of touching WorkManager. */
class FakeReminderScheduler : ReminderScheduler {
    val syncCalls = mutableListOf<Pair<UserSettings, Boolean>>()
    val scheduledNext = mutableListOf<Pair<ReminderKind, Int>>()
    val cancelled = mutableListOf<ReminderKind>()

    override suspend fun sync(settings: UserSettings, hasActiveSemester: Boolean) {
        syncCalls += settings to hasActiveSemester
    }

    override suspend fun scheduleNext(kind: ReminderKind, minuteOfDay: Int) {
        scheduledNext += kind to minuteOfDay
    }

    override suspend fun cancel(kind: ReminderKind) {
        cancelled += kind
    }

    fun clear() {
        syncCalls.clear()
        scheduledNext.clear()
        cancelled.clear()
    }
}

class FakeNotificationGate(var allowed: Boolean = true) : NotificationGate {
    override fun canPostNotifications(): Boolean = allowed
}

class FakeReminderNotifier : ReminderNotifier {
    val shown = mutableListOf<ReminderDecision>()
    val cancelled = mutableListOf<ReminderKind>()
    var throwOnShow: Boolean = false

    override fun show(decision: ReminderDecision) {
        check(!throwOnShow) { "Fake notifier failure" }
        shown += decision
    }

    override fun cancel(kind: ReminderKind) {
        cancelled += kind
    }
}

class FakeWidgetUpdater : WidgetUpdater {
    var updateCount: Int = 0
        private set

    override suspend fun updateAll() {
        updateCount++
    }
}

class FakeWidgetPinManager(var supported: Boolean = true) : WidgetPinManager {
    var requestCount: Int = 0
        private set
    var requestResult: Boolean = true

    override fun isPinSupported(): Boolean = supported

    override fun requestPin(): Boolean {
        requestCount++
        return requestResult && supported
    }
}

class FakeSystemSettingsNavigator : SystemSettingsNavigator {
    var openCount: Int = 0
        private set

    override fun openNotificationSettings() {
        openCount++
    }
}

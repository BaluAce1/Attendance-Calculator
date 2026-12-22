package com.attbot.testing

import android.net.Uri
import com.attbot.backup.BackupCodec
import com.attbot.backup.BackupController
import com.attbot.backup.BackupFile
import com.attbot.backup.BackupPreview
import com.attbot.backup.BackupReadResult
import com.attbot.data.local.seed.HolidaySeedMarker
import com.attbot.domain.model.UserSettings
import com.attbot.reminders.NotificationGate
import com.attbot.reminders.ReminderDecision
import com.attbot.reminders.ReminderKind
import com.attbot.reminders.ReminderNotifier
import com.attbot.reminders.ReminderScheduler
import com.attbot.settings.SystemSettingsNavigator
import com.attbot.widget.WidgetPinManager
import com.attbot.widget.WidgetRefreshScheduler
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
    var throwOnUpdate: Boolean = false

    override suspend fun updateAll() {
        updateCount++
        if (throwOnUpdate) error("Fake widget refresh failure")
    }
}

/** Records midnight widget-refresh scheduling without touching WorkManager. */
class FakeWidgetRefreshScheduler : WidgetRefreshScheduler {
    var syncCount: Int = 0
        private set
    var scheduleNextCount: Int = 0
        private set
    var throwOnSync: Boolean = false

    override suspend fun sync() {
        syncCount++
        if (throwOnSync) error("Fake widget scheduler failure")
    }

    override suspend fun scheduleNext() {
        scheduleNextCount++
    }
}

/**
 * In-memory [HolidaySeedMarker]. Starts unseeded, exactly like a fresh install; tests that need
 * the "already seeded" fast path call [markSeeded] first.
 */
class InMemoryHolidaySeedMarker(initialVersion: Int = 0) : HolidaySeedMarker {
    var version: Int = initialVersion
        private set
    var markCalls: Int = 0
        private set

    override suspend fun seededVersion(): Int = version

    override suspend fun markSeeded(version: Int) {
        this.version = version
        markCalls++
    }

    override suspend fun reset() {
        version = 0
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

class FakeBackupController(
    var suggestedName: String = "attbot-backup-2026-01-12.json",
) : BackupController {
    val exportedUris = mutableListOf<Uri>()
    val readUris = mutableListOf<Uri>()
    val restoredFiles = mutableListOf<BackupFile>()

    var writeResult: Result<Unit> = Result.success(Unit)
    var readResult: BackupReadResult = BackupReadResult.Failure("No fake backup configured.")
    var restoreResult: Result<Unit> = Result.success(Unit)
    var fakeBackupFile: BackupFile? = null

    override fun suggestedFileName(): String = suggestedName

    override suspend fun buildBackup(): BackupFile =
        fakeBackupFile ?: error("No fakeBackupFile configured")

    override suspend fun writeBackup(uri: Uri): Result<Unit> {
        exportedUris += uri
        return writeResult
    }

    override suspend fun readBackup(uri: Uri): BackupReadResult {
        readUris += uri
        return readResult
    }

    override suspend fun restore(file: BackupFile): Result<Unit> {
        restoredFiles += file
        return restoreResult
    }

    override fun preview(file: BackupFile): BackupPreview = BackupCodec.preview(file)
}

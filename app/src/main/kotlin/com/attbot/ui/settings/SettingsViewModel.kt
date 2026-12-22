package com.attbot.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.attbot.backup.BackupController
import com.attbot.backup.BackupFile
import com.attbot.backup.BackupReadResult
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.Semester
import com.attbot.domain.model.ThemeMode
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.UserSettings
import com.attbot.domain.repository.AttendanceRepository
import com.attbot.domain.repository.SemesterRepository
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.time.TimeProvider
import com.attbot.reminders.NotificationGate
import com.attbot.reminders.ReminderKind
import com.attbot.reminders.ReminderScheduler
import com.attbot.settings.SystemSettingsNavigator
import com.attbot.widget.WidgetPinManager
import com.attbot.widget.WidgetUpdater
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Settings ViewModel (Phase 6): theme override, multi-semester management + editable base totals,
 * versioned SAF backup/restore, opt-in reminder preferences and the home-screen widget pin card.
 *
 * Every settings/semester mutation that can affect reminders or widgets resyncs WorkManager and
 * refreshes widgets immediately. `refresh()` is called on resume to pick up notification
 * permission changes made in system settings.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val semesterRepository: SemesterRepository,
    private val attendanceRepository: AttendanceRepository,
    private val notificationGate: NotificationGate,
    private val reminderScheduler: ReminderScheduler,
    private val widgetPinManager: WidgetPinManager,
    private val widgetUpdater: WidgetUpdater,
    private val systemSettingsNavigator: SystemSettingsNavigator,
    private val backupController: BackupController,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private data class FeedbackState(
        val message: String? = null,
        val isError: Boolean = false,
    )

    private data class BackupUiHolder(
        val busy: Boolean = false,
        val message: String? = null,
        val isError: Boolean = false,
        val preview: RestorePreviewUi? = null,
    )

    private val notificationsAllowed = MutableStateFlow(notificationGate.canPostNotifications())
    private val widgetPinSupported = MutableStateFlow(widgetPinManager.isPinSupported())

    private val semesterFeedback = MutableStateFlow(FeedbackState())
    private val backupState = MutableStateFlow(BackupUiHolder())
    private val semesterEditor = MutableStateFlow<SemesterEditorUi?>(null)
    private val pendingDelete = MutableStateFlow<DeleteSemesterConfirmUi?>(null)

    private val _timeDialog = MutableStateFlow<ReminderTimeDialogUi?>(null)
    val timeDialog: StateFlow<ReminderTimeDialogUi?> = _timeDialog.asStateFlow()

    private var pendingRestoreFile: BackupFile? = null
    private var editingSemesterSnapshot: Semester? = null
    private var editingRecordsSnapshot: List<AttendanceRecord> = emptyList()

    private val baseFlow = combine(
        settingsRepository.settings,
        semesterRepository.observeActiveSemester(),
        semesterRepository.observeSemesters(),
        notificationsAllowed,
        widgetPinSupported,
    ) { settings, activeSemester, semesters, allowed, pinSupported ->
        BaseSnapshot(settings, activeSemester, semesters, allowed, pinSupported)
    }

    private val overlayFlow = combine(
        semesterFeedback,
        backupState,
        semesterEditor,
        pendingDelete,
    ) { semFeedback, backup, editor, deleteConfirm ->
        OverlaySnapshot(semFeedback, backup, editor, deleteConfirm)
    }

    val uiState: StateFlow<SettingsUiState?> = combine(baseFlow, overlayFlow) { base, overlay ->
        SettingsStateFactory.build(
            settings = base.settings,
            semesterName = base.activeSemester?.name.orEmpty(),
            notificationsAllowed = base.allowed,
            widgetPinSupported = base.pinSupported,
            activeSemester = base.activeSemester,
            semesters = base.semesters,
            semesterMessage = overlay.semesterFeedback.message,
            semesterMessageIsError = overlay.semesterFeedback.isError,
            backupFileName = backupController.suggestedFileName(),
            backupBusy = overlay.backup.busy,
            backupMessage = overlay.backup.message,
            backupMessageIsError = overlay.backup.isError,
            restorePreview = overlay.backup.preview,
            semesterEditor = overlay.editor,
            pendingDeleteSemester = overlay.deleteConfirm,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private data class BaseSnapshot(
        val settings: UserSettings,
        val activeSemester: Semester?,
        val semesters: List<Semester>,
        val allowed: Boolean,
        val pinSupported: Boolean,
    )

    private data class OverlaySnapshot(
        val semesterFeedback: FeedbackState,
        val backup: BackupUiHolder,
        val editor: SemesterEditorUi?,
        val deleteConfirm: DeleteSemesterConfirmUi?,
    )

    init {
        viewModelScope.launch { syncSchedule() }
    }

    // -----------------------------------------------------------------------------------------
    // Appearance
    // -----------------------------------------------------------------------------------------

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(themeMode = mode) }
        }
    }

    // -----------------------------------------------------------------------------------------
    // Semesters + editable base totals
    // -----------------------------------------------------------------------------------------

    fun openSemesterEditor() {
        viewModelScope.launch {
            val active = semesterRepository.getActiveSemester() ?: return@launch
            val records = attendanceRepository.getRecords(active.id)
            editingSemesterSnapshot = active
            editingRecordsSnapshot = records
            semesterEditor.value = SettingsStateFactory.editSemesterEditor(active, records)
            semesterFeedback.value = FeedbackState()
        }
    }

    fun openNewSemesterEditor() {
        viewModelScope.launch {
            val all = semesterRepository.getSemesters()
            val activeTarget = semesterRepository.getActiveSemester()?.targetPercentage ?: 75.0
            editingSemesterSnapshot = null
            editingRecordsSnapshot = emptyList()
            semesterEditor.value = SettingsStateFactory.newSemesterEditor(
                existingCount = all.size,
                today = timeProvider.today(),
                defaultTarget = activeTarget,
            )
            semesterFeedback.value = FeedbackState()
        }
    }

    fun onSemesterEditorEvent(event: SemesterEditorEvent) {
        when (event) {
            is SemesterEditorEvent.NameChanged -> updateEditor { it.copy(name = event.value, errors = emptyList()) }
            is SemesterEditorEvent.StartChanged -> updateEditor { it.copy(startDate = event.value, errors = emptyList()) }
            is SemesterEditorEvent.EndChanged -> updateEditor { it.copy(endDate = event.value, errors = emptyList()) }
            is SemesterEditorEvent.TargetChanged -> updateEditor { it.copy(target = event.value, errors = emptyList()) }
            is SemesterEditorEvent.AttendedChanged -> updateEditor { it.copy(attended = event.value, errors = emptyList()) }
            is SemesterEditorEvent.ConductedChanged -> updateEditor { it.copy(conducted = event.value, errors = emptyList()) }
            is SemesterEditorEvent.WorkingDayToggled -> updateEditor { current ->
                val updatedDays = if (event.day in current.workingDays) {
                    current.workingDays - event.day
                } else {
                    current.workingDays + event.day
                }
                current.copy(workingDays = updatedDays, errors = emptyList())
            }
            SemesterEditorEvent.Save -> saveSemesterEditor()
            SemesterEditorEvent.Dismiss -> dismissSemesterEditor()
        }
    }

    private fun updateEditor(transform: (SemesterEditorUi) -> SemesterEditorUi) {
        val current = semesterEditor.value ?: return
        val updated = transform(current)
        semesterEditor.value = SettingsStateFactory.enrichEditor(updated, editingRecordsSnapshot)
    }

    private fun dismissSemesterEditor() {
        semesterEditor.value = null
        editingSemesterSnapshot = null
        editingRecordsSnapshot = emptyList()
    }

    private fun saveSemesterEditor() {
        val current = semesterEditor.value ?: return
        if (current.isSaving) return
        val (parsed, errors) = SettingsStateFactory.validateEditor(current)
        if (parsed == null || errors.isNotEmpty()) {
            semesterEditor.value = current.copy(errors = errors)
            return
        }
        semesterEditor.value = current.copy(isSaving = true, errors = emptyList())
        viewModelScope.launch {
            runCatching {
                when (current.mode) {
                    SemesterEditorMode.EDIT -> {
                        val original = editingSemesterSnapshot ?: semesterRepository.getSemester(current.semesterId)
                            ?: error("Semester no longer exists.")
                        val updated = original.copy(
                            name = parsed.name,
                            startDate = parsed.startDate,
                            endDate = parsed.endDate,
                            targetPercentage = parsed.targetPercentage,
                            workingDays = parsed.workingDays,
                            openingAttendedPeriods = parsed.openingAttended,
                            openingConductedPeriods = parsed.openingConducted,
                        )
                        semesterRepository.updateSemester(updated)
                        var cleared = 0
                        if (updated.openingConductedPeriods == 0) {
                            val records = attendanceRepository.getRecords(updated.id)
                            records.filter { it.status == AttendanceStatus.ALREADY_INCLUDED }.forEach { record ->
                                attendanceRepository.deleteRecord(updated.id, record.date)
                                cleared++
                            }
                        }
                        syncAndRefreshWidgets()
                        dismissSemesterEditor()
                        semesterFeedback.value = if (cleared > 0) {
                            val noun = if (cleared == 1) "mark" else "marks"
                            FeedbackState("Saved semester. Cleared $cleared \"Already included\" $noun.")
                        } else {
                            FeedbackState("Saved \"${updated.name}\".")
                        }
                    }

                    SemesterEditorMode.CREATE -> {
                        val newSemester = Semester(
                            id = 0,
                            name = parsed.name,
                            startDate = parsed.startDate,
                            endDate = parsed.endDate,
                            isActive = true,
                            trackingMode = TrackingMode.DAY_WISE,
                            periodsPerDayDefault = 1,
                            usesWeeklyTimetable = false,
                            targetPercentage = parsed.targetPercentage,
                            workingDays = parsed.workingDays,
                            createdAt = timeProvider.now(),
                            openingAttendedPeriods = parsed.openingAttended,
                            openingConductedPeriods = parsed.openingConducted,
                        )
                        val newId = semesterRepository.createActiveSemester(newSemester)
                        settingsRepository.updateSettings {
                            it.copy(activeSemesterId = newId, onboardingCompleted = true)
                        }
                        syncAndRefreshWidgets()
                        dismissSemesterEditor()
                        semesterFeedback.value = FeedbackState("Created \"${parsed.name}\".")
                    }
                }
            }.onFailure {
                val stillOpen = semesterEditor.value
                if (stillOpen != null) {
                    semesterEditor.value = stillOpen.copy(
                        isSaving = false,
                        errors = listOf("Couldn't save semester changes."),
                    )
                }
            }
        }
    }

    fun activateSemester(semesterId: Long) {
        viewModelScope.launch {
            runCatching {
                val target = semesterRepository.getSemester(semesterId) ?: return@launch
                semesterRepository.activateSemester(semesterId)
                settingsRepository.updateSettings { it.copy(activeSemesterId = semesterId) }
                syncAndRefreshWidgets()
                semesterFeedback.value = FeedbackState("Switched to \"${target.name}\".")
            }.onFailure {
                semesterFeedback.value = FeedbackState("Couldn't switch semesters.", isError = true)
            }
        }
    }

    fun requestDeleteSemester(semesterId: Long) {
        viewModelScope.launch {
            val all = semesterRepository.getSemesters()
            if (all.size <= 1) {
                semesterFeedback.value = FeedbackState("You need at least one semester.", isError = true)
                return@launch
            }
            val target = all.firstOrNull { it.id == semesterId } ?: return@launch
            pendingDelete.value = SettingsStateFactory.deleteConfirm(target)
        }
    }

    fun dismissDeleteSemester() {
        pendingDelete.value = null
    }

    fun confirmDeleteSemester() {
        val confirm = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch {
            runCatching {
                val all = semesterRepository.getSemesters()
                if (all.size <= 1) {
                    semesterFeedback.value = FeedbackState("You need at least one semester.", isError = true)
                    return@launch
                }
                val target = all.firstOrNull { it.id == confirm.semesterId } ?: return@launch
                semesterRepository.deleteSemester(target.id)
                if (target.isActive) {
                    val replacement = all.firstOrNull { it.id != target.id }
                    if (replacement != null) {
                        semesterRepository.activateSemester(replacement.id)
                        settingsRepository.updateSettings { it.copy(activeSemesterId = replacement.id) }
                    }
                }
                syncAndRefreshWidgets()
                semesterFeedback.value = FeedbackState("Deleted \"${target.name}\".")
            }.onFailure {
                semesterFeedback.value = FeedbackState("Couldn't delete semester.", isError = true)
            }
        }
    }

    fun dismissSemesterMessage() {
        semesterFeedback.value = FeedbackState()
    }

    // -----------------------------------------------------------------------------------------
    // Backup & restore
    // -----------------------------------------------------------------------------------------

    fun exportBackup(uri: Uri) {
        if (backupState.value.busy) return
        backupState.value = BackupUiHolder(busy = true)
        viewModelScope.launch {
            val result = backupController.writeBackup(uri)
            backupState.value = if (result.isSuccess) {
                BackupUiHolder(busy = false, message = "Backup exported.", isError = false)
            } else {
                BackupUiHolder(busy = false, message = "Couldn't export backup.", isError = true)
            }
        }
    }

    fun prepareRestore(uri: Uri) {
        if (backupState.value.busy) return
        backupState.value = BackupUiHolder(busy = true)
        viewModelScope.launch {
            when (val result = backupController.readBackup(uri)) {
                is BackupReadResult.Success -> {
                    pendingRestoreFile = result.file
                    val name = uri.lastPathSegment
                        ?.substringAfterLast('/')
                        ?.substringAfterLast(':')
                        ?.takeIf { it.isNotBlank() }
                        ?: "Selected backup"
                    val preview = SettingsStateFactory.formatRestorePreview(
                        fileName = name,
                        preview = backupController.preview(result.file),
                    )
                    backupState.value = BackupUiHolder(busy = false, preview = preview)
                }

                is BackupReadResult.Failure -> {
                    pendingRestoreFile = null
                    backupState.value = BackupUiHolder(
                        busy = false,
                        message = result.reason,
                        isError = true,
                    )
                }
            }
        }
    }

    fun confirmRestore() {
        val file = pendingRestoreFile ?: return
        pendingRestoreFile = null
        backupState.value = BackupUiHolder(busy = true)
        viewModelScope.launch {
            val result = backupController.restore(file)
            backupState.value = if (result.isSuccess) {
                BackupUiHolder(busy = false, message = "Backup restored.", isError = false)
            } else {
                BackupUiHolder(busy = false, message = "Couldn't restore backup. Existing data was kept.", isError = true)
            }
        }
    }

    fun dismissRestore() {
        pendingRestoreFile = null
        backupState.value = backupState.value.copy(preview = null)
    }

    fun dismissBackupMessage() {
        backupState.value = backupState.value.copy(message = null, isError = false)
    }

    // -----------------------------------------------------------------------------------------
    // Reminders & widget
    // -----------------------------------------------------------------------------------------

    /** Opts in to reminders; the UI separately requests the Android 13+ runtime permission. */
    fun enableReminders() {
        viewModelScope.launch {
            updateAndSync { it.copy(notificationsAsked = true) }
        }
    }

    fun setReminderEnabled(kind: ReminderKind, enabled: Boolean) {
        viewModelScope.launch {
            updateAndSync { kind.withEnabled(it, enabled) }
        }
    }

    fun openTimeEditor(kind: ReminderKind) {
        viewModelScope.launch {
            val settings = settingsRepository.getSettings()
            _timeDialog.value = SettingsStateFactory.timeDialog(kind, kind.minuteOfDay(settings))
        }
    }

    fun incrementHour() = adjustDialog(hourDelta = 1, minuteDelta = 0)

    fun decrementHour() = adjustDialog(hourDelta = -1, minuteDelta = 0)

    fun incrementMinute() = adjustDialog(hourDelta = 0, minuteDelta = 1)

    fun decrementMinute() = adjustDialog(hourDelta = 0, minuteDelta = -1)

    fun dismissTimeEditor() {
        _timeDialog.value = null
    }

    fun saveTime() {
        val dialog = _timeDialog.value ?: return
        _timeDialog.value = null
        val minuteOfDay = dialog.hour * 60 + dialog.minute
        viewModelScope.launch {
            updateAndSync { dialog.kind.withMinuteOfDay(it, minuteOfDay) }
        }
    }

    fun requestWidgetPin() {
        runCatching { widgetPinManager.requestPin() }
        widgetPinSupported.value = widgetPinManager.isPinSupported()
    }

    fun openNotificationSettings() {
        runCatching { systemSettingsNavigator.openNotificationSettings() }
    }

    /** Called on ON_RESUME and after the runtime permission dialog returns. */
    fun refresh() {
        notificationsAllowed.value = notificationGate.canPostNotifications()
        widgetPinSupported.value = widgetPinManager.isPinSupported()
        viewModelScope.launch { syncSchedule() }
    }

    fun onNotificationPermissionResult() {
        refresh()
    }

    private fun adjustDialog(hourDelta: Int, minuteDelta: Int) {
        _timeDialog.value = _timeDialog.value?.let { dialog ->
            val hour = if (hourDelta == 0) {
                dialog.hour
            } else {
                SettingsStateFactory.adjustHour(dialog.hour, hourDelta)
            }
            val minute = if (minuteDelta == 0) {
                dialog.minute
            } else {
                SettingsStateFactory.adjustMinute(dialog.minute, minuteDelta)
            }
            SettingsStateFactory.timeDialogAfter(dialog, hour, minute)
        }
    }

    private suspend fun updateAndSync(transform: (UserSettings) -> UserSettings) {
        val updated = settingsRepository.updateSettings(transform)
        reminderScheduler.sync(updated, semesterRepository.getActiveSemester() != null)
    }

    private suspend fun syncSchedule() {
        reminderScheduler.sync(
            settingsRepository.getSettings(),
            semesterRepository.getActiveSemester() != null,
        )
    }

    private suspend fun syncAndRefreshWidgets() {
        runCatching {
            reminderScheduler.sync(
                settingsRepository.getSettings(),
                semesterRepository.getActiveSemester() != null,
            )
        }
        runCatching { widgetUpdater.updateAll() }
    }
}

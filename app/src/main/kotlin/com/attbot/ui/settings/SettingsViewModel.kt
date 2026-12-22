package com.attbot.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.attbot.domain.model.UserSettings
import com.attbot.domain.repository.SemesterRepository
import com.attbot.domain.repository.SettingsRepository
import com.attbot.reminders.NotificationGate
import com.attbot.reminders.ReminderKind
import com.attbot.reminders.ReminderScheduler
import com.attbot.settings.SystemSettingsNavigator
import com.attbot.widget.WidgetPinManager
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
 * Settings ViewModel (Phase 5): opt-in reminder preferences, reminder time editor, notification
 * permission state/banner and the home-screen widget pin request.
 *
 * Every settings mutation is persisted through [SettingsRepository] and immediately followed by
 * [ReminderScheduler.sync] so the WorkManager chains match what the user sees. `refresh()` is
 * called on resume to pick up permission changes made in system settings and to re-sync.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val semesterRepository: SemesterRepository,
    private val notificationGate: NotificationGate,
    private val reminderScheduler: ReminderScheduler,
    private val widgetPinManager: WidgetPinManager,
    private val systemSettingsNavigator: SystemSettingsNavigator,
) : ViewModel() {

    private val notificationsAllowed = MutableStateFlow(notificationGate.canPostNotifications())
    private val widgetPinSupported = MutableStateFlow(widgetPinManager.isPinSupported())

    private val _timeDialog = MutableStateFlow<ReminderTimeDialogUi?>(null)
    val timeDialog: StateFlow<ReminderTimeDialogUi?> = _timeDialog.asStateFlow()

    val uiState: StateFlow<SettingsUiState?> = combine(
        settingsRepository.settings,
        semesterRepository.observeActiveSemester(),
        notificationsAllowed,
        widgetPinSupported,
    ) { settings, semester, allowed, pinSupported ->
        SettingsStateFactory.build(
            settings = settings,
            semesterName = semester?.name.orEmpty(),
            notificationsAllowed = allowed,
            widgetPinSupported = pinSupported,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch { syncSchedule() }
    }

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
}

package com.attbot.ui.start

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.attbot.domain.repository.AttendanceRepository
import com.attbot.domain.repository.HolidayRepository
import com.attbot.domain.repository.SemesterRepository
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.time.TimeProvider
import com.attbot.reminders.ReminderScheduler
import com.attbot.widget.WidgetRefreshScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Which top-level surface the app should show. */
enum class AppStage {
    LOADING,
    ONBOARDING,
    HOME,
}

/**
 * Decides between onboarding and the main shell from persisted settings + the active semester.
 * Onboarding is shown until a semester exists AND settings say onboarding completed; saving the
 * onboarding form flips both, and this flow automatically moves the app to Home.
 *
 * Also idempotently seeds the bundled Indian holiday JSON before leaving LOADING. Seeding keeps
 * existing user toggles and is versioned, so after the first launch it costs one preferences read
 * (no asset I/O, JSON parse, inserts or summary recompute). After seeding, the active semester's
 * cached summary is refreshed only when its `today` fields are stale, which keeps the invariant
 * "fresh on every app open" at the cost of one row read on launches later the same day.
 *
 * Finally, it keeps the WorkManager reminder chains in sync with the persisted reminder settings
 * and the presence of an active semester (so disabling onboarding/reset or editing times cancels or
 * re-times both reminders immediately), and makes sure the midnight widget-refresh request exists.
 */
@HiltViewModel
class AppStartViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val semesterRepository: SemesterRepository,
    private val holidayRepository: HolidayRepository,
    private val attendanceRepository: AttendanceRepository,
    private val timeProvider: TimeProvider,
    reminderScheduler: ReminderScheduler,
    widgetRefreshScheduler: WidgetRefreshScheduler,
) : ViewModel() {

    private val holidaysSeeded = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            runCatching { holidayRepository.ensureBundledHolidaysLoaded() }
            // Do not make the first frame wait for the summary refresh: HOME can render from
            // live flows, and this runs right after in the background.
            holidaysSeeded.value = true
            runCatching { refreshStaleSummary() }
        }
        viewModelScope.launch {
            combine(
                settingsRepository.settings,
                semesterRepository.observeActiveSemester(),
            ) { settings, activeSemester ->
                ReminderSyncInput(settings, activeSemester != null)
            }
                .distinctUntilChanged()
                .collect { input ->
                    runCatching { reminderScheduler.sync(input.settings, input.hasActiveSemester) }
                }
        }
        // One request per day, self-rescheduling, so the widget's "today" rolls over at midnight
        // even when the launcher ignores updatePeriodMillis and the app stays closed.
        viewModelScope.launch {
            runCatching { widgetRefreshScheduler.sync() }
        }
    }

    val stage: StateFlow<AppStage> = combine(
        holidaysSeeded,
        settingsRepository.settings,
        semesterRepository.observeActiveSemester(),
    ) { seeded, settings, activeSemester ->
        when {
            !seeded -> AppStage.LOADING
            settings.onboardingCompleted && activeSemester != null -> AppStage.HOME
            else -> AppStage.ONBOARDING
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppStage.LOADING)

    /** Recomputes the active cached summary only if it was computed for another day. */
    private suspend fun refreshStaleSummary() {
        val semester = semesterRepository.getActiveSemester() ?: return
        val summary = attendanceRepository.getSummary(semester.id) ?: return
        if (summary.today != timeProvider.today()) {
            attendanceRepository.recomputeSummary(semester.id)
        }
    }

    private data class ReminderSyncInput(
        val settings: com.attbot.domain.model.UserSettings,
        val hasActiveSemester: Boolean,
    )
}

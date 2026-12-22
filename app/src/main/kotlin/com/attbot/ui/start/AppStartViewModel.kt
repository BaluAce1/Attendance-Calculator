package com.attbot.ui.start

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.attbot.domain.repository.HolidayRepository
import com.attbot.domain.repository.SemesterRepository
import com.attbot.domain.repository.SettingsRepository
import com.attbot.reminders.ReminderScheduler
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
 * existing user toggles, and recomputes the active cached summary so its `today` fields are fresh
 * every time the app opens.
 *
 * Finally, it keeps the WorkManager reminder chains in sync with the persisted reminder settings
 * and the presence of an active semester (so disabling onboarding/reset or editing times cancels or
 * re-times both reminders immediately).
 */
@HiltViewModel
class AppStartViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    semesterRepository: SemesterRepository,
    holidayRepository: HolidayRepository,
    reminderScheduler: ReminderScheduler,
) : ViewModel() {

    private val holidaysSeeded = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            runCatching { holidayRepository.ensureBundledHolidaysLoaded() }
            holidaysSeeded.value = true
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

    private data class ReminderSyncInput(
        val settings: com.attbot.domain.model.UserSettings,
        val hasActiveSemester: Boolean,
    )
}

package com.attbot.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import com.attbot.domain.repository.SemesterRepository
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.repository.TimetableRepository
import com.attbot.domain.time.TimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One-shot user intents from the onboarding screen (UDF: UI -> ViewModel only). */
sealed interface OnboardingEvent {
    data class NameChanged(val value: String) : OnboardingEvent
    data class TrackingModeChanged(val mode: TrackingMode) : OnboardingEvent
    data class PeriodsPerDayDelta(val delta: Int) : OnboardingEvent
    data class WeeklyTimetableToggled(val enabled: Boolean) : OnboardingEvent
    data class TimetableDayDelta(val day: DayOfWeek, val delta: Int) : OnboardingEvent
    data class WorkingDayToggled(val day: DayOfWeek) : OnboardingEvent
    data class OpeningAttendedChanged(val value: String) : OnboardingEvent
    data class OpeningConductedChanged(val value: String) : OnboardingEvent
    data class TargetChanged(val value: String) : OnboardingEvent
    data class StartDateChanged(val value: String) : OnboardingEvent
    data class EndDateChanged(val value: String) : OnboardingEvent
    data class StateSelected(val code: String?) : OnboardingEvent
    data object Save : OnboardingEvent
}

/**
 * Onboarding / setup ViewModel: owns the form state, validates via [OnboardingValidator] and
 * persists the first active semester, its timetable and user settings atomically enough that a
 * failure leaves the user on the form with a readable message.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val semesterRepository: SemesterRepository,
    private val timetableRepository: TimetableRepository,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState.initial(timeProvider.today()))
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun onEvent(event: OnboardingEvent) {
        when (event) {
            is OnboardingEvent.NameChanged -> onNameChange(event.value)
            is OnboardingEvent.TrackingModeChanged -> onTrackingModeChange(event.mode)
            is OnboardingEvent.PeriodsPerDayDelta -> onPeriodsPerDayChange(event.delta)
            is OnboardingEvent.WeeklyTimetableToggled -> onWeeklyTimetableToggle(event.enabled)
            is OnboardingEvent.TimetableDayDelta -> onTimetableDayChange(event.day, event.delta)
            is OnboardingEvent.WorkingDayToggled -> onWorkingDayToggle(event.day)
            is OnboardingEvent.OpeningAttendedChanged -> onOpeningAttendedChange(event.value)
            is OnboardingEvent.OpeningConductedChanged -> onOpeningConductedChange(event.value)
            is OnboardingEvent.TargetChanged -> onTargetChange(event.value)
            is OnboardingEvent.StartDateChanged -> onStartDateChange(event.value)
            is OnboardingEvent.EndDateChanged -> onEndDateChange(event.value)
            is OnboardingEvent.StateSelected -> onStateSelected(event.code)
            OnboardingEvent.Save -> save()
        }
    }

    fun onNameChange(value: String) = _uiState.update { it.copy(semesterName = value, errorMessage = null) }

    fun onTrackingModeChange(mode: TrackingMode) = _uiState.update { state ->
        state.copy(
            trackingMode = mode,
            usesWeeklyTimetable = if (mode == TrackingMode.DAY_WISE) false else state.usesWeeklyTimetable,
            errors = emptyList(),
            errorMessage = null,
        )
    }

    fun onPeriodsPerDayChange(delta: Int) = _uiState.update { state ->
        val next = (state.periodsPerDay + delta).coerceIn(1, OnboardingUiState.MAX_PERIODS_PER_DAY)
        val timetable = if (state.usesWeeklyTimetable) {
            state.workingDays.associateWith { day -> state.timetable[day] ?: next }
        } else {
            state.timetable
        }
        state.copy(periodsPerDay = next, timetable = timetable, errors = emptyList())
    }

    fun onWeeklyTimetableToggle(enabled: Boolean) = _uiState.update { state ->
        state.copy(
            usesWeeklyTimetable = state.isPeriodWise && enabled,
            timetable = if (enabled && state.isPeriodWise) {
                state.workingDays.associateWith { day -> state.timetable[day] ?: state.periodsPerDay }
            } else {
                state.timetable
            },
            errors = emptyList(),
        )
    }

    fun onTimetableDayChange(day: DayOfWeek, delta: Int) = _uiState.update { state ->
        val current = state.timetable[day] ?: state.periodsPerDay
        val next = (current + delta).coerceIn(0, OnboardingUiState.MAX_PERIODS_PER_DAY)
        state.copy(timetable = state.timetable + (day to next), errors = emptyList())
    }

    fun onWorkingDayToggle(day: DayOfWeek) = _uiState.update { state ->
        val nextDays = if (day in state.workingDays) state.workingDays - day else state.workingDays + day
        val nextTimetable = if (state.usesWeeklyTimetable) {
            nextDays.associateWith { d -> state.timetable[d] ?: state.periodsPerDay }
        } else {
            state.timetable
        }
        state.copy(workingDays = nextDays, timetable = nextTimetable, errors = emptyList())
    }

    fun onOpeningAttendedChange(value: String) = _uiState.update {
        it.copy(openingAttendedText = value.filter(Char::isDigit).take(6), errorMessage = null)
    }

    fun onOpeningConductedChange(value: String) = _uiState.update {
        it.copy(openingConductedText = value.filter(Char::isDigit).take(6), errorMessage = null)
    }

    fun onTargetChange(value: String) = _uiState.update {
        it.copy(targetText = value.filter { ch -> ch.isDigit() || ch == '.' }.take(6), errorMessage = null)
    }

    fun onStartDateChange(value: String) = _uiState.update { it.copy(startDateText = value.trim(), errorMessage = null) }

    fun onEndDateChange(value: String) = _uiState.update { it.copy(endDateText = value.trim(), errorMessage = null) }

    fun onStateSelected(code: String?) = _uiState.update { it.copy(stateCode = code, errorMessage = null) }

    fun save() {
        val state = _uiState.value
        if (state.isSaving) return
        when (val validation = OnboardingValidator.validate(state, timeProvider.now())) {
            is OnboardingValidation.Invalid -> _uiState.update {
                it.copy(errors = validation.errors, errorMessage = null)
            }
            is OnboardingValidation.Valid -> {
                _uiState.update { it.copy(isSaving = true, errors = emptyList(), errorMessage = null) }
                viewModelScope.launch {
                    try {
                        val draft = validation.draft
                        val newId = semesterRepository.createActiveSemester(draft.semester)
                        timetableRepository.replaceTimetable(
                            WeeklyTimetable(
                                semesterId = newId,
                                periodsByDay = if (draft.semester.usesWeeklyTimetable) draft.timetable.periodsByDay else emptyMap(),
                            ),
                        )
                        settingsRepository.updateSettings { settings ->
                            settings.copy(
                                onboardingCompleted = true,
                                activeSemesterId = newId,
                                selectedStateCode = draft.stateCode,
                            )
                        }
                        _uiState.update { it.copy(isSaving = false) }
                    } catch (e: Exception) {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                errorMessage = e.message ?: "Couldn't save your semester. Please try again.",
                            )
                        }
                    }
                }
            }
        }
    }
}

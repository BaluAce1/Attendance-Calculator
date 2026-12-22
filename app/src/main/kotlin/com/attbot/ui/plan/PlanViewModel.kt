package com.attbot.ui.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.attbot.core.common.PercentFormatter
import com.attbot.core.common.TodayRefreshGate
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.repository.AttendanceRepository
import com.attbot.domain.repository.HolidayRepository
import com.attbot.domain.repository.SemesterRepository
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.repository.TimetableRepository
import com.attbot.domain.time.TimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Plan ViewModel (MVVM + unidirectional data flow).
 *
 * The planning calendar is a local simulation: [planMarks] is an in-memory map of hypothetical
 * attended/absent days and is never written to Room or DataStore. The only real write exposed here
 * is updating the active semester's target percentage via [SemesterRepository.updateSemester],
 * which recomputes the cached summary transactionally inside the repository.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlanViewModel @Inject constructor(
    private val attendanceRepository: AttendanceRepository,
    private val semesterRepository: SemesterRepository,
    private val timetableRepository: TimetableRepository,
    private val holidayRepository: HolidayRepository,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private val refreshTick = MutableStateFlow(0)
    private val todayRefreshGate = TodayRefreshGate(timeProvider)
    private val planMarks = MutableStateFlow<Map<LocalDate, PlanDayMark>>(emptyMap())

    private val _targetDialog = MutableStateFlow<TargetEditUiState?>(null)
    val targetDialog: StateFlow<TargetEditUiState?> = _targetDialog.asStateFlow()

    val uiState: StateFlow<PlanUiState?> = refreshTick
        .flatMapLatest {
            combine(
                semesterRepository.observeActiveSemester(),
                settingsRepository.settings,
            ) { semester, settings -> semester to settings.selectedStateCode }
                .flatMapLatest { (semester, stateCode) ->
                    if (semester == null) {
                        flowOf(null)
                    } else {
                        combine(
                            attendanceRepository.observeRecords(semester.id),
                            timetableRepository.observeTimetable(semester.id),
                            holidayRepository.observeEnabledHolidayDates(stateCode),
                            planMarks,
                        ) { records, timetable, holidays, marks ->
                            val effectiveTimetable = if (
                                semester.trackingMode == TrackingMode.PERIOD_WISE &&
                                semester.usesWeeklyTimetable
                            ) {
                                timetable
                            } else {
                                null
                            }
                            PlanStateFactory.build(
                                semester = semester,
                                timetable = effectiveTimetable,
                                records = records,
                                enabledHolidayDates = holidays,
                                today = timeProvider.today(),
                                now = timeProvider.now(),
                                planMarks = marks,
                            )
                        }
                    }
                }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Re-reads "today" and recomputes the visible planner (e.g. after returning at midnight).
     * Same-day resumes are no-ops; only a real date rollover needs the rebuild.
     */
    fun refresh() {
        if (!todayRefreshGate.shouldRefresh()) return
        refreshTick.update { it + 1 }
        viewModelScope.launch {
            semesterRepository.getActiveSemester()?.let { attendanceRepository.recomputeSummary(it.id) }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Hypothetical plan calendar
    // ---------------------------------------------------------------------------------------

    /** Tapping a day marks it attended. Non-editable cells (holiday, Sunday, recorded, etc.) ignore. */
    fun markPlannedAttended(date: LocalDate) {
        if (!isPlannable(date)) return
        planMarks.update { it + (date to PlanDayMark.ATTENDED) }
    }

    /** Long-pressing a day marks it absent. Non-editable cells ignore. */
    fun markPlannedAbsent(date: LocalDate) {
        if (!isPlannable(date)) return
        planMarks.update { it + (date to PlanDayMark.ABSENT) }
    }

    /** Clears every hypothetical mark; real attendance is untouched. */
    fun resetPlan() {
        planMarks.value = emptyMap()
    }

    private fun isPlannable(date: LocalDate): Boolean =
        uiState.value?.calendar?.days?.any { it.date == date && it.isInteractive } == true

    // ---------------------------------------------------------------------------------------
    // Target editing
    // ---------------------------------------------------------------------------------------

    fun openTargetEditor() {
        viewModelScope.launch {
            val semester = semesterRepository.getActiveSemester() ?: return@launch
            _targetDialog.value = PlanStateFactory.targetDialog(
                semester = semester,
                targetText = PercentFormatter.formatTrimmed(semester.targetPercentage),
            )
        }
    }

    fun onTargetInputChange(text: String) {
        _targetDialog.update { current ->
            current?.let { PlanStateFactory.targetDialogAfterInput(it, text) }
        }
    }

    fun selectTargetPreset(valueText: String) {
        onTargetInputChange(valueText)
    }

    fun dismissTargetEditor() {
        _targetDialog.value = null
    }

    fun saveTarget() {
        val current = _targetDialog.value ?: return
        viewModelScope.launch {
            val semester = semesterRepository.getActiveSemester()
            if (semester == null) {
                _targetDialog.value = null
                return@launch
            }
            val parsed = PlanStateFactory.parseTargetInput(current.targetText)
            val newTarget = parsed.value
            if (parsed.error != null || newTarget == null) {
                _targetDialog.update {
                    it?.copy(errors = listOf(parsed.error ?: "Enter a target percentage."))
                }
                return@launch
            }
            if (newTarget == semester.targetPercentage) {
                _targetDialog.value = null
                return@launch
            }
            val saved = runCatching {
                semesterRepository.updateSemester(semester.copy(targetPercentage = newTarget))
            }.isSuccess
            if (saved) {
                _targetDialog.value = null
            } else {
                _targetDialog.update {
                    it?.copy(errors = listOf("Couldn't save your target. Try again."))
                }
            }
        }
    }
}

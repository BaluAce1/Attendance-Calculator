package com.attbot.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.attbot.core.common.TodayRefreshGate
import com.attbot.domain.calculator.AttendanceEngine
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.DayKind
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import com.attbot.domain.repository.AttendanceRepository
import com.attbot.domain.repository.HolidayRepository
import com.attbot.domain.repository.SemesterRepository
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.repository.TimetableRepository
import com.attbot.domain.time.TimeProvider
import com.attbot.ui.home.EditTodayUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Calendar ViewModel (MVVM + UDF) for the month grid and selected-day editing.
 *
 * Business rules mirrored from [AttendanceEngine]:
 * - Attendance can be marked (present / absent / partial) on conducted class days on or before
 *   today. New marks snapshot the scheduled periods for that weekday; editing an already counted
 *   record keeps that record's saved totals.
 * - An enabled holiday (or outside semester / non-working day) cannot be marked directly — turn
 *   the holiday off in Holidays management instead.
 * - Working days inside the semester can be overridden as "Holiday" or "No class" (including
 *   future dates). A stored override or attendance mark can be cleared back to the natural state,
 *   and marking attendance on an override day replaces the override.
 * - Every write goes through [AttendanceRepository], which recomputes the cached summary in the
 *   same transaction, so Home, the gauge and Calendar stay consistent.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val attendanceRepository: AttendanceRepository,
    private val semesterRepository: SemesterRepository,
    private val timetableRepository: TimetableRepository,
    private val holidayRepository: HolidayRepository,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private data class ActiveContext(
        val semester: Semester,
        val timetable: WeeklyTimetable?,
        val enabledHolidayDates: Set<LocalDate>,
    )

    private data class CalendarSelection(
        val tick: Int,
        val month: YearMonth,
        val selectedDate: LocalDate,
        val selectedStateCode: String?,
    )

    private val initialToday: LocalDate = timeProvider.today()
    private val refreshTick = MutableStateFlow(0)
    private val todayRefreshGate = TodayRefreshGate(timeProvider)
    private val currentMonth = MutableStateFlow(YearMonth.from(initialToday))
    private val selectedDate = MutableStateFlow(initialToday)

    private val _editState = MutableStateFlow<EditTodayUiState?>(null)
    val editState: StateFlow<EditTodayUiState?> = _editState.asStateFlow()

    private val selection: Flow<CalendarSelection> = combine(
        refreshTick,
        currentMonth,
        selectedDate,
        settingsRepository.settings,
    ) { tick, month, date, settings ->
        CalendarSelection(tick, month, date, settings.selectedStateCode)
    }

    val uiState: StateFlow<CalendarUiState?> = selection
        .flatMapLatest { key ->
            semesterRepository.observeActiveSemester().flatMapLatest { semester ->
                if (semester == null) {
                    flowOf(null)
                } else {
                    combine(
                        attendanceRepository.observeRecords(semester.id),
                        timetableRepository.observeTimetable(semester.id),
                        holidayRepository.observeHolidays(key.selectedStateCode),
                    ) { records, timetable, holidays ->
                        val effectiveTimetable = if (
                            semester.trackingMode == TrackingMode.PERIOD_WISE &&
                            semester.usesWeeklyTimetable
                        ) {
                            timetable
                        } else {
                            null
                        }
                        CalendarStateFactory.build(
                            semester = semester,
                            timetable = effectiveTimetable,
                            records = records,
                            holidays = holidays,
                            month = key.month,
                            selectedDate = key.selectedDate,
                            today = timeProvider.today(),
                        )
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // ---------------------------------------------------------------------------------------
    // Month navigation + selection
    // ---------------------------------------------------------------------------------------

    fun previousMonth() {
        shiftMonth(-1)
    }

    fun nextMonth() {
        shiftMonth(1)
    }

    /** Moves the visible month back to today and selects today. */
    fun goToToday() {
        val today = timeProvider.today()
        currentMonth.value = YearMonth.from(today)
        selectedDate.value = today
    }

    /** Selects [date] and moves the visible month to contain it. */
    fun selectDate(date: LocalDate) {
        currentMonth.value = YearMonth.from(date)
        selectedDate.value = date
    }

    private fun shiftMonth(delta: Long) {
        val target = currentMonth.value.plusMonths(delta)
        val currentSelected = selectedDate.value
        val day = minOf(currentSelected.dayOfMonth, target.lengthOfMonth())
        currentMonth.value = target
        selectedDate.value = target.atDay(day)
    }

    /**
     * Re-reads "today" on resume and refreshes the cached summary's `today` fields.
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
    // Attendance marking on the selected day
    // ---------------------------------------------------------------------------------------

    fun markSelectedPresent() = markSelected(absent = false)

    fun markSelectedAbsent() = markSelected(absent = true)

    private fun markSelected(absent: Boolean) {
        val date = selectedDate.value
        viewModelScope.launch {
            val context = activeContext() ?: return@launch
            val today = timeProvider.today()
            if (date.isAfter(today)) return@launch
            if (!isClassDayEligible(context, date)) return@launch
            val existing = attendanceRepository.getRecord(context.semester.id, date)
            // Already-included days must be cleared before they can become Present/Absent.
            if (existing?.status == AttendanceStatus.ALREADY_INCLUDED) return@launch
            val countedExisting = existing?.takeIf { it.isCounted }
            val total = countedExisting?.periodsTotal
                ?: AttendanceEngine.dayCapacity(context.semester, context.timetable, date.dayOfWeek)
            if (total <= 0) return@launch
            val record = if (absent) {
                AttendanceRecord.absent(
                    semesterId = context.semester.id,
                    date = date,
                    periodsTotal = total,
                    updatedAt = timeProvider.now(),
                    isAutoMarked = false,
                )
            } else {
                AttendanceRecord.present(
                    semesterId = context.semester.id,
                    date = date,
                    periodsTotal = total,
                    periodsPresent = total,
                    updatedAt = timeProvider.now(),
                    isAutoMarked = false,
                )
            }
            attendanceRepository.saveRecord(record)
        }
    }

    // ---------------------------------------------------------------------------------------
    // Partial marking editor (period chips / single day-wise Present chip)
    // ---------------------------------------------------------------------------------------

    fun openEditor() {
        val date = selectedDate.value
        viewModelScope.launch {
            val context = activeContext() ?: return@launch
            val today = timeProvider.today()
            if (date.isAfter(today)) return@launch
            if (!isClassDayEligible(context, date)) return@launch
            val existing = attendanceRepository.getRecord(context.semester.id, date)
            if (existing?.status == AttendanceStatus.ALREADY_INCLUDED) return@launch
            if (existing != null && !existing.isCounted) return@launch
            val countedExisting = existing
            val total = countedExisting?.periodsTotal
                ?: AttendanceEngine.dayCapacity(context.semester, context.timetable, date.dayOfWeek)
            if (total <= 0) return@launch
            val selected = when {
                countedExisting == null -> (1..total).toSet()
                countedExisting.status == AttendanceStatus.PRESENT ->
                    (1..countedExisting.periodsPresent.coerceIn(0, total)).toSet()
                else -> emptySet()
            }
            _editState.value = EditTodayUiState(
                isPeriodWise = context.semester.trackingMode == TrackingMode.PERIOD_WISE,
                totalPeriods = total,
                selectedPeriods = selected,
                dateLabel = date.format(
                    DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault()),
                ),
                isExisting = countedExisting != null,
            )
        }
    }

    fun toggleEditPeriod(period: Int) {
        _editState.update { state ->
            if (state == null || period !in 1..state.totalPeriods) return@update state
            val next = if (period in state.selectedPeriods) {
                state.selectedPeriods - period
            } else {
                state.selectedPeriods + period
            }
            state.copy(selectedPeriods = next)
        }
    }

    fun selectAllEditPeriods() {
        _editState.update { state ->
            state?.copy(selectedPeriods = (1..state.totalPeriods).toSet())
        }
    }

    fun clearEditPeriods() {
        _editState.update { state -> state?.copy(selectedPeriods = emptySet()) }
    }

    fun dismissEdit() {
        _editState.value = null
    }

    fun saveEdit() {
        val edit = _editState.value ?: return
        val date = selectedDate.value
        viewModelScope.launch {
            _editState.value = null
            val context = activeContext() ?: return@launch
            val today = timeProvider.today()
            if (date.isAfter(today)) return@launch
            if (!isClassDayEligible(context, date)) return@launch
            val existing = attendanceRepository.getRecord(context.semester.id, date)
            if (existing?.status == AttendanceStatus.ALREADY_INCLUDED) return@launch
            val presentCount = edit.selectedPeriods.size.coerceIn(0, edit.totalPeriods)
            val record = if (presentCount == 0) {
                AttendanceRecord.absent(
                    semesterId = context.semester.id,
                    date = date,
                    periodsTotal = edit.totalPeriods,
                    updatedAt = timeProvider.now(),
                    isAutoMarked = false,
                )
            } else {
                AttendanceRecord.present(
                    semesterId = context.semester.id,
                    date = date,
                    periodsTotal = edit.totalPeriods,
                    periodsPresent = presentCount,
                    updatedAt = timeProvider.now(),
                    isAutoMarked = false,
                )
            }
            attendanceRepository.saveRecord(record)
        }
    }

    // ---------------------------------------------------------------------------------------
    // Holiday / no-class overrides + clearing
    // ---------------------------------------------------------------------------------------

    fun applyHolidayOverride() {
        val date = selectedDate.value
        viewModelScope.launch {
            val context = activeContext() ?: return@launch
            if (!isWorkingDayInsideSemester(context, date)) return@launch
            if (date in context.enabledHolidayDates) return@launch
            val existing = attendanceRepository.getRecord(context.semester.id, date)
            if (existing?.status == AttendanceStatus.HOLIDAY) return@launch
            attendanceRepository.saveRecord(
                AttendanceRecord.holiday(
                    semesterId = context.semester.id,
                    date = date,
                    updatedAt = timeProvider.now(),
                ),
            )
        }
    }

    fun applyNoClassOverride() {
        val date = selectedDate.value
        viewModelScope.launch {
            val context = activeContext() ?: return@launch
            if (!isWorkingDayInsideSemester(context, date)) return@launch
            if (date in context.enabledHolidayDates) return@launch
            val existing = attendanceRepository.getRecord(context.semester.id, date)
            if (existing?.status == AttendanceStatus.NO_CLASS) return@launch
            attendanceRepository.saveRecord(
                AttendanceRecord.noClass(
                    semesterId = context.semester.id,
                    date = date,
                    updatedAt = timeProvider.now(),
                ),
            )
        }
    }

    fun clearSelectedDay() {
        val date = selectedDate.value
        viewModelScope.launch {
            val semester = semesterRepository.getActiveSemester() ?: return@launch
            attendanceRepository.deleteRecord(semester.id, date)
        }
    }

    // ---------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------

    /** Working weekday inside the semester that is not an enabled holiday (0-period days excluded). */
    private fun isClassDayEligible(context: ActiveContext, date: LocalDate): Boolean {
        if (!isWorkingDayInsideSemester(context, date)) return false
        if (date in context.enabledHolidayDates) return false
        return AttendanceEngine.dayCapacity(context.semester, context.timetable, date.dayOfWeek) > 0
    }

    private fun isWorkingDayInsideSemester(context: ActiveContext, date: LocalDate): Boolean {
        val semester = context.semester
        if (date.isBefore(semester.startDate) || date.isAfter(semester.endDate)) return false
        return date.dayOfWeek in semester.workingDays
    }

    private suspend fun activeContext(): ActiveContext? {
        val semester = semesterRepository.getActiveSemester() ?: return null
        val settings = settingsRepository.getSettings()
        val timetable = if (
            semester.trackingMode == TrackingMode.PERIOD_WISE && semester.usesWeeklyTimetable
        ) {
            timetableRepository.getTimetable(semester.id)
        } else {
            null
        }
        val holidays = holidayRepository.observeEnabledHolidayDates(settings.selectedStateCode).first()
        return ActiveContext(semester, timetable, holidays)
    }
}

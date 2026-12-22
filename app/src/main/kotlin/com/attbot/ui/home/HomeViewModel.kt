package com.attbot.ui.home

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
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Named
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
 * Home ViewModel (MVVM + unidirectional data flow).
 *
 * The visible state is derived from the repository flows (active semester, its records, its
 * timetable, enabled holidays for the selected state) and recomputed by the pure domain engine
 * whenever any of them changes. All writes go through [AttendanceRepository], which recomputes
 * the cached summary in the same transaction. The ViewModel never touches Android or Room APIs
 * directly, so it is testable with plain fakes or an in-memory database.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val attendanceRepository: AttendanceRepository,
    private val semesterRepository: SemesterRepository,
    private val timetableRepository: TimetableRepository,
    private val holidayRepository: HolidayRepository,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider,
    @param:Named("undoTimeoutMillis") private val undoTimeoutMillis: Long,
) : ViewModel() {

    private data class PendingUndo(
        val semesterId: Long,
        val date: LocalDate,
        val previousRecord: AttendanceRecord?,
        val message: String,
    )

    private data class ActiveContext(
        val semester: Semester,
        val timetable: WeeklyTimetable?,
        val enabledHolidayDates: Set<LocalDate>,
    )

    private val refreshTick = MutableStateFlow(0)
    private val todayRefreshGate = TodayRefreshGate(timeProvider)
    private val pendingUndo = MutableStateFlow<PendingUndo?>(null)
    private var undoDismissJob: Job? = null

    private val _editState = MutableStateFlow<EditTodayUiState?>(null)
    val editState: StateFlow<EditTodayUiState?> = _editState.asStateFlow()

    val uiState: StateFlow<HomeUiState?> = refreshTick
        .flatMapLatest { tick ->
            combine(
                semesterRepository.observeActiveSemester(),
                settingsRepository.settings,
                pendingUndo,
            ) { semester, settings, undo -> Triple(tick, semester, settings to undo) }
        }
        .flatMapLatest { (_, semester, settingsAndUndo) ->
            val (settings, undo) = settingsAndUndo
            if (semester == null) {
                flowOf(null)
            } else {
                combine(
                    attendanceRepository.observeRecords(semester.id),
                    timetableRepository.observeTimetable(semester.id),
                    holidayRepository.observeEnabledHolidayDates(settings.selectedStateCode),
                ) { records, timetable, holidays ->
                    val effectiveTimetable = if (
                        semester.trackingMode == TrackingMode.PERIOD_WISE && semester.usesWeeklyTimetable
                    ) {
                        timetable
                    } else {
                        null
                    }
                    val now = timeProvider.now()
                    HomeStateFactory.build(
                        semester = semester,
                        timetable = effectiveTimetable,
                        records = records,
                        enabledHolidayDates = holidays,
                        today = timeProvider.today(),
                        now = now,
                        isSamplePreview = false,
                        undo = undo?.let { UndoUi(it.message) },
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Re-reads "today" and recomputes the visible state (e.g. after returning at midnight).
     * A same-day resume is a no-op: data changes already arrive through the observed flows, so
     * re-subscribing them and rewriting the cached summary on every resume was pure overhead.
     */
    fun refresh() {
        if (!todayRefreshGate.shouldRefresh()) return
        refreshTick.update { it + 1 }
        viewModelScope.launch {
            semesterRepository.getActiveSemester()?.let { attendanceRepository.recomputeSummary(it.id) }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Quick actions
    // ---------------------------------------------------------------------------------------

    fun markTodayPresent() = markToday { context, today, record, total ->
        AttendanceRecord.present(
            semesterId = context.semester.id,
            date = today,
            periodsTotal = total,
            periodsPresent = total,
            updatedAt = timeProvider.now(),
            isAutoMarked = false,
        )
    }

    fun markTodayAbsent() = markToday { context, today, record, total ->
        AttendanceRecord.absent(
            semesterId = context.semester.id,
            date = today,
            periodsTotal = total,
            updatedAt = timeProvider.now(),
            isAutoMarked = false,
        )
    }

    private fun markToday(build: (ActiveContext, LocalDate, AttendanceRecord?, Int) -> AttendanceRecord) {
        viewModelScope.launch {
            val context = activeContext() ?: return@launch
            val today = timeProvider.today()
            val existing = attendanceRepository.getRecord(context.semester.id, today)
            val resolution = AttendanceEngine.resolveDay(
                semester = context.semester,
                timetable = context.timetable,
                date = today,
                isHoliday = today in context.enabledHolidayDates,
                record = existing,
            )
            if (resolution.kind != DayKind.CONDUCTED) return@launch
            // A day that is already inside the opening totals cannot silently become Present/Absent.
            if (resolution.effectiveStatus == AttendanceStatus.ALREADY_INCLUDED) return@launch
            val total = resolution.scheduledPeriods
            if (total <= 0) return@launch
            val record = build(context, today, existing, total)
            val message = if (record.status == AttendanceStatus.PRESENT) {
                "Marked today present"
            } else {
                "Marked today absent"
            }
            persist(record, existing, message)
        }
    }

    /**
     * Marks today as already included in the onboarding opening totals. Only offered/valid on a
     * conducted, still-unmarked day when there is a non-zero opening conducted balance.
     */
    fun markTodayAlreadyIncluded() {
        viewModelScope.launch {
            val context = activeContext() ?: return@launch
            val today = timeProvider.today()
            val existing = attendanceRepository.getRecord(context.semester.id, today)
            val resolution = AttendanceEngine.resolveDay(
                semester = context.semester,
                timetable = context.timetable,
                date = today,
                isHoliday = today in context.enabledHolidayDates,
                record = existing,
            )
            if (resolution.kind != DayKind.CONDUCTED) return@launch
            if (resolution.scheduledPeriods <= 0) return@launch
            if (resolution.effectiveStatus != AttendanceStatus.UNMARKED) return@launch
            if (context.semester.openingConductedPeriods <= 0) return@launch
            val record = AttendanceRecord.alreadyIncluded(
                semesterId = context.semester.id,
                date = today,
                updatedAt = timeProvider.now(),
            )
            persist(record, existing, "Marked today as already included")
        }
    }

    /** Clears today's already-included marker (with Undo restoring it). */
    fun clearTodayAlreadyIncluded() {
        viewModelScope.launch {
            val context = activeContext() ?: return@launch
            val today = timeProvider.today()
            val existing = attendanceRepository.getRecord(context.semester.id, today) ?: return@launch
            if (existing.status != AttendanceStatus.ALREADY_INCLUDED) return@launch
            attendanceRepository.deleteRecord(context.semester.id, today)
            pendingUndo.value = PendingUndo(
                semesterId = context.semester.id,
                date = today,
                previousRecord = existing,
                message = "Cleared already-included mark",
            )
            scheduleUndoDismiss()
        }
    }

    // ---------------------------------------------------------------------------------------
    // Edit today (partial marking overlay)
    // ---------------------------------------------------------------------------------------

    fun openEditToday() {
        viewModelScope.launch {
            val context = activeContext() ?: return@launch
            val today = timeProvider.today()
            val existing = attendanceRepository.getRecord(context.semester.id, today)
            val resolution = AttendanceEngine.resolveDay(
                semester = context.semester,
                timetable = context.timetable,
                date = today,
                isHoliday = today in context.enabledHolidayDates,
                record = existing,
            )
            if (resolution.kind != DayKind.CONDUCTED) return@launch
            // Already-included days have no present/absent edit path until the marker is cleared.
            if (resolution.effectiveStatus == AttendanceStatus.ALREADY_INCLUDED) return@launch
            val total = resolution.scheduledPeriods
            if (total <= 0) return@launch
            val hasCountedRecord = existing != null && existing.isCounted
            val selected = when {
                existing == null || !hasCountedRecord -> (1..total).toSet()
                existing.status == AttendanceStatus.PRESENT ->
                    (1..existing.periodsPresent.coerceIn(0, total)).toSet()
                else -> emptySet()
            }
            _editState.value = EditTodayUiState(
                isPeriodWise = context.semester.trackingMode == TrackingMode.PERIOD_WISE,
                totalPeriods = total,
                selectedPeriods = selected,
                dateLabel = "Today · " + today.format(
                    DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()),
                ),
                isExisting = hasCountedRecord,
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
        viewModelScope.launch {
            val context = activeContext() ?: run {
                _editState.value = null
                return@launch
            }
            val today = timeProvider.today()
            val existing = attendanceRepository.getRecord(context.semester.id, today)
            if (existing?.status == AttendanceStatus.ALREADY_INCLUDED) {
                _editState.value = null
                return@launch
            }
            val presentCount = edit.selectedPeriods.size.coerceIn(0, edit.totalPeriods)
            val record = if (presentCount == 0) {
                AttendanceRecord.absent(
                    semesterId = context.semester.id,
                    date = today,
                    periodsTotal = edit.totalPeriods,
                    updatedAt = timeProvider.now(),
                    isAutoMarked = false,
                )
            } else {
                AttendanceRecord.present(
                    semesterId = context.semester.id,
                    date = today,
                    periodsTotal = edit.totalPeriods,
                    periodsPresent = presentCount,
                    updatedAt = timeProvider.now(),
                    isAutoMarked = false,
                )
            }
            _editState.value = null
            val message = when {
                record.status == AttendanceStatus.ABSENT -> "Marked today absent"
                record.isPartial -> "Marked today partial (${record.periodsPresent}/${record.periodsTotal})"
                else -> "Marked today present"
            }
            persist(record, existing, message)
        }
    }

    // ---------------------------------------------------------------------------------------
    // Undo
    // ---------------------------------------------------------------------------------------

    fun undoLastChange() {
        val undo = pendingUndo.value ?: return
        viewModelScope.launch {
            undoDismissJob?.cancel()
            undoDismissJob = null
            pendingUndo.value = null
            if (undo.previousRecord == null) {
                attendanceRepository.deleteRecord(undo.semesterId, undo.date)
            } else {
                attendanceRepository.saveRecord(undo.previousRecord)
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------

    private suspend fun persist(record: AttendanceRecord, previous: AttendanceRecord?, message: String) {
        attendanceRepository.saveRecord(record)
        pendingUndo.value = PendingUndo(
            semesterId = record.semesterId,
            date = record.date,
            previousRecord = previous,
            message = message,
        )
        // Keep the undo prompt visible for a few seconds, then fade it away. A new mark
        // restarts the countdown; tapping Undo cancels it immediately.
        scheduleUndoDismiss()
    }

    private fun scheduleUndoDismiss() {
        undoDismissJob?.cancel()
        undoDismissJob = viewModelScope.launch {
            delay(undoTimeoutMillis)
            pendingUndo.value = null
        }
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

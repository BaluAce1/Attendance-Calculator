package com.attbot.ui.holidays

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import com.attbot.domain.repository.AttendanceRepository
import com.attbot.domain.repository.HolidayRepository
import com.attbot.domain.repository.SemesterRepository
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.time.TimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel for holiday management.
 *
 * - Observes the selected state from settings and streams that state's holidays (national +
 *   matching state + custom) through [HolidaysStateFactory].
 * - Changing the state persists it in settings and recomputes the active semester's cached
 *   summary, because different state holidays change which days are counted.
 * - Toggling / adding / deleting holidays goes through [HolidayRepository], whose mutations
 *   recompute the cached summary inside the same transaction. Only user-created (CUSTOM/USER)
 *   holidays can be deleted; bundled rows remain toggleable.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HolidaysViewModel @Inject constructor(
    private val holidayRepository: HolidayRepository,
    private val settingsRepository: SettingsRepository,
    private val semesterRepository: SemesterRepository,
    private val attendanceRepository: AttendanceRepository,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private val _addDialog = MutableStateFlow<AddHolidayUiState?>(null)
    val addDialog: StateFlow<AddHolidayUiState?> = _addDialog.asStateFlow()

    val uiState: StateFlow<HolidaysUiState?> = settingsRepository.settings
        .flatMapLatest { settings ->
            holidayRepository.observeHolidays(settings.selectedStateCode).map { holidays ->
                HolidaysStateFactory.build(
                    holidays = holidays,
                    selectedStateCode = settings.selectedStateCode,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun selectState(code: String?) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(selectedStateCode = code) }
            semesterRepository.getActiveSemester()?.let { attendanceRepository.recomputeSummary(it.id) }
        }
    }

    fun toggleHoliday(id: String, enabled: Boolean) {
        viewModelScope.launch {
            holidayRepository.setHolidayEnabled(id, enabled)
        }
    }

    fun deleteHoliday(id: String) {
        viewModelScope.launch {
            val holiday = holidayRepository.getHoliday(id) ?: return@launch
            if (holiday.source == HolidaySource.USER) {
                holidayRepository.deleteHoliday(id)
            }
        }
    }

    fun openAddHoliday() {
        viewModelScope.launch {
            val settings = settingsRepository.getSettings()
            _addDialog.value = HolidaysStateFactory.addDialog(settings.selectedStateCode)
        }
    }

    fun dismissAddHoliday() {
        _addDialog.value = null
    }

    fun updateAddName(text: String) {
        _addDialog.update { it?.copy(nameText = text, errors = emptyList()) }
    }

    fun updateAddDate(text: String) {
        _addDialog.update { it?.copy(dateText = text, errors = emptyList()) }
    }

    fun saveAddHoliday() {
        val dialog = _addDialog.value ?: return
        viewModelScope.launch {
            val name = dialog.nameText.trim()
            val errors = ArrayList<String>()
            if (name.isEmpty()) errors += "Give the holiday a name."
            val date = parseDate(dialog.dateText)
            if (date == null) errors += "Enter the date as YYYY-MM-DD, like 2026-08-15."
            if (errors.isNotEmpty() || date == null) {
                _addDialog.update { it?.copy(errors = errors) }
                return@launch
            }
            val settings = settingsRepository.getSettings()
            val now = timeProvider.now()
            val holiday = Holiday(
                id = "custom-${date.toEpochDay()}-${now.toEpochMilli()}",
                date = date,
                name = name,
                type = HolidayType.CUSTOM,
                stateCode = settings.selectedStateCode,
                year = date.year,
                enabled = true,
                source = HolidaySource.USER,
            )
            holidayRepository.upsertHoliday(holiday)
            _addDialog.value = null
        }
    }

    private fun parseDate(text: String): LocalDate? = try {
        LocalDate.parse(text.trim())
    } catch (_: DateTimeParseException) {
        null
    }
}

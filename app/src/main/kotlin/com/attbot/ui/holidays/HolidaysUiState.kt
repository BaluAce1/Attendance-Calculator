package com.attbot.ui.holidays

import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import com.attbot.ui.onboarding.IndianStates
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One holiday row in the management list, fully formatted for rendering and accessibility. */
data class HolidayRowUi(
    val id: String,
    val name: String,
    val dateLabel: String,
    /** "National holiday", "State holiday · Karnataka", "Custom holiday · All India", ... */
    val scopeLabel: String,
    val enabled: Boolean,
    /** True only for user-created holidays; bundled rows can only be toggled, never deleted. */
    val canDelete: Boolean,
    val toggleDescription: String,
    val deleteDescription: String,
    val rowTestTag: String = "holiday-row-$id",
    val toggleTestTag: String = "holiday-toggle-$id",
    val deleteTestTag: String = "holiday-delete-$id",
)

/** Holidays grouped under their calendar year for a scannable list. */
data class HolidayYearGroupUi(
    val year: Int,
    val label: String,
    val rows: List<HolidayRowUi>,
)

/** Immutable state rendered by [HolidaysScreen]. */
data class HolidaysUiState(
    val selectedStateCode: String?,
    val selectedStateName: String,
    /** "19 holidays · 18 on" for the current state filter. */
    val summaryLine: String,
    val groups: List<HolidayYearGroupUi>,
    /** Non-null when no holidays apply to the selected state. */
    val emptyMessage: String?,
)

/** Immutable state of the "Add custom holiday" dialog. */
data class AddHolidayUiState(
    val nameText: String = "",
    val dateText: String = "",
    /** "Applies to All India (no state)" / "Applies to Karnataka". */
    val scopeLine: String,
    val nameLabel: String = "Holiday name",
    val dateLabel: String = "Date",
    val namePlaceholder: String = "e.g. College fest",
    val dateHelper: String = "YYYY-MM-DD",
    val datePlaceholder: String = "2026-08-15",
    val errors: List<String> = emptyList(),
)

/**
 * Pure mapping from domain holidays + selected state to [HolidaysUiState] / dialog state.
 * Keeps list formatting, grouping, ordering and accessibility copy testable off-device.
 */
object HolidaysStateFactory {

    private val dateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())

    fun build(
        holidays: List<Holiday>,
        selectedStateCode: String?,
    ): HolidaysUiState {
        val rows = holidays.map { it.toRow() }
        val groups = holidays
            .groupBy { it.date.year }
            .toSortedMap()
            .map { (year, yearHolidays) ->
                HolidayYearGroupUi(
                    year = year,
                    label = year.toString(),
                    rows = yearHolidays
                        .sortedWith(compareBy<Holiday> { it.date }.thenBy { it.name }.thenBy { it.id })
                        .map { it.toRow() },
                )
            }
        val total = rows.size
        val enabled = rows.count { it.enabled }
        return HolidaysUiState(
            selectedStateCode = selectedStateCode,
            selectedStateName = IndianStates.nameFor(selectedStateCode),
            summaryLine = "$total ${plural(total, "holiday")} · $enabled on",
            groups = groups,
            emptyMessage = if (rows.isEmpty()) {
                "No holidays apply to ${IndianStates.nameFor(selectedStateCode)} yet."
            } else {
                null
            },
        )
    }

    fun addDialog(selectedStateCode: String?): AddHolidayUiState = AddHolidayUiState(
        scopeLine = scopeLine(selectedStateCode),
    )

    private fun scopeLine(stateCode: String?): String = if (stateCode == null) {
        "Applies to ${IndianStates.allIndiaLabel}"
    } else {
        "Applies to ${IndianStates.nameFor(stateCode)}"
    }

    private fun Holiday.toRow(): HolidayRowUi {
        val dateLabel = date.format(dateFormatter)
        val scope = when (type) {
            HolidayType.NATIONAL -> "National holiday"
            HolidayType.STATE -> "State holiday · ${IndianStates.nameFor(stateCode)}"
            HolidayType.CUSTOM -> if (stateCode == null) {
                "Custom holiday · All India"
            } else {
                "Custom holiday · ${IndianStates.nameFor(stateCode)}"
            }
        }
        return HolidayRowUi(
            id = id,
            name = name,
            dateLabel = dateLabel,
            scopeLabel = scope,
            enabled = enabled,
            canDelete = source == HolidaySource.USER,
            toggleDescription = if (enabled) {
                "Turn off $name on $dateLabel"
            } else {
                "Turn on $name on $dateLabel"
            },
            deleteDescription = "Delete $name",
        )
    }

    private fun plural(count: Int, singular: String): String = if (count == 1) singular else "${singular}s"
}

package com.attbot.ui.home

/**
 * State of the "Edit today" marking overlay.
 *
 * [selectedPeriods] holds the 1-based period numbers marked present. When the overlay opens for
 * an unmarked day every period starts selected (all present by default); for an existing record
 * the saved selection is shown. Saving with 0 selected persists an ABSENT record, saving all
 * selected persists a full PRESENT record and anything in between a partial PRESENT record.
 */
data class EditTodayUiState(
    val isPeriodWise: Boolean,
    val totalPeriods: Int,
    val selectedPeriods: Set<Int>,
    val dateLabel: String,
    val isExisting: Boolean,
) {
    val selectedCount: Int get() = selectedPeriods.size

    val summaryText: String
        get() = when {
            !isPeriodWise && selectedCount == 0 -> "Absent for the day"
            !isPeriodWise -> "Present for the day"
            selectedCount == 0 -> "0 of $totalPeriods periods attended — will save as absent"
            selectedCount == totalPeriods -> "All $totalPeriods periods attended"
            else -> "$selectedCount of $totalPeriods periods attended"
        }

    val hintText: String
        get() = if (isPeriodWise) {
            "Tap a period to unselect it if you missed that class."
        } else {
            "Tap Present to unselect it if you were absent that day."
        }

    fun chipLabel(period: Int): String = if (isPeriodWise) "Period $period" else "Present"

    fun isSelected(period: Int): Boolean = period in selectedPeriods
}

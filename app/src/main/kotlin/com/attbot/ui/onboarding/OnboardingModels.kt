package com.attbot.ui.onboarding

import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Locale

/** A named Indian state / union territory for the holiday filter (ISO 3166-2:IN code). */
data class IndianState(val name: String, val code: String)

/** All 28 states + 8 union territories. "All India (no state)" maps to `null`. */
object IndianStates {
    val allIndiaLabel: String = "All India (no state)"

    val list: List<IndianState> = listOf(
        IndianState("Andaman & Nicobar", "AN"),
        IndianState("Andhra Pradesh", "AP"),
        IndianState("Arunachal Pradesh", "AR"),
        IndianState("Assam", "AS"),
        IndianState("Bihar", "BR"),
        IndianState("Chandigarh", "CH"),
        IndianState("Chhattisgarh", "CG"),
        IndianState("Dadra & Nagar Haveli and Daman & Diu", "DH"),
        IndianState("Delhi", "DL"),
        IndianState("Goa", "GA"),
        IndianState("Gujarat", "GJ"),
        IndianState("Haryana", "HR"),
        IndianState("Himachal Pradesh", "HP"),
        IndianState("Jammu & Kashmir", "JK"),
        IndianState("Jharkhand", "JH"),
        IndianState("Karnataka", "KA"),
        IndianState("Kerala", "KL"),
        IndianState("Ladakh", "LA"),
        IndianState("Lakshadweep", "LD"),
        IndianState("Madhya Pradesh", "MP"),
        IndianState("Maharashtra", "MH"),
        IndianState("Manipur", "MN"),
        IndianState("Meghalaya", "ML"),
        IndianState("Mizoram", "MZ"),
        IndianState("Nagaland", "NL"),
        IndianState("Odisha", "OD"),
        IndianState("Puducherry", "PY"),
        IndianState("Punjab", "PB"),
        IndianState("Rajasthan", "RJ"),
        IndianState("Sikkim", "SK"),
        IndianState("Tamil Nadu", "TN"),
        IndianState("Telangana", "TG"),
        IndianState("Tripura", "TR"),
        IndianState("Uttar Pradesh", "UP"),
        IndianState("Uttarakhand", "UK"),
        IndianState("West Bengal", "WB"),
    ).sortedBy { it.name }

    fun nameFor(code: String?): String = list.firstOrNull { it.code == code }?.name ?: allIndiaLabel

    /** Display order for the working-day selector: Monday first, Sunday last. */
    val weekOrder: List<DayOfWeek> = listOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
        DayOfWeek.SUNDAY,
    )

    fun shortDayName(day: DayOfWeek): String = day.name.take(3).lowercase(Locale.US)
        .replaceFirstChar { it.uppercase(Locale.US) }
}

/** Immutable onboarding form state. All text inputs stay as raw strings until validation. */
data class OnboardingUiState(
    val semesterName: String = DEFAULT_NAME,
    val trackingMode: TrackingMode = TrackingMode.PERIOD_WISE,
    val periodsPerDay: Int = DEFAULT_PERIODS_PER_DAY,
    val usesWeeklyTimetable: Boolean = false,
    /** Explicit periods per weekday; only used when [usesWeeklyTimetable] is on. */
    val timetable: Map<DayOfWeek, Int> = emptyMap(),
    val openingAttendedText: String = "0",
    val openingConductedText: String = "0",
    val targetText: String = "75",
    val startDateText: String,
    val endDateText: String,
    val workingDays: Set<DayOfWeek> = DEFAULT_WORKING_DAYS,
    val stateCode: String? = null,
    val isSaving: Boolean = false,
    val errors: List<String> = emptyList(),
    val errorMessage: String? = null,
) {
    val isPeriodWise: Boolean get() = trackingMode == TrackingMode.PERIOD_WISE
    val isWeeklyTimetableActive: Boolean get() = isPeriodWise && usesWeeklyTimetable
    val stateName: String get() = IndianStates.nameFor(stateCode)

    fun periodsForDay(day: DayOfWeek): Int =
        if (isPeriodWise) (timetable[day] ?: periodsPerDay) else 1

    companion object {
        const val DEFAULT_NAME = "Semester 1"
        const val DEFAULT_PERIODS_PER_DAY = 6
        const val MAX_PERIODS_PER_DAY = 16
        const val DEFAULT_SEMESTER_DAYS = 120L

        val DEFAULT_WORKING_DAYS: Set<DayOfWeek> = setOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
            DayOfWeek.SATURDAY,
        )

        fun initial(today: LocalDate): OnboardingUiState = OnboardingUiState(
            startDateText = today.toString(),
            endDateText = today.plusDays(DEFAULT_SEMESTER_DAYS).toString(),
        )
    }
}

/** A validated, ready-to-persist semester + timetable from onboarding. */
data class OnboardingDraft(
    val semester: Semester,
    val timetable: WeeklyTimetable,
    val stateCode: String?,
)

sealed interface OnboardingValidation {
    data class Valid(val draft: OnboardingDraft) : OnboardingValidation
    data class Invalid(val errors: List<String>) : OnboardingValidation
}

/**
 * Pure validation + conversion from the onboarding form to a domain [Semester] + [WeeklyTimetable].
 *
 * Conversions made here (unit-tested):
 * - DAY_WISE always stores `periodsPerDayDefault = 1`, no timetable, and the opening counts as
 *   days.
 * - PERIOD_WISE stores the fixed periods/day when the weekly timetable is off; when it is on,
 *   only working weekdays with a positive count are persisted (0 is persisted explicitly as
 *   "no class that weekday"; missing weekdays fall back to the fixed default).
 */
object OnboardingValidator {

    fun validate(state: OnboardingUiState, now: Instant): OnboardingValidation {
        val errors = ArrayList<String>()

        val name = state.semesterName.trim()
        if (name.isEmpty()) errors += "Give your semester a name."

        val start = parseDate(state.startDateText)
        val end = parseDate(state.endDateText)
        if (start == null) errors += "Start date must look like 2026-01-05."
        if (end == null) errors += "End date must look like 2026-05-05."
        if (start != null && end != null && end.isBefore(start)) {
            errors += "End date can't be before the start date."
        }

        val target = state.targetText.trim().toDoubleOrNull()
        if (target == null || !target.isFinite() || target < 0.0 || target > 100.0) {
            errors += "Target must be a number between 0 and 100."
        }

        val attended = state.openingAttendedText.trim().toIntOrNull()
        val conducted = state.openingConductedText.trim().toIntOrNull()
        if (attended == null || attended < 0) errors += "Attended must be 0 or more."
        if (conducted == null || conducted < 0) errors += "Conducted must be 0 or more."
        if (attended != null && conducted != null && attended >= 0 && conducted >= 0 && attended > conducted) {
            errors += "Attended can't be more than conducted."
        }

        if (state.workingDays.isEmpty()) errors += "Pick at least one working day."

        val periodWise = state.trackingMode == TrackingMode.PERIOD_WISE
        val periodsPerDay = if (periodWise) state.periodsPerDay else 1
        if (periodWise && (periodsPerDay !in 1..OnboardingUiState.MAX_PERIODS_PER_DAY)) {
            errors += "Periods per day must be between 1 and ${OnboardingUiState.MAX_PERIODS_PER_DAY}."
        }
        val timetableMap = if (state.isWeeklyTimetableActive) {
            state.workingDays.associateWith { day ->
                state.timetable[day] ?: periodsPerDay
            }.filterValues { periods ->
                if (periods !in 0..OnboardingUiState.MAX_PERIODS_PER_DAY) {
                    errors += "Periods on a weekday must be between 0 and ${OnboardingUiState.MAX_PERIODS_PER_DAY}."
                }
                true
            }
        } else {
            emptyMap()
        }

        if (errors.isNotEmpty()) return OnboardingValidation.Invalid(errors)

        val semester = Semester(
            id = 0L,
            name = name,
            startDate = start!!,
            endDate = end!!,
            isActive = true,
            trackingMode = state.trackingMode,
            periodsPerDayDefault = periodsPerDay,
            usesWeeklyTimetable = state.isWeeklyTimetableActive,
            targetPercentage = target!!,
            workingDays = state.workingDays,
            createdAt = now,
            openingAttendedPeriods = attended!!,
            openingConductedPeriods = conducted!!,
        )
        return OnboardingValidation.Valid(
            OnboardingDraft(
                semester = semester,
                timetable = WeeklyTimetable(semesterId = 0L, periodsByDay = timetableMap),
                stateCode = state.stateCode,
            ),
        )
    }

    private fun parseDate(text: String): LocalDate? = try {
        LocalDate.parse(text.trim())
    } catch (_: DateTimeParseException) {
        null
    }
}

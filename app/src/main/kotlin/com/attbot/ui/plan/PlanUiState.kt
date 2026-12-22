package com.attbot.ui.plan

import com.attbot.core.common.PercentFormatter
import com.attbot.domain.calculator.AttendanceCalculator
import com.attbot.domain.calculator.AttendanceEngine
import com.attbot.domain.model.AttendanceLevel
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.AttendanceSummary
import com.attbot.domain.model.DayKind
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Whether the projected finish clears the semester target (or there is nothing planned yet). */
enum class PlanOutcomeTone {
    MET,
    MISSED,
    NEUTRAL,
}

/** Direction of the simulated change, used only to colour the signed delta. */
enum class PlanDeltaTone {
    GAIN,
    LOSS,
    NEUTRAL,
}

/** A hypothetical mark on a future class day. Never written to the database. */
enum class PlanDayMark {
    ATTENDED,
    ABSENT,
}

/** Visual state of one cell in the planning calendar. */
enum class PlanDayTone {
    ATTENDED,
    ABSENT,
    UNPLANNED,
    RECORDED,
    HOLIDAY,
    NO_CLASS,
    NON_WORKING,
    OUTSIDE,
}

/** One date cell in the 4-week planning grid; [date] is null for leading/trailing blanks. */
data class PlanDayUi(
    val date: LocalDate? = null,
    val dayText: String = "",
    val tone: PlanDayTone? = null,
    val isInteractive: Boolean = false,
    val isToday: Boolean = false,
    val periods: Int = 0,
    val contentDescription: String = "",
    val testTag: String = "",
)

/** The whole planning calendar plus its range and reset affordance. */
data class PlanCalendarUi(
    val title: String,
    val windowLabel: String,
    val weekdayLabels: List<String>,
    val days: List<PlanDayUi>,
    val canReset: Boolean,
)

/** Compact current-standing hero: the real attendance, not a projection. */
data class PlanHeroUi(
    val eyebrow: String,
    val percent: Double,
    val targetPercent: Double,
    val percentText: String,
    val statusLabel: String,
    val level: AttendanceLevel,
    val hasData: Boolean,
    val attendedLine: String,
    val detail: String,
)

/** Result of the hypothetical plan: current standing plus only the marked class days. */
data class PlanResultUi(
    val title: String,
    val hasPlan: Boolean,
    val currentPercentText: String,
    val projectedPercentText: String,
    val deltaText: String?,
    val deltaTone: PlanDeltaTone,
    val countsText: String,
    val projectedCountsText: String,
    val outcomeText: String,
    val outcomeTone: PlanOutcomeTone,
    val detail: String,
)

/**
 * Immutable, fully formatted state rendered by [PlanScreen]. Every number comes from the real
 * [AttendanceEngine] / [AttendanceCalculator] through [PlanStateFactory]; composables only lay out
 * and style. The plan marks themselves are hypothetical and never reach a repository.
 */
data class PlanUiState(
    val semesterName: String,
    val headerSubtitle: String,
    val targetText: String,
    val targetChipText: String,
    val hero: PlanHeroUi,
    val calendar: PlanCalendarUi,
    val result: PlanResultUi,
)

/** One quick-pick target chip in the edit-target dialog. */
data class TargetPresetUi(
    val valueText: String,
    val label: String,
    val selected: Boolean,
)

/** Immutable state of the "Edit target" dialog. */
data class TargetEditUiState(
    val semesterName: String,
    val subtitle: String,
    val targetText: String,
    val helperText: String,
    val presets: List<TargetPresetUi>,
    val errors: List<String> = emptyList(),
)

/** Result of parsing the target text field: exactly one of [value] / [error] is non-null. */
data class TargetParseResult(
    val value: Double?,
    val error: String?,
)

/**
 * Pure mapping from domain inputs + hypothetical plan marks to [PlanUiState].
 *
 * The planner deliberately ignores the semester end date for its horizon: students plan a short
 * burst, not a whole term. It shows a rolling [PLAN_WINDOW_DAYS]-day calendar starting today. Only
 * unmarked conducted class days inside that window are interactive; holidays, non-working days,
 * no-class days, outside-semester dates and already-recorded days are read-only.
 *
 * The result adds ONLY the explicitly planned days to the real totals. A day marked attended adds
 * its scheduled periods to both attended and conducted; a day marked absent adds only to conducted.
 * Unmarked days in the window are ignored, so the projected percentage is the standing after the
 * plan, not a semester-end prediction.
 */
object PlanStateFactory {

    /** Rolling planning horizon. Short enough to feel actionable, long enough to cover a month. */
    const val PLAN_WINDOW_DAYS = 28

    /** Quick-pick target percentages offered in the dialog. */
    private val TARGET_PRESETS = listOf(60.0, 65.0, 70.0, 75.0, 80.0, 85.0, 90.0)

    fun build(
        semester: Semester,
        timetable: WeeklyTimetable?,
        records: List<AttendanceRecord>,
        enabledHolidayDates: Set<LocalDate>,
        today: LocalDate,
        now: Instant,
        planMarks: Map<LocalDate, PlanDayMark> = emptyMap(),
    ): PlanUiState {
        val summary = AttendanceEngine.computeSummary(
            semester = semester,
            timetable = timetable,
            records = records,
            enabledHolidayDates = enabledHolidayDates,
            today = today,
            lastComputed = now,
        )
        return PlanStateBuilder(
            summary = summary,
            semester = semester,
            timetable = timetable,
            records = records,
            enabledHolidayDates = enabledHolidayDates,
            today = today,
            planMarks = planMarks,
        ).build()
    }

    // ---------------------------------------------------------------------------------------
    // Target editing
    // ---------------------------------------------------------------------------------------

    fun targetDialog(
        semester: Semester,
        targetText: String,
        errors: List<String> = emptyList(),
    ): TargetEditUiState = TargetEditUiState(
        semesterName = semester.name,
        subtitle = "For ${semester.name} · currently ${PercentFormatter.formatTrimmed(semester.targetPercentage)}%",
        targetText = targetText,
        helperText = "Enter 0 to 100. Decimals like 77.5 are fine.",
        presets = presetsFor(targetText),
        errors = errors,
    )

    /** Updates the typed text, clears stale errors and refreshes which preset (if any) is selected. */
    fun targetDialogAfterInput(state: TargetEditUiState, targetText: String): TargetEditUiState =
        state.copy(
            targetText = targetText,
            presets = presetsFor(targetText),
            errors = emptyList(),
        )

    /**
     * Parses the target field. Accepts plain finite numbers in `0..100` (decimals allowed) and
     * rounds to two decimals; anything else returns a user-facing error and a null value.
     */
    fun parseTargetInput(raw: String): TargetParseResult {
        val text = raw.trim()
        if (text.isEmpty()) {
            return TargetParseResult(value = null, error = "Enter a target percentage.")
        }
        val parsed = text.toDoubleOrNull()
        if (parsed == null || !parsed.isFinite()) {
            return TargetParseResult(value = null, error = "Use a number like 75 or 77.5.")
        }
        if (parsed < 0.0 || parsed > 100.0) {
            return TargetParseResult(value = null, error = "Target must be between 0 and 100.")
        }
        return TargetParseResult(value = AttendanceCalculator.roundPercent(parsed), error = null)
    }

    private fun presetsFor(targetText: String): List<TargetPresetUi> {
        val parsed = parseTargetInput(targetText).value
        return TARGET_PRESETS.map { value ->
            TargetPresetUi(
                valueText = PercentFormatter.formatTrimmed(value),
                label = "${PercentFormatter.formatTrimmed(value)}%",
                selected = parsed != null && parsed == value,
            )
        }
    }
}

private val WEEKDAY_LABELS = listOf("M", "T", "W", "T", "F", "S", "S")
private val windowFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private val dayLabelFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())

private class PlanStateBuilder(
    private val summary: AttendanceSummary,
    private val semester: Semester,
    private val timetable: WeeklyTimetable?,
    private val records: List<AttendanceRecord>,
    private val enabledHolidayDates: Set<LocalDate>,
    private val today: LocalDate,
    private val planMarks: Map<LocalDate, PlanDayMark>,
) {
    private val dayWise = summary.trackingMode == TrackingMode.DAY_WISE
    private val unit = if (dayWise) "day" else "period"
    private val units = if (dayWise) "days" else "periods"
    private val targetText = "${PercentFormatter.formatTrimmed(summary.targetPercent)}%"
    private val currentPercentText =
        "${PercentFormatter.formatPercent(summary.roundedAttendancePercent)}%"

    private val windowStart = today
    private val windowEnd = today.plusDays(PlanStateFactory.PLAN_WINDOW_DAYS - 1L)
    private val days: List<PlanDayUi> = buildDays()
    private val plannedDays: List<PlanDayUi> = days.filter {
        it.date != null && it.isInteractive && planMarks[it.date] != null
    }

    fun build(): PlanUiState = PlanUiState(
        semesterName = semester.name,
        headerSubtitle = "${semester.name} · 4-week planner",
        targetText = targetText,
        targetChipText = "Target $targetText",
        hero = heroUi(),
        calendar = PlanCalendarUi(
            title = "Your 4-week plan",
            windowLabel = "Next 4 weeks · " +
                "${windowStart.format(windowFormatter)} – ${windowEnd.format(windowFormatter)}",
            weekdayLabels = WEEKDAY_LABELS,
            days = days,
            canReset = plannedDays.isNotEmpty(),
        ),
        result = resultUi(),
    )

    private fun buildDays(): List<PlanDayUi> {
        val leading = windowStart.dayOfWeek.value - 1
        val total = leading + PlanStateFactory.PLAN_WINDOW_DAYS
        val trailing = (7 - total % 7) % 7
        val cells = ArrayList<PlanDayUi>(total + trailing)
        repeat(leading) { cells += PlanDayUi() }

        val recordsByDate = records.associateBy { it.date }
        for (offset in 0 until PlanStateFactory.PLAN_WINDOW_DAYS) {
            val date = windowStart.plusDays(offset.toLong())
            val resolution = AttendanceEngine.resolveDay(
                semester = semester,
                timetable = timetable,
                date = date,
                isHoliday = date in enabledHolidayDates,
                record = recordsByDate[date],
            )
            val isInteractive = resolution.kind == DayKind.CONDUCTED &&
                resolution.effectiveStatus == AttendanceStatus.UNMARKED &&
                resolution.scheduledPeriods > 0
            val mark = if (isInteractive) planMarks[date] else null
            val tone = when {
                mark == PlanDayMark.ATTENDED -> PlanDayTone.ATTENDED
                mark == PlanDayMark.ABSENT -> PlanDayTone.ABSENT
                isInteractive -> PlanDayTone.UNPLANNED
                resolution.kind == DayKind.HOLIDAY -> PlanDayTone.HOLIDAY
                resolution.kind == DayKind.NO_CLASS -> PlanDayTone.NO_CLASS
                resolution.kind == DayKind.NON_WORKING_DAY -> PlanDayTone.NON_WORKING
                resolution.kind == DayKind.OUTSIDE_SEMESTER -> PlanDayTone.OUTSIDE
                else -> PlanDayTone.RECORDED
            }
            val status = when (tone) {
                PlanDayTone.ATTENDED -> "planned attended"
                PlanDayTone.ABSENT -> "planned absent"
                PlanDayTone.UNPLANNED -> "not planned"
                PlanDayTone.RECORDED -> "already recorded"
                PlanDayTone.HOLIDAY -> "holiday"
                PlanDayTone.NO_CLASS -> "no class"
                PlanDayTone.NON_WORKING -> "non-working day"
                PlanDayTone.OUTSIDE -> "outside the semester"
            }
            val action = if (isInteractive) {
                ". Tap to mark attended, long press to mark absent."
            } else {
                ". Not editable in plan."
            }
            cells += PlanDayUi(
                date = date,
                dayText = date.dayOfMonth.toString(),
                tone = tone,
                isInteractive = isInteractive,
                isToday = date == today,
                periods = resolution.scheduledPeriods,
                contentDescription = "${date.format(dayLabelFormatter)}: $status$action",
                testTag = "plan-day-$date",
            )
        }
        repeat(trailing) { cells += PlanDayUi() }
        return cells
    }

    private fun heroUi(): PlanHeroUi = PlanHeroUi(
        eyebrow = "Right now",
        percent = summary.roundedAttendancePercent,
        targetPercent = summary.targetPercent,
        percentText = currentPercentText,
        statusLabel = if (!summary.hasConductedPeriods) {
            "No classes yet"
        } else {
            when (summary.status) {
                AttendanceLevel.GREEN -> "Safe"
                AttendanceLevel.AMBER -> "At risk"
                AttendanceLevel.RED -> "Below target"
            }
        },
        level = summary.status,
        hasData = summary.hasConductedPeriods,
        attendedLine = "${summary.attendedPeriods} / ${summary.conductedPeriods} $units attended",
        detail = if (!summary.hasConductedPeriods) {
            "Mark your first class to start planning."
        } else {
            "This is your real attendance. The calendar below is only a simulation."
        },
    )

    private fun resultUi(): PlanResultUi {
        val plannedAttendedDays = plannedDays.count { planMarks[it.date] == PlanDayMark.ATTENDED }
        val plannedAbsentDays = plannedDays.count { planMarks[it.date] == PlanDayMark.ABSENT }
        val plannedPeriods = plannedDays.sumOf { it.periods }
        val plannedAbsentPeriods = plannedDays
            .filter { planMarks[it.date] == PlanDayMark.ABSENT }
            .sumOf { it.periods }
        val hasPlan = plannedDays.isNotEmpty()

        val projection = AttendanceCalculator.projectRemaining(
            attended = summary.attendedPeriods,
            conducted = summary.conductedPeriods,
            remainingPeriods = plannedPeriods,
            missedPeriods = plannedAbsentPeriods,
        )
        val meetsTarget = AttendanceCalculator.requiredPeriodsToReachTarget(
            attended = projection.attendedAfter,
            conducted = projection.conductedAfter,
            targetPercent = summary.targetPercent,
        ).targetMet
        val projectedPercentText =
            "${PercentFormatter.formatPercent(projection.projectedPercentRounded)}%"
        val outcomeTone = when {
            !hasPlan -> PlanOutcomeTone.NEUTRAL
            meetsTarget -> PlanOutcomeTone.MET
            else -> PlanOutcomeTone.MISSED
        }
        val outcomeText = when {
            !hasPlan -> "No plan yet"
            meetsTarget -> "Meets the $targetText target"
            else -> {
                val shortfall = AttendanceCalculator.roundPercent(
                    summary.targetPercent - projection.projectedPercentRounded,
                )
                if (shortfall > 0.0) {
                    "${PercentFormatter.formatTrimmed(shortfall)}% short of the $targetText target"
                } else {
                    "Just under the $targetText target"
                }
            }
        }
        val deltaTone = when {
            !hasPlan || projection.deltaPercent == 0.0 -> PlanDeltaTone.NEUTRAL
            projection.deltaPercent > 0.0 -> PlanDeltaTone.GAIN
            else -> PlanDeltaTone.LOSS
        }
        return PlanResultUi(
            title = if (hasPlan) "After your plan" else "No plan yet",
            hasPlan = hasPlan,
            currentPercentText = currentPercentText,
            projectedPercentText = projectedPercentText,
            deltaText = if (hasPlan) {
                "${PercentFormatter.formatSignedDelta(projection.deltaPercent)}%"
            } else {
                null
            },
            deltaTone = deltaTone,
            countsText = if (hasPlan) {
                val plannedDaysText = "$plannedAttendedDays ${plural(plannedAttendedDays, "day")} attended · " +
                    "$plannedAbsentDays ${plural(plannedAbsentDays, "day")} absent"
                if (dayWise) {
                    "$plannedDaysText · ${plannedDays.size} ${plural(plannedDays.size, "day")} planned"
                } else {
                    "$plannedDaysText · $plannedPeriods ${plural(plannedPeriods, "period")} over " +
                        "${plannedDays.size} ${plural(plannedDays.size, "day")}"
                }
            } else {
                "Tap a class day above to add it to your plan."
            },
            projectedCountsText = if (hasPlan) {
                "Projected totals: ${projection.attendedAfter} / ${projection.conductedAfter} " +
                    "$units attended"
            } else {
                "Current totals: ${summary.attendedPeriods} / ${summary.conductedPeriods} $units attended"
            },
            outcomeText = outcomeText,
            outcomeTone = outcomeTone,
            detail = "Simulation only — your attendance data is unchanged.",
        )
    }

    private fun plural(count: Int, singular: String): String =
        if (count == 1) singular else "${singular}s"
}

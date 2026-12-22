package com.attbot.widget

import com.attbot.core.common.PercentFormatter
import com.attbot.domain.calculator.AttendanceEngine
import com.attbot.domain.model.AttendanceLevel
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.DayKind
import com.attbot.domain.model.Semester
import com.attbot.domain.model.WeeklyTimetable
import java.time.Instant
import java.time.LocalDate

/** What the widget shows on its right-hand side for today. */
enum class WidgetTodayState {
    /** Conducted, still unmarked: show the two big Present/Absent stickers. */
    QUICK_ACTIONS,

    /** Today is marked present: lock the widget and stamp the chosen mark. */
    LOCKED_PRESENT,

    /** Today is marked absent: lock the widget and stamp the chosen mark. */
    LOCKED_ABSENT,

    /** Weekend, holiday, no-class override, outside semester or no active semester. */
    NONE,
}

/** Colour intent of the post-mark percentage delta. */
enum class WidgetDeltaTone {
    GAIN,
    LOSS,
    NEUTRAL,
}

/**
 * Immutable, fully formatted state rendered by the Glance home-screen widget. Every string and
 * number is computed by [WidgetStateFactory] from the real domain engine; the widget composable
 * only lays out and styles.
 */
data class WidgetUiState(
    val hasSemester: Boolean,
    val hasData: Boolean,
    /** 0f..1f sweep for the small ring gauge, based on the rounded percentage shown inside it. */
    val gaugeFraction: Float,
    /** 0f..1f position of the target-percentage pin on the ring. */
    val targetFraction: Float,
    /** Trimmed percentage shown inside the gauge, e.g. `"75%"` or `"75.25%"`. */
    val percentText: String,
    /** Spoken label for the gauge, e.g. `"Attendance 75.00%"`. */
    val gaugeDescription: String,
    val level: AttendanceLevel,
    /** Subtle attended/conducted counts under the gauge, e.g. `"30/40"`. */
    val countsText: String,
    val todayState: WidgetTodayState,
    /** Signed move from the old percentage to the new one, shown after marking. */
    val deltaText: String?,
    val deltaTone: WidgetDeltaTone?,
    val actionSemesterId: Long?,
    val actionDateEpochDay: Long?,
    val emptyMessage: String?,
)

/**
 * Pure mapping from domain inputs to [WidgetUiState]. Mirrors the Home screen rules for "today":
 * Present/Absent stickers only on a conducted, still-unmarked day; once marked, the mark locks and
 * the widget shows the percentage delta from before that mark.
 */
object WidgetStateFactory {

    fun build(
        semester: Semester?,
        timetable: WeeklyTimetable?,
        records: List<AttendanceRecord>,
        enabledHolidayDates: Set<LocalDate>,
        today: LocalDate,
        now: Instant,
    ): WidgetUiState {
        if (semester == null) {
            return WidgetUiState(
                hasSemester = false,
                hasData = false,
                gaugeFraction = 0f,
                targetFraction = 0f,
                percentText = "",
                gaugeDescription = "",
                level = AttendanceLevel.RED,
                countsText = "",
                todayState = WidgetTodayState.NONE,
                deltaText = null,
                deltaTone = null,
                actionSemesterId = null,
                actionDateEpochDay = null,
                emptyMessage = "Open AttBot to set up your semester.",
            )
        }

        val summary = AttendanceEngine.computeSummary(
            semester = semester,
            timetable = timetable,
            records = records,
            enabledHolidayDates = enabledHolidayDates,
            today = today,
            lastComputed = now,
        )
        val todayRecord = records.firstOrNull { it.date == today }
        val resolution = AttendanceEngine.resolveDay(
            semester = semester,
            timetable = timetable,
            date = today,
            isHoliday = today in enabledHolidayDates,
            record = todayRecord,
        )
        val hasData = summary.hasConductedPeriods
        val roundedPercent = summary.roundedAttendancePercent
        val showQuickActions = resolution.kind == DayKind.CONDUCTED &&
            resolution.scheduledPeriods > 0 &&
            resolution.effectiveStatus == AttendanceStatus.UNMARKED
        val countedToday = resolution.kind == DayKind.CONDUCTED &&
            resolution.isRecordCounted &&
            (resolution.effectiveStatus == AttendanceStatus.PRESENT ||
                resolution.effectiveStatus == AttendanceStatus.ABSENT)
        val todayState = when {
            showQuickActions -> WidgetTodayState.QUICK_ACTIONS
            countedToday && resolution.effectiveStatus == AttendanceStatus.PRESENT ->
                WidgetTodayState.LOCKED_PRESENT
            countedToday -> WidgetTodayState.LOCKED_ABSENT
            else -> WidgetTodayState.NONE
        }
        val delta = if (todayState == WidgetTodayState.LOCKED_PRESENT ||
            todayState == WidgetTodayState.LOCKED_ABSENT
        ) {
            deltaAfterMarking(semester, timetable, records, enabledHolidayDates, today, now, roundedPercent)
        } else {
            null
        }

        return WidgetUiState(
            hasSemester = true,
            hasData = hasData,
            gaugeFraction = if (hasData) (roundedPercent / 100.0).coerceIn(0.0, 1.0).toFloat() else 0f,
            targetFraction = (summary.targetPercent / 100.0).coerceIn(0.0, 1.0).toFloat(),
            percentText = "${PercentFormatter.formatTrimmed(roundedPercent)}%",
            gaugeDescription = if (hasData) {
                "Attendance ${PercentFormatter.formatPercent(roundedPercent)}%"
            } else {
                "Attendance: no classes yet"
            },
            level = summary.status,
            countsText = PercentFormatter.formatCounts(summary.attendedPeriods, summary.conductedPeriods),
            todayState = todayState,
            deltaText = delta?.first,
            deltaTone = delta?.second,
            actionSemesterId = if (showQuickActions) semester.id else null,
            actionDateEpochDay = if (showQuickActions) today.toEpochDay() else null,
            emptyMessage = null,
        )
    }

    /**
     * Percentage change caused by today's mark: the summary before today's record (opening totals
     * plus previous marked days) versus the current summary. Rounded to the same two decimals the
     * gauge uses so the text, arrow and tone always agree.
     */
    private fun deltaAfterMarking(
        semester: Semester,
        timetable: WeeklyTimetable?,
        records: List<AttendanceRecord>,
        enabledHolidayDates: Set<LocalDate>,
        today: LocalDate,
        now: Instant,
        newPercent: Double,
    ): Pair<String, WidgetDeltaTone> {
        val oldSummary = AttendanceEngine.computeSummary(
            semester = semester,
            timetable = timetable,
            records = records.filter { it.date != today },
            enabledHolidayDates = enabledHolidayDates,
            today = today,
            lastComputed = now,
        )
        val signed = PercentFormatter.formatSignedDelta(newPercent - oldSummary.roundedAttendancePercent)
        return when {
            signed.startsWith("+") -> "▲ $signed%" to WidgetDeltaTone.GAIN
            signed.startsWith("-") -> "▼ $signed%" to WidgetDeltaTone.LOSS
            else -> "0.00%" to WidgetDeltaTone.NEUTRAL
        }
    }
}

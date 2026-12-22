package com.attbot.ui.home

import com.attbot.core.common.PercentFormatter
import com.attbot.core.designsystem.component.RobotMood
import com.attbot.core.designsystem.component.robotMoodFor
import com.attbot.domain.calculator.AttendanceCalculator
import com.attbot.domain.calculator.AttendanceEngine
import com.attbot.domain.model.AttendanceLevel
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.AttendanceSummary
import com.attbot.domain.model.DayKind
import com.attbot.domain.model.MissLimit
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One small stat tile on Home (label, big value, supporting caption). */
data class StatUi(
    val label: String,
    val value: String,
    val caption: String,
)

/** Colour intent of a what-if percentage delta, resolved from its sign in the pure factory. */
enum class DeltaTone {
    GAIN,
    LOSS,
    NEUTRAL,
}

/** "What if I attend / miss the next session" card content. */
data class WhatIfUi(
    val title: String,
    val attendLabel: String,
    val attendPercentText: String,
    val attendDeltaText: String,
    val attendDeltaTone: DeltaTone,
    val missLabel: String,
    val missPercentText: String,
    val missDeltaText: String,
    val missDeltaTone: DeltaTone,
)

/** Content of the single merged "Today" card (status or question + mark/edit actions). */
data class TodayUi(
    /** Headline: "How was today?" when unmarked, or the marked/not-conducted status line. */
    val headline: String,
    /** Supporting line: "Next up: today · 6 periods" or why nothing is scheduled. */
    val detail: String,
    /** True once a conducted today has a saved PRESENT, ABSENT or ALREADY_INCLUDED record. */
    val marked: Boolean,
    /** True when today is a conducted class day that can be marked or edited. */
    val enabled: Boolean,
    /**
     * True when today is a conducted, still-unmarked day and the onboarding opening balance
     * could contain today's classes, so the quiet "Already included" choice makes sense.
     */
    val canMarkAlreadyIncluded: Boolean = false,
    /** True when today's record is the ALREADY_INCLUDED marker (Clear replaces Edit). */
    val isAlreadyIncluded: Boolean = false,
)

/** Inline "Marked today present · Undo" row inside the Today card. */
data class UndoUi(
    val message: String,
)

/**
 * Immutable, fully formatted state rendered by [HomeScreen]. Every string is computed in
 * [HomeStateFactory] from the real domain engine, so the composables contain zero business
 * logic and can be previewed/screenshot-tested from a plain value.
 */
data class HomeUiState(
    val todayLabel: String,
    val semesterName: String,
    val modeLabel: String,
    val isSamplePreview: Boolean,
    val hasData: Boolean,
    val level: AttendanceLevel,
    val percent: Double,
    val percentText: String,
    val targetPercent: Double,
    val targetText: String,
    val statusLabel: String,
    /** AttBot robot mascot expression for the current percentage band. */
    val robotMood: RobotMood,
    val canMiss: StatUi,
    val needed: StatUi,
    val remaining: StatUi,
    val whatIf: WhatIfUi,
    val previewNoticeTitle: String,
    val previewNoticeBody: String,
    // ---- Phase 2 additions --------------------------------------------------------------
    /** Current % + attended/total shown right under the gauge. */
    val attendedLine: String,
    /** Plain-language "periods/days needed for target" line under the gauge. */
    val neededLine: String,
    val isPeriodWise: Boolean,
    /** True when today is a conducted class day (inside semester, working, not a holiday). */
    val todayConducted: Boolean,
    /** Scheduled periods for today when conducted (1 for day-wise). */
    val todayScheduledPeriods: Int,
    /** Merged "Today" card: marked state / question, next session and whether actions apply. */
    val today: TodayUi,
    val undo: UndoUi?,
)

/**
 * Pure mapping from domain inputs to [HomeUiState]. Kept out of the ViewModel so previews and
 * tests can build a state directly, and out of the composables so UI stays logic-free.
 */
object HomeStateFactory {

    fun build(
        semester: Semester,
        timetable: WeeklyTimetable?,
        records: List<AttendanceRecord>,
        enabledHolidayDates: Set<LocalDate>,
        today: LocalDate,
        now: Instant,
        isSamplePreview: Boolean = false,
        undo: UndoUi? = null,
    ): HomeUiState {
        val summary = AttendanceEngine.computeSummary(
            semester = semester,
            timetable = timetable,
            records = records,
            enabledHolidayDates = enabledHolidayDates,
            today = today,
            lastComputed = now,
        )
        return fromSummary(summary, semester, today, isSamplePreview, undo)
    }

    fun fromSummary(
        summary: AttendanceSummary,
        semester: Semester,
        today: LocalDate,
        isSamplePreview: Boolean = false,
        undo: UndoUi? = null,
    ): HomeUiState = HomeStateBuilder(summary, semester, today, isSamplePreview, undo).build()
}

private class HomeStateBuilder(
    private val summary: AttendanceSummary,
    private val semester: Semester,
    private val today: LocalDate,
    private val isSamplePreview: Boolean,
    private val undo: UndoUi?,
) {
    private val dayWise = summary.trackingMode == TrackingMode.DAY_WISE
    private val unit = if (dayWise) "day" else "period"
    private val units = if (dayWise) "days" else "periods"
    private val targetText = "${PercentFormatter.formatTrimmed(summary.targetPercent)}%"
    private val hasData = summary.hasConductedPeriods
    private val todayMarked = summary.isTodayConducted && (
        summary.todayStatus == AttendanceStatus.PRESENT ||
            summary.todayStatus == AttendanceStatus.ABSENT ||
            summary.todayStatus == AttendanceStatus.ALREADY_INCLUDED
        )
    private val todayAlreadyIncluded = summary.isTodayConducted &&
        summary.todayStatus == AttendanceStatus.ALREADY_INCLUDED

    fun build(): HomeUiState {
        val percentText = "${PercentFormatter.formatPercent(summary.roundedAttendancePercent)}%"
        return HomeUiState(
            todayLabel = today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())),
            semesterName = semester.name,
            modeLabel = modeLabel(),
            isSamplePreview = isSamplePreview,
            hasData = hasData,
            level = summary.status,
            percent = summary.roundedAttendancePercent,
            percentText = percentText,
            targetPercent = summary.targetPercent,
            targetText = targetText,
            statusLabel = statusLabel(),
            robotMood = robotMoodFor(summary.roundedAttendancePercent, hasData),
            canMiss = canMissStat(),
            needed = neededStat(),
            remaining = remainingStat(),
            whatIf = whatIf(),
            previewNoticeTitle = "Sample preview",
            previewNoticeBody = "This preview is computed live from sample class days " +
                "to show how real attendance will look.",
            attendedLine = "${summary.attendedPeriods} / ${summary.conductedPeriods} $units attended",
            neededLine = neededLine(),
            isPeriodWise = !dayWise,
            todayConducted = summary.isTodayConducted,
            todayScheduledPeriods = if (summary.isTodayConducted) summary.todayPeriods else 0,
            today = todayUi(),
            undo = undo,
        )
    }

    private fun modeLabel(): String = if (dayWise) {
        "Day-wise · counted in days"
    } else if (semester.usesWeeklyTimetable) {
        "Period-wise · weekly timetable"
    } else {
        "Period-wise · ${semester.periodsPerDayDefault} ${plural(semester.periodsPerDayDefault, "period")}/day"
    }

    private fun statusLabel(): String = if (!hasData) {
        "No classes yet"
    } else {
        when (summary.status) {
            AttendanceLevel.GREEN -> "Safe"
            AttendanceLevel.AMBER -> "At risk"
            AttendanceLevel.RED -> "Below target"
        }
    }

    private fun todayUi(): TodayUi {
        val enabled = summary.isTodayConducted
        val headline = when {
            // A conducted, unmarked today asks the question right in the Today card.
            enabled && !todayMarked -> "How was today?"
            else -> todayText()
        }
        val unmarked = enabled && summary.todayStatus == AttendanceStatus.UNMARKED
        return TodayUi(
            headline = headline,
            detail = nextSessionLine(),
            marked = todayMarked,
            enabled = enabled,
            canMarkAlreadyIncluded = unmarked && semester.openingConductedPeriods > 0,
            isAlreadyIncluded = todayAlreadyIncluded,
        )
    }

    private fun todayText(): String {
        val short = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())
        return when {
            summary.isSemesterNotStarted -> "Semester starts ${semester.startDate.format(short)} — no classes yet."
            summary.isSemesterEnded -> "Semester ended ${semester.endDate.format(short)}."
            else -> when (summary.todayKind) {
                DayKind.CONDUCTED -> when (summary.todayStatus) {
                    AttendanceStatus.PRESENT -> "You marked today present."
                    AttendanceStatus.ABSENT -> "You marked today absent."
                    AttendanceStatus.ALREADY_INCLUDED -> "Already included in your opening totals."
                    else -> "How was today?"
                }
                DayKind.NON_WORKING_DAY -> "No classes today — enjoy the break."
                DayKind.HOLIDAY -> "Holiday today — no classes."
                DayKind.NO_CLASS -> "No class today."
                DayKind.OUTSIDE_SEMESTER -> "No classes today."
            }
        }
    }

    private fun nextSessionLine(): String {
        val next = summary.nextSession
        val date = next.date
        return if (next.isScheduled && date != null) {
            if (date == today) {
                "Next up: today · ${next.periods} ${plural(next.periods, unit)}"
            } else {
                val fmt = date.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))
                "Next class: $fmt · ${next.periods} ${plural(next.periods, unit)}"
            }
        } else {
            "No classes left this semester"
        }
    }

    private fun canMissStat(): StatUi {
        val label = "Can still miss"
        return when (val limit = summary.safeMissable) {
            MissLimit.Unlimited -> StatUi(
                label = label,
                value = "Unlimited",
                caption = "Target is 0% — miss as much as you like",
            )
            is MissLimit.Limited -> {
                val n = limit.periods
                val value = "$n ${plural(n, unit)}"
                val caption = when {
                    n == 0 && summary.status == AttendanceLevel.RED ->
                        "You're below target — attend the next class"
                    n == 0 -> "No buffer left — don't miss the next one"
                    dayWise -> "Keeps you at or above $targetText"
                    else -> {
                        val breakdown = AttendanceCalculator.toDaysAndPeriods(n, summary.nominalPeriodsPerDay)
                        val days = breakdown.days
                        val rem = breakdown.periods
                        when {
                            days > 0 && rem > 0 -> "≈ $days ${plural(days, "day")} + $rem ${plural(rem, "period")}"
                            days > 0 -> "≈ $days ${plural(days, "day")} of classes"
                            else -> "Keeps you at or above $targetText"
                        }
                    }
                }
                StatUi(label = label, value = value, caption = caption)
            }
        }
    }

    private fun neededStat(): StatUi {
        val label = "To hit $targetText"
        val needed = summary.neededPeriods
        return when {
            summary.targetMet -> StatUi(
                label = label,
                value = "0 $units",
                caption = "Target reached — keep it up!",
            )
            needed == null -> StatUi(
                label = label,
                value = "Out of reach",
                caption = "Past absences keep you below 100%",
            )
            else -> {
                val days = summary.daysNeededForTarget ?: 0
                val daysBreakdown = if (dayWise) {
                    ""
                } else {
                    val b = AttendanceCalculator.toDaysAndPeriods(needed, summary.nominalPeriodsPerDay)
                    when {
                        b.days > 0 && b.periods > 0 ->
                            " (≈ ${b.days} ${plural(b.days, "day")} + ${b.periods} ${plural(b.periods, "period")})"
                        b.days > 0 -> " (≈ ${b.days} ${plural(b.days, "day")})"
                        else -> ""
                    }
                }
                val caption = if (summary.isSemesterEnded) {
                    "Semester over — target not reached$daysBreakdown"
                } else if (!summary.canReachTarget) {
                    "More than the ${summary.remainingWorkingPeriods} ${plural(summary.remainingWorkingPeriods, unit)} left"
                } else {
                    "≈ $days ${plural(days, "class day")} if you attend them$daysBreakdown"
                }
                StatUi(label = label, value = "$needed ${plural(needed, unit)}", caption = caption)
            }
        }
    }

    private fun remainingStat(): StatUi {
        val days = summary.remainingWorkingDays
        return StatUi(
            label = "Classes left",
            value = when {
                summary.isSemesterEnded -> "0 class days"
                days == 1 -> "1 class day"
                else -> "$days class days"
            },
            caption = "Max possible ${PercentFormatter.formatPercent(summary.roundedMaxPossiblePercent)}%",
        )
    }

    private fun neededLine(): String {
        val needed = summary.neededPeriods
        return when {
            summary.targetMet -> "Target $targetText reached — nothing needed."
            needed == null -> "100% is out of reach after an absence."
            !summary.canReachTarget ->
                "Needs $needed ${plural(needed, unit)} — more than the ${summary.remainingWorkingPeriods} " +
                    "${plural(summary.remainingWorkingPeriods, unit)} left."
            dayWise -> "Needs $needed ${plural(needed, "day")} more to hit $targetText."
            else -> {
                val days = summary.daysNeededForTarget ?: 0
                "Needs $needed ${plural(needed, "period")} (≈ $days ${plural(days, "class day")}) to hit $targetText."
            }
        }
    }

    private fun whatIf(): WhatIfUi {
        val next = summary.nextSession
        val n = next.periods.coerceAtLeast(1)
        val attend = AttendanceCalculator.predictAttendNext(summary.attendedPeriods, summary.conductedPeriods, n)
        val miss = AttendanceCalculator.predictMissNext(summary.attendedPeriods, summary.conductedPeriods, n)
        return WhatIfUi(
            title = "What if... the next $n ${plural(n, unit)}?",
            attendLabel = "If you attend",
            attendPercentText = "${PercentFormatter.formatPercent(attend.projectedPercentRounded)}%",
            attendDeltaText = "${PercentFormatter.formatSignedDelta(attend.deltaPercent)}%",
            attendDeltaTone = deltaTone(attend.deltaPercent),
            missLabel = "If you miss",
            missPercentText = "${PercentFormatter.formatPercent(miss.projectedPercentRounded)}%",
            missDeltaText = "${PercentFormatter.formatSignedDelta(miss.deltaPercent)}%",
            missDeltaTone = deltaTone(miss.deltaPercent),
        )
    }

    /** Uses the same rounded text the user sees, so a `+0.00%` never paints as a gain. */
    private fun deltaTone(delta: Double): DeltaTone {
        val text = PercentFormatter.formatSignedDelta(delta)
        return when {
            text.startsWith("+") -> DeltaTone.GAIN
            text.startsWith("-") -> DeltaTone.LOSS
            else -> DeltaTone.NEUTRAL
        }
    }

    private fun plural(count: Int, singular: String): String = if (count == 1) singular else "${singular}s"
}

package com.attbot.reminders

import com.attbot.core.common.PercentFormatter
import com.attbot.domain.calculator.AttendanceEngine
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.DayKind
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import java.time.Instant
import java.time.LocalDate

/**
 * What a reminder should show, computed purely from the current schedule and records.
 * [showQuickActions] is true only when Present / Absent / No class make sense for today.
 */
data class ReminderDecision(
    val kind: ReminderKind,
    val title: String,
    val body: String,
    val showQuickActions: Boolean,
    val semesterId: Long,
    val dateEpochDay: Long,
)

/**
 * Pure reminder rules (no Android / notification APIs):
 *
 * - Morning: only on a conducted class day (classes scheduled, not a holiday/non-working/no-class/
 *   outside-semester day). If today is already marked or already included in the opening totals,
 *   the notification still goes out on that class day but without quick actions.
 * - Evening: only when today is a conducted class day that is still unmarked. Never auto-marks.
 * - Both include the current percentage and attended/conducted counts from the real engine.
 */
object ReminderStateFactory {

    fun decide(
        kind: ReminderKind,
        semester: Semester?,
        timetable: WeeklyTimetable?,
        records: List<AttendanceRecord>,
        enabledHolidayDates: Set<LocalDate>,
        today: LocalDate,
        now: Instant,
    ): ReminderDecision? {
        if (semester == null) return null
        val todayRecord = records.firstOrNull { it.date == today }
        val resolution = AttendanceEngine.resolveDay(
            semester = semester,
            timetable = timetable,
            date = today,
            isHoliday = today in enabledHolidayDates,
            record = todayRecord,
        )
        if (resolution.kind != DayKind.CONDUCTED || resolution.scheduledPeriods <= 0) return null

        val unmarked = resolution.effectiveStatus == AttendanceStatus.UNMARKED
        if (kind == ReminderKind.EVENING && !unmarked) return null

        val summary = AttendanceEngine.computeSummary(
            semester = semester,
            timetable = timetable,
            records = records,
            enabledHolidayDates = enabledHolidayDates,
            today = today,
            lastComputed = now,
        )
        val dayWise = semester.trackingMode == TrackingMode.DAY_WISE
        val unit = if (dayWise) "day" else "period"
        val units = if (dayWise) "days" else "periods"
        val percentText = "${PercentFormatter.formatPercent(summary.roundedAttendancePercent)}%"
        val totalsText = "${summary.attendedPeriods} / ${summary.conductedPeriods} $units attended"
        val periods = resolution.scheduledPeriods

        return when (kind) {
            ReminderKind.MORNING -> ReminderDecision(
                kind = kind,
                title = if (dayWise) "Class today" else "$periods ${plural(periods, unit)} today",
                body = when (resolution.effectiveStatus) {
                    AttendanceStatus.UNMARKED -> "You're at $percentText ($totalsText). " +
                        "Mark present, absent or no class right from this reminder."
                    AttendanceStatus.PRESENT -> "Today is marked present. You're at $percentText ($totalsText)."
                    AttendanceStatus.ABSENT -> "Today is marked absent. You're at $percentText ($totalsText)."
                    AttendanceStatus.ALREADY_INCLUDED ->
                        "Today is already included in your opening totals. You're at $percentText ($totalsText)."
                    else -> "You're at $percentText ($totalsText)."
                },
                showQuickActions = unmarked,
                semesterId = semester.id,
                dateEpochDay = today.toEpochDay(),
            )

            ReminderKind.EVENING -> ReminderDecision(
                kind = kind,
                title = "Still unmarked for today",
                body = if (dayWise) {
                    "Today's class hasn't been marked yet. You're at $percentText ($totalsText)."
                } else {
                    "Today's $periods ${plural(periods, unit)} haven't been marked yet. " +
                        "You're at $percentText ($totalsText)."
                },
                showQuickActions = true,
                semesterId = semester.id,
                dateEpochDay = today.toEpochDay(),
            )
        }
    }

    private fun plural(count: Int, singular: String): String = if (count == 1) singular else "${singular}s"
}

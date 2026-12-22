package com.attbot.ui.calendar

import com.attbot.domain.calculator.AttendanceEngine
import com.attbot.domain.calculator.DayResolution
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.DayKind
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Visual status of a calendar day cell / selected-day card. */
enum class CalendarTone {
    PRESENT,
    ABSENT,
    ALREADY_INCLUDED,
    HOLIDAY,
    NO_CLASS,
    NON_WORKING,
    UNMARKED,
    OUTSIDE,
}

/** One cell in the month grid; [date] is null for leading/trailing blank filler cells. */
data class CalendarDayUi(
    val date: LocalDate? = null,
    val dayText: String = "",
    val tone: CalendarTone? = null,
    val isToday: Boolean = false,
    val isSelected: Boolean = false,
    val contentDescription: String = "",
    val testTag: String = "",
)

/**
 * Fully formatted selected-day detail card. Actions are already resolved from the engine
 * precedence, today/past/future rules and holiday rules; the screen only renders them.
 */
data class SelectedDayUi(
    val date: LocalDate,
    val dateLabel: String,
    val badge: String,
    val headline: String,
    val detail: String,
    val tone: CalendarTone,
    /** True when this date already has a counted PRESENT/ABSENT record. */
    val isMarked: Boolean = false,
    /** True when this date carries the ALREADY_INCLUDED marker (in opening totals, not counted). */
    val isAlreadyIncluded: Boolean = false,
    /**
     * True when attendance actions are available (class day on or before today). The screen shows
     * Present/Absent for an unmarked day and Edit/Clear for an already counted day.
     */
    val canMarkAttendance: Boolean,
    /** True when the Edit periods overlay can open (conducted day on/before today). */
    val canEditPeriods: Boolean,
    /** True when "No class" override can be applied (working day inside semester, not a holiday). */
    val canOverrideNoClass: Boolean,
    /** True when "Holiday" override can be applied (working day inside semester, not a holiday). */
    val canOverrideHoliday: Boolean,
    /** True when a saved record exists and can be cleared back to the natural day state. */
    val canClear: Boolean,
    val isFuture: Boolean,
)

/** Immutable state rendered by the Calendar screen. */
data class CalendarUiState(
    val month: YearMonth,
    val monthLabel: String,
    val monthTestTag: String,
    val semesterName: String,
    val semesterRangeLabel: String,
    /** Monday-first grid cells; blanks fill the first/last week. */
    val days: List<CalendarDayUi>,
    val selectedDay: SelectedDayUi,
)

/**
 * Pure mapping from domain inputs to [CalendarUiState]. Uses the real [AttendanceEngine]
 * precedence so the calendar, Home and the cached summary always agree.
 */
object CalendarStateFactory {

    private val dateLabelFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault())
    private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
    private val cellDateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())
    private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

    fun build(
        semester: Semester,
        timetable: WeeklyTimetable?,
        records: List<AttendanceRecord>,
        holidays: List<Holiday>,
        month: YearMonth,
        selectedDate: LocalDate,
        today: LocalDate,
    ): CalendarUiState {
        val recordByDate = records.associateBy { it.date }
        val enabledHolidays = holidays.filter { it.enabled }
        val enabledHolidayDates = enabledHolidays.map { it.date }.toSet()
        val holidayNamesByDate = enabledHolidays
            .groupBy { it.date }
            .mapValues { (_, list) -> list.map { it.name }.distinct().joinToString(" · ") }

        fun resolutionFor(date: LocalDate, record: AttendanceRecord? = recordByDate[date]): DayResolution =
            AttendanceEngine.resolveDay(
                semester = semester,
                timetable = timetable,
                date = date,
                isHoliday = date in enabledHolidayDates,
                record = record,
            )

        val first = month.atDay(1)
        val length = month.lengthOfMonth()
        val leadingBlanks = first.dayOfWeek.value - 1 // Monday = 0 .. Sunday = 6
        val cellCount = ((leadingBlanks + length + 6) / 7) * 7
        val days = List(cellCount) { index ->
            val dayOfMonth = index - leadingBlanks + 1
            if (dayOfMonth !in 1..length) {
                CalendarDayUi()
            } else {
                val date = month.atDay(dayOfMonth)
                val record = recordByDate[date]
                val resolution = resolutionFor(date, record)
                val tone = toneOf(resolution)
                val isToday = date == today
                val statusLabel = cellStatusLabel(resolution, record)
                val description = buildString {
                    append(date.format(cellDateFormatter))
                    if (isToday) append(", Today")
                    append(", ")
                    append(statusLabel)
                }
                CalendarDayUi(
                    date = date,
                    dayText = dayOfMonth.toString(),
                    tone = tone,
                    isToday = isToday,
                    isSelected = date == selectedDate,
                    contentDescription = description,
                    testTag = "calendar-day-$date",
                )
            }
        }

        val selectedRecord = recordByDate[selectedDate]
        val selectedResolution = resolutionFor(selectedDate, selectedRecord)
        val selectedDay = buildSelectedDay(
            semester = semester,
            timetable = timetable,
            date = selectedDate,
            resolution = selectedResolution,
            record = selectedRecord,
            enabledHolidayDates = enabledHolidayDates,
            holidayName = holidayNamesByDate[selectedDate],
            today = today,
        )

        return CalendarUiState(
            month = month,
            monthLabel = month.format(monthFormatter),
            monthTestTag = "calendar-month-$month",
            semesterName = semester.name,
            semesterRangeLabel = "${semester.startDate.format(shortDateFormatter)} – " +
                semester.endDate.format(shortDateFormatter),
            days = days,
            selectedDay = selectedDay,
        )
    }

    private fun toneOf(resolution: DayResolution): CalendarTone = when (resolution.kind) {
        DayKind.OUTSIDE_SEMESTER -> CalendarTone.OUTSIDE
        DayKind.NON_WORKING_DAY -> CalendarTone.NON_WORKING
        DayKind.HOLIDAY -> CalendarTone.HOLIDAY
        DayKind.NO_CLASS -> CalendarTone.NO_CLASS
        DayKind.CONDUCTED -> when (resolution.effectiveStatus) {
            AttendanceStatus.PRESENT -> CalendarTone.PRESENT
            AttendanceStatus.ABSENT -> CalendarTone.ABSENT
            AttendanceStatus.ALREADY_INCLUDED -> CalendarTone.ALREADY_INCLUDED
            else -> CalendarTone.UNMARKED
        }
    }

    private fun cellStatusLabel(resolution: DayResolution, record: AttendanceRecord?): String =
        when (resolution.kind) {
            DayKind.OUTSIDE_SEMESTER -> "Outside semester"
            DayKind.NON_WORKING_DAY -> "Non-working day"
            DayKind.HOLIDAY -> "Holiday"
            DayKind.NO_CLASS -> "No class"
            DayKind.CONDUCTED -> when (resolution.effectiveStatus) {
                AttendanceStatus.PRESENT -> if (record?.isPartial == true) "Present, partial" else "Present"
                AttendanceStatus.ABSENT -> "Absent"
                AttendanceStatus.ALREADY_INCLUDED -> "Already included"
                else -> "Unmarked"
            }
        }

    private fun buildSelectedDay(
        semester: Semester,
        timetable: WeeklyTimetable?,
        date: LocalDate,
        resolution: DayResolution,
        record: AttendanceRecord?,
        enabledHolidayDates: Set<LocalDate>,
        holidayName: String?,
        today: LocalDate,
    ): SelectedDayUi {
        val dayWise = semester.trackingMode == TrackingMode.DAY_WISE
        val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        val insideSemester = !date.isBefore(semester.startDate) && !date.isAfter(semester.endDate)
        val isWorkingDay = date.dayOfWeek in semester.workingDays
        val isFuture = date.isAfter(today)
        val canMarkOnOrBeforeToday = !isFuture
        val capacity = if (insideSemester && isWorkingDay) {
            AttendanceEngine.dayCapacity(semester, timetable, date.dayOfWeek)
        } else {
            0
        }
        val holidayEnabled = date in enabledHolidayDates
        val baseClassDay = insideSemester && isWorkingDay && !holidayEnabled && capacity > 0
        val workingDayNotHoliday = insideSemester && isWorkingDay && !holidayEnabled
        val dateLabel = date.format(dateLabelFormatter)

        fun dayWord(count: Int): String = if (dayWise) {
            if (count == 1) "day" else "days"
        } else {
            if (count == 1) "period" else "periods"
        }

        val base = when (resolution.kind) {
            DayKind.OUTSIDE_SEMESTER -> SelectedDayUi(
                date = date,
                dateLabel = dateLabel,
                badge = "Outside semester",
                headline = "No classes outside the semester",
                detail = "Semester runs ${semester.startDate.format(shortDateFormatter)} – " +
                    semester.endDate.format(shortDateFormatter) + ".",
                tone = CalendarTone.OUTSIDE,
                canMarkAttendance = false,
                canEditPeriods = false,
                canOverrideNoClass = false,
                canOverrideHoliday = false,
                canClear = record != null,
                isFuture = isFuture,
            )

            DayKind.NON_WORKING_DAY -> SelectedDayUi(
                date = date,
                dateLabel = dateLabel,
                badge = "Non-working day",
                headline = "$weekday is a rest day",
                detail = "No classes are scheduled on ${weekday}s in this semester.",
                tone = CalendarTone.NON_WORKING,
                canMarkAttendance = false,
                canEditPeriods = false,
                canOverrideNoClass = false,
                canOverrideHoliday = false,
                canClear = record != null,
                isFuture = isFuture,
            )

            DayKind.HOLIDAY -> {
                if (holidayName != null) {
                    SelectedDayUi(
                        date = date,
                        dateLabel = dateLabel,
                        badge = "Holiday",
                        headline = holidayName,
                        detail = "No classes counted. Turn it off in Holidays to hold class.",
                        tone = CalendarTone.HOLIDAY,
                        canMarkAttendance = false,
                        canEditPeriods = false,
                        canOverrideNoClass = false,
                        canOverrideHoliday = false,
                        canClear = record != null,
                        isFuture = isFuture,
                    )
                } else {
                    SelectedDayUi(
                        date = date,
                        dateLabel = dateLabel,
                        badge = "Holiday override",
                        headline = "Marked as a holiday",
                        detail = "No classes counted. Mark attendance or clear to restore a class day.",
                        tone = CalendarTone.HOLIDAY,
                        canMarkAttendance = canMarkOnOrBeforeToday && baseClassDay,
                        canEditPeriods = false,
                        canOverrideNoClass = workingDayNotHoliday && record?.status != AttendanceStatus.NO_CLASS,
                        canOverrideHoliday = false,
                        canClear = record != null,
                        isFuture = isFuture,
                    )
                }
            }

            DayKind.NO_CLASS -> {
                when {
                    record?.status == AttendanceStatus.NO_CLASS -> SelectedDayUi(
                        date = date,
                        dateLabel = dateLabel,
                        badge = "No class override",
                        headline = "Marked as no class",
                        detail = "No periods counted. Mark attendance or clear to restore a class day.",
                        tone = CalendarTone.NO_CLASS,
                        canMarkAttendance = canMarkOnOrBeforeToday && baseClassDay,
                        canEditPeriods = false,
                        canOverrideNoClass = false,
                        canOverrideHoliday = workingDayNotHoliday,
                        canClear = true,
                        isFuture = isFuture,
                    )

                    else -> SelectedDayUi(
                        date = date,
                        dateLabel = dateLabel,
                        badge = "No class",
                        headline = "No periods scheduled on ${weekday}s",
                        detail = if (record != null) {
                            "0 periods scheduled this weekday. The saved mark isn't counted."
                        } else {
                            "Your weekly timetable sets 0 periods for this weekday."
                        },
                        tone = CalendarTone.NO_CLASS,
                        canMarkAttendance = false,
                        canEditPeriods = false,
                        canOverrideNoClass = false,
                        canOverrideHoliday = false,
                        canClear = record != null,
                        isFuture = isFuture,
                    )
                }
            }

            DayKind.CONDUCTED -> {
                val countedRecord = record?.takeIf { it.isCounted }
                val counted = countedRecord != null
                val alreadyIncluded = resolution.effectiveStatus == AttendanceStatus.ALREADY_INCLUDED
                val total = countedRecord?.periodsTotal ?: resolution.scheduledPeriods
                if (alreadyIncluded) {
                    return SelectedDayUi(
                        date = date,
                        dateLabel = dateLabel,
                        badge = "Already included",
                        headline = "In your opening totals",
                        detail = "AttBot doesn't know if you were present or absent. This day is " +
                            "already in your setup totals.",
                        tone = CalendarTone.ALREADY_INCLUDED,
                        isMarked = false,
                        isAlreadyIncluded = true,
                        canMarkAttendance = false,
                        canEditPeriods = false,
                        canOverrideNoClass = workingDayNotHoliday && record?.status != AttendanceStatus.NO_CLASS,
                        canOverrideHoliday = workingDayNotHoliday && record?.status != AttendanceStatus.HOLIDAY,
                        canClear = true,
                        isFuture = isFuture,
                    )
                }
                val badge: String
                val headline: String
                val detail: String
                when {
                    !counted -> {
                        badge = "Unmarked"
                        headline = if (dayWise) {
                            "1 class day scheduled"
                        } else {
                            "$total ${dayWord(total)} scheduled"
                        }
                        detail = when {
                            isFuture -> "Future class day."
                            date == today -> "Today · tap Present, Absent, or Edit."
                            else -> "Tap Present, Absent, or Edit to mark it."
                        }
                    }

                    record.status == AttendanceStatus.PRESENT -> {
                        badge = if (record.isPartial) "Present · partial" else "Present"
                        headline = when {
                            dayWise -> "Present for the day"
                            record.isPartial -> "Present · ${record.periodsPresent} of " +
                                "${record.periodsTotal} ${dayWord(record.periodsTotal)} attended"
                            else -> "Present · all ${record.periodsTotal} " +
                                "${dayWord(record.periodsTotal)} attended"
                        }
                        detail = if (record.periodsTotal != resolution.scheduledPeriods) {
                            "Saved ${record.periodsTotal} ${dayWord(record.periodsTotal)}; timetable now " +
                                "schedules ${resolution.scheduledPeriods}. Edit or clear."
                        } else {
                            "Tap Edit to change periods attended."
                        }
                    }

                    else -> {
                        badge = "Absent"
                        headline = if (dayWise) {
                            "Absent for the day"
                        } else {
                            "Absent · 0 of ${record.periodsTotal} ${dayWord(record.periodsTotal)} attended"
                        }
                        detail = "Counts as a missed class day. Tap Edit to change it."
                    }
                }
                SelectedDayUi(
                    date = date,
                    dateLabel = dateLabel,
                    badge = badge,
                    headline = headline,
                    detail = detail,
                    tone = toneOf(resolution),
                    isMarked = counted,
                    canMarkAttendance = canMarkOnOrBeforeToday && baseClassDay,
                    canEditPeriods = canMarkOnOrBeforeToday && baseClassDay && total > 0,
                    canOverrideNoClass = workingDayNotHoliday && record?.status != AttendanceStatus.NO_CLASS,
                    canOverrideHoliday = workingDayNotHoliday && record?.status != AttendanceStatus.HOLIDAY,
                    canClear = record != null,
                    isFuture = isFuture,
                )
            }
        }
        return base
    }
}

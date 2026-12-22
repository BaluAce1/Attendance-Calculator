package com.attbot.domain.calculator

import com.attbot.domain.model.AttendanceLevel
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.AttendanceSummary
import com.attbot.domain.model.DayKind
import com.attbot.domain.model.MissLimit
import com.attbot.domain.model.Semester
import com.attbot.domain.model.SessionCandidate
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/**
 * Schedule-aware, pure, deterministic attendance engine: turns a semester configuration, its
 * timetable, holidays and per-day records into a [DayResolution] or an [AttendanceSummary].
 *
 * Precedence used to decide whether a date is a conducted class day (highest first):
 * 1. outside the semester (`startDate..endDate`),
 * 2. weekday not in [Semester.workingDays],
 * 3. enabled holiday (national / selected state / custom) or a stored HOLIDAY record,
 * 4. stored NO_CLASS record or a weekly timetable entry of 0 periods,
 * 5. otherwise CONDUCTED (marked or unmarked).
 *
 * Records that fall on a non-conducted day are kept (returned in [DayResolution.record]) but
 * never counted. Unmarked conducted days are never counted as absent: totals are the opening
 * balances from onboarding plus explicitly marked records only. A day marked ALREADY_INCLUDED
 * is treated as conducted but not counted, so it is neither double-counted nor left unmarked.
 */
object AttendanceEngine {

    // ---------------------------------------------------------------------------------------
    // Schedule
    // ---------------------------------------------------------------------------------------

    /**
     * Periods the timetable/schedule would hold on [dayOfWeek], ignoring holidays and overrides.
     * Returns 0 when the weekday is not a working day, and 0 for a PERIOD_WISE weekly timetable
     * that explicitly sets 0 periods on the weekday ("no class").
     *
     * Weekly timetable fallback: a weekday missing from the timetable uses
     * [Semester.periodsPerDayDefault].
     */
    fun dayCapacity(semester: Semester, timetable: WeeklyTimetable?, dayOfWeek: DayOfWeek): Int {
        requireTimetableBelongsToSemester(semester, timetable)
        if (dayOfWeek !in semester.workingDays) return 0
        return when (semester.trackingMode) {
            TrackingMode.DAY_WISE -> 1
            TrackingMode.PERIOD_WISE -> if (semester.usesWeeklyTimetable) {
                timetable?.periodsFor(dayOfWeek) ?: semester.periodsPerDayDefault
            } else {
                semester.periodsPerDayDefault
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Day resolution
    // ---------------------------------------------------------------------------------------

    /**
     * Resolves a single date. `record` is the stored record for [date] of this semester, if any.
     */
    fun resolveDay(
        semester: Semester,
        timetable: WeeklyTimetable?,
        date: LocalDate,
        isHoliday: Boolean,
        record: AttendanceRecord?,
    ): DayResolution {
        requireTimetableBelongsToSemester(semester, timetable)
        if (record != null) {
            require(record.semesterId == semester.id) {
                "Record for $date belongs to semester ${record.semesterId}, expected ${semester.id}"
            }
        }

        // 1. Outside the semester.
        if (date.isBefore(semester.startDate) || date.isAfter(semester.endDate)) {
            return inertResolution(date, DayKind.OUTSIDE_SEMESTER, record, AttendanceStatus.UNMARKED)
        }

        // 2. Non-working weekday (Sunday by default).
        if (date.dayOfWeek !in semester.workingDays) {
            return inertResolution(date, DayKind.NON_WORKING_DAY, record, AttendanceStatus.UNMARKED)
        }

        // 3. Enabled holiday for this date, or a stored HOLIDAY override.
        if (isHoliday || record?.status == AttendanceStatus.HOLIDAY) {
            return inertResolution(date, DayKind.HOLIDAY, record, AttendanceStatus.HOLIDAY)
        }

        // 4. Stored NO_CLASS override.
        if (record?.status == AttendanceStatus.NO_CLASS) {
            return inertResolution(date, DayKind.NO_CLASS, record, AttendanceStatus.NO_CLASS)
        }

        val capacity = dayCapacity(semester, timetable, date.dayOfWeek)

        // 5. Weekly timetable says zero periods on this weekday -> no class.
        if (capacity <= 0) {
            return inertResolution(date, DayKind.NO_CLASS, record, AttendanceStatus.NO_CLASS)
        }

        // 6. Conducted day: counted attendance if a PRESENT/ABSENT record exists.
        if (record != null && record.isCounted) {
            return DayResolution(
                date = date,
                kind = DayKind.CONDUCTED,
                scheduledPeriods = capacity,
                record = record,
                isRecordCounted = true,
                effectiveStatus = record.status,
                countedPeriodsTotal = record.periodsTotal,
                countedPeriodsPresent = record.periodsPresent,
            )
        }

        // 7. Conducted day already inside the opening totals: stay CONDUCTED but consume no
        //    periods and drop out of the unmarked/remaining scan.
        if (record?.status == AttendanceStatus.ALREADY_INCLUDED) {
            return DayResolution(
                date = date,
                kind = DayKind.CONDUCTED,
                scheduledPeriods = capacity,
                record = record,
                isRecordCounted = false,
                effectiveStatus = AttendanceStatus.ALREADY_INCLUDED,
                countedPeriodsTotal = 0,
                countedPeriodsPresent = 0,
            )
        }

        return DayResolution(
            date = date,
            kind = DayKind.CONDUCTED,
            scheduledPeriods = capacity,
            record = record,
            isRecordCounted = false,
            effectiveStatus = AttendanceStatus.UNMARKED,
            countedPeriodsTotal = 0,
            countedPeriodsPresent = 0,
        )
    }

    // ---------------------------------------------------------------------------------------
    // Working-day counting
    // ---------------------------------------------------------------------------------------

    /**
     * Counts class days (days where classes are/were scheduled) in `from..toInclusive`,
     * restricted to the semester. Excludes non-working weekdays, enabled holidays, NO_CLASS
     * overrides, zero-period timetable days and dates outside the semester. Whether a class
     * day is marked or unmarked does not change the count.
     */
    fun countClassDays(
        semester: Semester,
        timetable: WeeklyTimetable?,
        records: List<AttendanceRecord>,
        enabledHolidayDates: Set<LocalDate>,
        from: LocalDate,
        toInclusive: LocalDate,
    ): Int {
        requireTimetableBelongsToSemester(semester, timetable)
        val byDate = indexRecords(semester.id, records)
        val start = maxOf(from, semester.startDate)
        val end = minOf(toInclusive, semester.endDate)
        if (end.isBefore(start)) return 0

        var count = 0
        var date = start
        while (!date.isAfter(end)) {
            val resolution = resolveDay(semester, timetable, date, date in enabledHolidayDates, byDate[date])
            if (resolution.kind == DayKind.CONDUCTED) count++
            date = date.plusDays(1)
        }
        return count
    }

    // ---------------------------------------------------------------------------------------
    // Remaining sessions (shared remaining schedule)
    // ---------------------------------------------------------------------------------------

    /**
     * Lists the upcoming unmarked conducted class days in chronological order, with each day's
     * scheduled periods. The window is `max(today, startDate)` through `endDate` inclusive;
     * non-working days, enabled holidays, NO_CLASS overrides, zero-period timetable weekdays and
     * days marked PRESENT/ABSENT are skipped.
     *
     * The returned list is exactly the capacity counted by [AttendanceSummary.remainingWorkingDays]
     * and [AttendanceSummary.remainingWorkingPeriods] (in fact [computeSummary] uses this same
     * scan), so future planners, reminders and Home summaries can never disagree.
     *
     * @throws IllegalArgumentException for records of another semester or duplicate dates.
     */
    fun remainingSessions(
        semester: Semester,
        timetable: WeeklyTimetable?,
        records: List<AttendanceRecord>,
        enabledHolidayDates: Set<LocalDate>,
        today: LocalDate,
    ): List<PlannedSession> {
        requireTimetableBelongsToSemester(semester, timetable)
        val byDate = indexRecords(semester.id, records)
        return remainingSessions(semester, timetable, byDate, enabledHolidayDates, today)
    }

    private fun remainingSessions(
        semester: Semester,
        timetable: WeeklyTimetable?,
        byDate: Map<LocalDate, AttendanceRecord>,
        enabledHolidayDates: Set<LocalDate>,
        today: LocalDate,
    ): List<PlannedSession> {
        val scanStart = maxOf(today, semester.startDate)
        if (scanStart.isAfter(semester.endDate)) return emptyList()
        val sessions = ArrayList<PlannedSession>()
        var date = scanStart
        while (!date.isAfter(semester.endDate)) {
            val resolution = resolveDay(semester, timetable, date, date in enabledHolidayDates, byDate[date])
            if (resolution.kind == DayKind.CONDUCTED && resolution.effectiveStatus == AttendanceStatus.UNMARKED) {
                sessions += PlannedSession(date = date, periods = resolution.scheduledPeriods)
            }
            date = date.plusDays(1)
        }
        return sessions
    }

    // ---------------------------------------------------------------------------------------
    // Summary
    // ---------------------------------------------------------------------------------------

    /**
     * Computes the full [AttendanceSummary] for [semester] as of [today].
     *
     * Remaining capacity is scanned from `max(today, startDate)` through `endDate`, inclusive:
     * today counts as "remaining" while it is an unmarked conducted day, and stops counting
     * once it is marked or once the date has passed. Remaining capacity is therefore exactly the
     * set of unmarked conducted days from today to semester end.
     *
     * @param enabledHolidayDates dates of enabled holidays that apply to this semester
     *   (national + selected state + custom). Disabled holidays must not be included.
     * @throws IllegalArgumentException for records of another semester, duplicate dates,
     *   or an invalid target / amber margin.
     */
    fun computeSummary(
        semester: Semester,
        timetable: WeeklyTimetable?,
        records: List<AttendanceRecord>,
        enabledHolidayDates: Set<LocalDate>,
        today: LocalDate,
        lastComputed: Instant,
        amberMargin: Double = AttendanceCalculator.DEFAULT_AMBER_MARGIN,
    ): AttendanceSummary {
        requireTimetableBelongsToSemester(semester, timetable)
        require(amberMargin.isFinite() && amberMargin >= 0.0) {
            "amberMargin must be a finite number >= 0, was $amberMargin"
        }
        val byDate = indexRecords(semester.id, records)

        // ---- Totals: opening balances + counted records -----------------------------------
        var conducted = semester.openingConductedPeriods.toLong()
        var attended = semester.openingAttendedPeriods.toLong()
        for ((date, record) in byDate) {
            val resolution = resolveDay(semester, timetable, date, date in enabledHolidayDates, record)
            if (resolution.isRecordCounted) {
                conducted += resolution.countedPeriodsTotal
                attended += resolution.countedPeriodsPresent
            }
        }
        require(attended <= conducted) { "Attended periods ($attended) exceed conducted periods ($conducted)" }
        require(conducted <= Int.MAX_VALUE && attended <= Int.MAX_VALUE) { "Attendance totals overflow Int" }
        val conductedInt = conducted.toInt()
        val attendedInt = attended.toInt()

        // ---- Remaining capacity: unmarked class days from today through semester end ------
        val sessions = remainingSessions(semester, timetable, byDate, enabledHolidayDates, today)
        val remainingDays = sessions.size
        val remainingPeriods = sessions.sumOf { it.periods }
        val nextSessionDate: LocalDate? = sessions.firstOrNull()?.date
        val nextSessionPeriods = sessions.firstOrNull()?.periods ?: 0

        // ---- Core math ---------------------------------------------------------------------
        val targetPercent = semester.targetPercentage
        val rawPercent = AttendanceCalculator.percentage(attendedInt, conductedInt)
        val roundedPercent = AttendanceCalculator.roundedPercentage(attendedInt, conductedInt)
        val level = AttendanceCalculator.statusLevel(attendedInt, conductedInt, targetPercent, amberMargin)
        val required = AttendanceCalculator.requiredPeriodsToReachTarget(attendedInt, conductedInt, targetPercent)
        val missable = AttendanceCalculator.safeMissablePeriods(attendedInt, conductedInt, targetPercent)

        val maxDenominator = conducted + remainingPeriods
        val maxNumeratorTimes100 = (attended + remainingPeriods) * 100L
        val maxPossibleRaw = if (maxDenominator == 0L) 0.0 else maxNumeratorTimes100.toDouble() / maxDenominator.toDouble()
        val maxPossibleRounded = AttendanceCalculator.roundedRatio(maxNumeratorTimes100, maxDenominator)

        val canReachTarget = required.targetMet ||
            (required.neededPeriods != null && required.neededPeriods <= remainingPeriods)

        // ---- Display conversions (abstract days use the nominal periods-per-day) ----------
        val nominal = semester.nominalPeriodsPerDay
        val neededPeriods = required.neededPeriods
        val daysNeeded = neededPeriods?.let { ceilDiv(it.toLong(), nominal) }
        val safeMissableDays = when (val limit = missable.limit) {
            MissLimit.Unlimited -> 0
            is MissLimit.Limited -> limit.periods / nominal
        }

        // ---- Today & next session ---------------------------------------------------------
        val todayResolution = resolveDay(semester, timetable, today, today in enabledHolidayDates, byDate[today])
        val nextSession = if (nextSessionDate != null) {
            SessionCandidate(date = nextSessionDate, periods = nextSessionPeriods, isScheduled = true)
        } else {
            SessionCandidate(date = null, periods = nominal, isScheduled = false)
        }

        return AttendanceSummary(
            semesterId = semester.id,
            trackingMode = semester.trackingMode,
            conductedPeriods = conductedInt,
            attendedPeriods = attendedInt,
            attendancePercent = rawPercent,
            roundedAttendancePercent = roundedPercent,
            targetPercent = targetPercent,
            status = level,
            neededPeriods = neededPeriods,
            targetMet = required.targetMet,
            safeMissable = missable.limit,
            nominalPeriodsPerDay = nominal,
            daysNeededForTarget = daysNeeded,
            safeMissableDays = safeMissableDays,
            remainingWorkingDays = remainingDays,
            remainingWorkingPeriods = remainingPeriods,
            maxPossiblePercent = maxPossibleRaw,
            roundedMaxPossiblePercent = maxPossibleRounded,
            canReachTarget = canReachTarget,
            nextSession = nextSession,
            today = today,
            todayKind = todayResolution.kind,
            todayStatus = todayResolution.effectiveStatus,
            todayPeriods = todayResolution.scheduledPeriods,
            isTodayConducted = todayResolution.kind == DayKind.CONDUCTED,
            isSemesterNotStarted = today.isBefore(semester.startDate),
            isSemesterEnded = today.isAfter(semester.endDate),
            amberMargin = amberMargin,
            lastComputed = lastComputed,
        )
    }

    // ---------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------

    private fun inertResolution(
        date: LocalDate,
        kind: DayKind,
        record: AttendanceRecord?,
        status: AttendanceStatus,
    ) = DayResolution(
        date = date,
        kind = kind,
        scheduledPeriods = 0,
        record = record,
        isRecordCounted = false,
        effectiveStatus = status,
        countedPeriodsTotal = 0,
        countedPeriodsPresent = 0,
    )

    private fun requireTimetableBelongsToSemester(semester: Semester, timetable: WeeklyTimetable?) {
        if (timetable != null) {
            require(timetable.semesterId == semester.id) {
                "Timetable belongs to semester ${timetable.semesterId}, expected ${semester.id}"
            }
        }
    }

    /** Indexes records by date; rejects records of another semester and duplicate dates. */
    private fun indexRecords(semesterId: Long, records: List<AttendanceRecord>): Map<LocalDate, AttendanceRecord> {
        val byDate = HashMap<LocalDate, AttendanceRecord>(records.size * 2)
        for (record in records) {
            require(record.semesterId == semesterId) {
                "Record for ${record.date} belongs to semester ${record.semesterId}, expected $semesterId"
            }
            val previous = byDate.put(record.date, record)
            require(previous == null) { "Duplicate attendance record for ${record.date}" }
        }
        return byDate
    }

    /** `ceil(numerator / denominator)` for non-negative values and denominator >= 1, clamped to Int. */
    internal fun ceilDiv(numerator: Long, denominator: Int): Int {
        require(numerator >= 0) { "numerator must be >= 0, was $numerator" }
        require(denominator >= 1) { "denominator must be >= 1, was $denominator" }
        val result = (numerator + denominator - 1) / denominator
        return if (result > Int.MAX_VALUE) Int.MAX_VALUE else result.toInt()
    }
}

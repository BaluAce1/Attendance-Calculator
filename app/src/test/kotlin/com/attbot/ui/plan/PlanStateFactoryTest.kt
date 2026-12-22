package com.attbot.ui.plan

import com.attbot.data.sample.SampleAttendance
import com.attbot.domain.model.AttendanceLevel
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Pure JVM tests for [PlanStateFactory]: the rolling 4-week calendar, hypothetical attended/absent
 * marks, read-only holiday/off/recorded/outside days, day-wise and weekly-timetable wording, the
 * no-data/ended/100%-target edge cases, and target-dialog parsing.
 */
class PlanStateFactoryTest {

    private val now: Instant = Instant.parse("2026-01-12T08:00:00Z")
    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    private fun semester(
        trackingMode: TrackingMode = TrackingMode.PERIOD_WISE,
        periodsPerDayDefault: Int = if (trackingMode == TrackingMode.DAY_WISE) 1 else 6,
        startDate: LocalDate = LocalDate.of(2026, 1, 5),
        endDate: LocalDate = LocalDate.of(2026, 1, 31),
        target: Double = 75.0,
        openingAttended: Int = 0,
        openingConducted: Int = 0,
        usesWeeklyTimetable: Boolean = false,
    ): Semester = Semester(
        id = 1L,
        name = "Semester 5",
        startDate = startDate,
        endDate = endDate,
        isActive = true,
        trackingMode = trackingMode,
        periodsPerDayDefault = periodsPerDayDefault,
        usesWeeklyTimetable = usesWeeklyTimetable,
        targetPercentage = target,
        workingDays = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
        ),
        createdAt = now,
        openingAttendedPeriods = openingAttended,
        openingConductedPeriods = openingConducted,
    )

    private fun stateFor(
        semester: Semester,
        records: List<AttendanceRecord> = emptyList(),
        timetable: WeeklyTimetable? = null,
        holidays: Set<LocalDate> = emptySet(),
        today: LocalDate = LocalDate.of(2026, 1, 5),
        planMarks: Map<LocalDate, PlanDayMark> = emptyMap(),
    ): PlanUiState = PlanStateFactory.build(
        semester = semester,
        timetable = timetable,
        records = records,
        enabledHolidayDates = holidays,
        today = today,
        now = now,
        planMarks = planMarks,
    )

    private fun sampleState(planMarks: Map<LocalDate, PlanDayMark> = emptyMap()): PlanUiState {
        val today = LocalDate.of(2026, 1, 12)
        val snapshot = SampleAttendance.snapshot(today, now)
        return PlanStateFactory.build(
            semester = snapshot.semester,
            timetable = snapshot.timetable,
            records = snapshot.records,
            enabledHolidayDates = snapshot.enabledHolidayDates,
            today = today,
            now = now,
            planMarks = planMarks,
        )
    }

    private fun PlanUiState.day(date: LocalDate): PlanDayUi =
        calendar.days.first { it.date == date }

    // ---------------------------------------------------------------------------------------
    // Rolling 4-week calendar
    // ---------------------------------------------------------------------------------------

    @Test
    fun `sample plan shows a compact current hero and a rolling 4-week calendar`() {
        val state = sampleState()
        assertEquals("Semester 5", state.semesterName)
        assertEquals("Semester 5 · 4-week planner", state.headerSubtitle)
        // Sun 18 Jan sits inside the rolling window as a read-only non-working day.
        assertEquals("75%", state.targetText)
        assertEquals("Target 75%", state.targetChipText)

        val hero = state.hero
        assertEquals("Right now", hero.eyebrow)
        assertEquals(85.0, hero.percent, 0.0)
        assertEquals(75.0, hero.targetPercent, 0.0)
        assertEquals("85.00%", hero.percentText)
        assertEquals("Safe", hero.statusLabel)
        assertEquals(AttendanceLevel.GREEN, hero.level)
        assertTrue(hero.hasData)
        assertEquals("51 / 60 periods attended", hero.attendedLine)
        assertEquals(
            "This is your real attendance. The calendar below is only a simulation.",
            hero.detail,
        )

        val calendar = state.calendar
        assertEquals("Your 4-week plan", calendar.title)
        assertEquals("Next 4 weeks · 12 Jan – 8 Feb", calendar.windowLabel)
        assertEquals(listOf("M", "T", "W", "T", "F", "S", "S"), calendar.weekdayLabels)
        assertEquals(28, calendar.days.size)
        assertFalse(calendar.canReset)
        assertEquals(LocalDate.of(2026, 1, 12), calendar.days.first().date)
        assertEquals(LocalDate.of(2026, 2, 8), calendar.days.last().date)

        // 24 unmarked Mon-Sat class days, four read-only Sundays.
        assertEquals(24, calendar.days.count { it.isInteractive })
        assertEquals(24, calendar.days.count { it.tone == PlanDayTone.UNPLANNED })
        assertEquals(4, calendar.days.count { it.tone == PlanDayTone.NON_WORKING })
        assertEquals(0, calendar.days.count { it.date == null })
        assertTrue(calendar.days.first().isToday)
        assertTrue(calendar.days.first().isInteractive)
        assertEquals(6, calendar.days.first().periods)
        assertEquals(
            "Mon, 12 Jan: not planned. Tap to mark attended, long press to mark absent.",
            calendar.days.first().contentDescription,
        )
        assertEquals("plan-day-2026-01-12", calendar.days.first().testTag)
        assertEquals(
            "Sun, 18 Jan: non-working day. Not editable in plan.",
            state.day(LocalDate.of(2026, 1, 18)).contentDescription,
        )
    }

    @Test
    fun `no plan keeps the current standing and invites a first tap`() {
        val result = sampleState().result
        assertEquals("No plan yet", result.title)
        assertFalse(result.hasPlan)
        assertEquals("85.00%", result.currentPercentText)
        assertEquals("85.00%", result.projectedPercentText)
        assertNull(result.deltaText)
        assertEquals(PlanDeltaTone.NEUTRAL, result.deltaTone)
        assertEquals("Tap a class day above to add it to your plan.", result.countsText)
        assertEquals("Current totals: 51 / 60 periods attended", result.projectedCountsText)
        assertEquals("No plan yet", result.outcomeText)
        assertEquals(PlanOutcomeTone.NEUTRAL, result.outcomeTone)
        assertEquals("Simulation only — your attendance data is unchanged.", result.detail)
    }

    // ---------------------------------------------------------------------------------------
    // Hypothetical attended / absent marks
    // ---------------------------------------------------------------------------------------

    @Test
    fun `tapping attended and holding absent projects only the marked days`() {
        // 3 attended days (18 periods), 2 absent days (12 periods) => 69/90 = 76.67%.
        val state = sampleState(
            planMarks = mapOf(
                LocalDate.of(2026, 1, 13) to PlanDayMark.ATTENDED,
                LocalDate.of(2026, 1, 14) to PlanDayMark.ATTENDED,
                LocalDate.of(2026, 1, 15) to PlanDayMark.ABSENT,
                LocalDate.of(2026, 1, 16) to PlanDayMark.ABSENT,
                LocalDate.of(2026, 1, 17) to PlanDayMark.ATTENDED,
            ),
        )
        assertEquals(PlanDayTone.ATTENDED, state.day(LocalDate.of(2026, 1, 13)).tone)
        assertEquals(PlanDayTone.ATTENDED, state.day(LocalDate.of(2026, 1, 14)).tone)
        assertEquals(PlanDayTone.ABSENT, state.day(LocalDate.of(2026, 1, 15)).tone)
        assertEquals(PlanDayTone.UNPLANNED, state.day(LocalDate.of(2026, 1, 12)).tone)
        assertTrue(state.calendar.canReset)

        val result = state.result
        assertEquals("After your plan", result.title)
        assertTrue(result.hasPlan)
        assertEquals("85.00%", result.currentPercentText)
        assertEquals("76.67%", result.projectedPercentText)
        assertEquals("-8.33%", result.deltaText)
        assertEquals(PlanDeltaTone.LOSS, result.deltaTone)
        assertEquals(
            "3 days attended · 2 days absent · 30 periods over 5 days",
            result.countsText,
        )
        assertEquals("Projected totals: 69 / 90 periods attended", result.projectedCountsText)
        assertEquals("Meets the 75% target", result.outcomeText)
        assertEquals(PlanOutcomeTone.MET, result.outcomeTone)
        assertEquals("Simulation only — your attendance data is unchanged.", result.detail)
    }

    @Test
    fun `a single attended day raises the projected percentage`() {
        val result = sampleState(
            planMarks = mapOf(LocalDate.of(2026, 1, 12) to PlanDayMark.ATTENDED),
        ).result
        assertEquals("86.36%", result.projectedPercentText)
        assertEquals("+1.36%", result.deltaText)
        assertEquals(PlanDeltaTone.GAIN, result.deltaTone)
        assertEquals("1 day attended · 0 days absent · 6 periods over 1 day", result.countsText)
        assertEquals("Projected totals: 57 / 66 periods attended", result.projectedCountsText)
        assertEquals(PlanOutcomeTone.MET, result.outcomeTone)
    }

    @Test
    fun `skipping every remaining class day in the window reports the floor`() {
        val allClassDays = sampleState().calendar.days
            .filter { it.isInteractive }
            .associate { it.date!! to PlanDayMark.ABSENT }
        val result = sampleState(planMarks = allClassDays).result
        assertEquals("25.00%", result.projectedPercentText)
        assertEquals("-60.00%", result.deltaText)
        assertEquals(PlanDeltaTone.LOSS, result.deltaTone)
        assertEquals(
            "0 days attended · 24 days absent · 144 periods over 24 days",
            result.countsText,
        )
        assertEquals("Projected totals: 51 / 204 periods attended", result.projectedCountsText)
        assertEquals("50% short of the 75% target", result.outcomeText)
        assertEquals(PlanOutcomeTone.MISSED, result.outcomeTone)
    }

    @Test
    fun `marks outside the window and on read-only days are ignored`() {
        val state = sampleState(
            planMarks = mapOf(
                LocalDate.of(2026, 1, 18) to PlanDayMark.ABSENT, // Sunday
                LocalDate.of(2026, 3, 1) to PlanDayMark.ATTENDED, // outside window
            ),
        )
        assertFalse(state.result.hasPlan)
        assertFalse(state.calendar.canReset)
        assertEquals(PlanDayTone.NON_WORKING, state.day(LocalDate.of(2026, 1, 18)).tone)
    }

    // ---------------------------------------------------------------------------------------
    // Read-only days
    // ---------------------------------------------------------------------------------------

    @Test
    fun `holidays are visible but never editable`() {
        val holiday = LocalDate.of(2026, 1, 26)
        val state = sampleState().let { _ ->
            stateFor(
                semester = SampleAttendance.snapshot(LocalDate.of(2026, 1, 12), now).semester,
                records = SampleAttendance.snapshot(LocalDate.of(2026, 1, 12), now).records,
                holidays = setOf(holiday),
                today = LocalDate.of(2026, 1, 12),
                planMarks = mapOf(holiday to PlanDayMark.ABSENT),
            )
        }
        val day = state.day(holiday)
        assertEquals(PlanDayTone.HOLIDAY, day.tone)
        assertFalse(day.isInteractive)
        assertEquals("Mon, 26 Jan: holiday. Not editable in plan.", day.contentDescription)
        assertFalse(state.result.hasPlan)

        // A real class day next to it still works.
        val withPlan = stateFor(
            semester = SampleAttendance.snapshot(LocalDate.of(2026, 1, 12), now).semester,
            records = SampleAttendance.snapshot(LocalDate.of(2026, 1, 12), now).records,
            holidays = setOf(holiday),
            today = LocalDate.of(2026, 1, 12),
            planMarks = mapOf(LocalDate.of(2026, 1, 27) to PlanDayMark.ATTENDED),
        )
        assertTrue(withPlan.result.hasPlan)
        assertEquals("Projected totals: 57 / 66 periods attended", withPlan.result.projectedCountsText)
    }

    @Test
    fun `already recorded days are read-only`() {
        val today = LocalDate.of(2026, 1, 12)
        val state = stateFor(
            semester = semester(openingAttended = 0, openingConducted = 0),
            records = listOf(
                AttendanceRecord.present(
                    semesterId = 1L,
                    date = today,
                    periodsTotal = 6,
                    periodsPresent = 6,
                    updatedAt = now,
                ),
            ),
            today = today,
            planMarks = mapOf(today to PlanDayMark.ABSENT),
        )
        assertEquals(PlanDayTone.RECORDED, state.day(today).tone)
        assertFalse(state.day(today).isInteractive)
        assertEquals("Mon, 12 Jan: already recorded. Not editable in plan.", state.day(today).contentDescription)
        assertFalse(state.result.hasPlan)
    }

    @Test
    fun `dates after the semester are read-only`() {
        val state = stateFor(
            semester = semester(
                startDate = LocalDate.of(2026, 1, 5),
                endDate = LocalDate.of(2026, 1, 10),
                openingAttended = 51,
                openingConducted = 60,
            ),
            today = LocalDate.of(2026, 2, 1),
            planMarks = mapOf(LocalDate.of(2026, 2, 2) to PlanDayMark.ATTENDED),
        )
        assertEquals(PlanDayTone.OUTSIDE, state.day(LocalDate.of(2026, 2, 1)).tone)
        assertFalse(state.day(LocalDate.of(2026, 2, 1)).isInteractive)
        assertEquals(0, state.calendar.days.count { it.isInteractive })
        assertFalse(state.result.hasPlan)
        assertEquals("85.00%", state.hero.percentText)
        assertEquals("85.00%", state.result.projectedPercentText)
    }

    // ---------------------------------------------------------------------------------------
    // Day-wise mode & weekly timetable
    // ---------------------------------------------------------------------------------------

    @Test
    fun `day-wise plan speaks in days only`() {
        val dayWise = semester(
            trackingMode = TrackingMode.DAY_WISE,
            startDate = LocalDate.of(2026, 1, 5),
            endDate = LocalDate.of(2026, 1, 31),
            openingAttended = 8,
            openingConducted = 10,
            target = 75.0,
        )
        val state = stateFor(
            semester = dayWise,
            today = LocalDate.of(2026, 1, 12),
            planMarks = mapOf(
                LocalDate.of(2026, 1, 13) to PlanDayMark.ATTENDED,
                LocalDate.of(2026, 1, 14) to PlanDayMark.ABSENT,
                LocalDate.of(2026, 1, 15) to PlanDayMark.ATTENDED,
            ),
        )
        assertEquals("8 / 10 days attended", state.hero.attendedLine)
        assertEquals("76.92%", state.result.projectedPercentText)
        assertEquals("-3.08%", state.result.deltaText)
        assertEquals("2 days attended · 1 day absent · 3 days planned", state.result.countsText)
        assertEquals("Projected totals: 10 / 13 days attended", state.result.projectedCountsText)
        assertEquals("Meets the 75% target", state.result.outcomeText)
        assertEquals(PlanDayTone.OUTSIDE, state.day(LocalDate.of(2026, 2, 1)).tone)
    }

    @Test
    fun `weekly timetable capacities and zero-period days shape the plan`() {
        // Mon 6, Tue 6, Wed 0, Thu 6, Fri 6, Sat 3 => 5 class days, 27 periods.
        val weekly = semester(
            startDate = LocalDate.of(2026, 1, 5),
            endDate = LocalDate.of(2026, 1, 10),
            periodsPerDayDefault = 5,
            usesWeeklyTimetable = true,
        )
        val timetable = WeeklyTimetable(
            semesterId = 1L,
            periodsByDay = mapOf(
                DayOfWeek.MONDAY to 6,
                DayOfWeek.TUESDAY to 6,
                DayOfWeek.WEDNESDAY to 0,
                DayOfWeek.THURSDAY to 6,
                DayOfWeek.FRIDAY to 6,
                DayOfWeek.SATURDAY to 3,
            ),
        )
        val state = stateFor(
            semester = weekly,
            timetable = timetable,
            today = LocalDate.of(2026, 1, 5),
            planMarks = mapOf(
                LocalDate.of(2026, 1, 5) to PlanDayMark.ATTENDED,
                LocalDate.of(2026, 1, 6) to PlanDayMark.ABSENT,
                LocalDate.of(2026, 1, 7) to PlanDayMark.ABSENT, // zero-period Wednesday
                LocalDate.of(2026, 1, 8) to PlanDayMark.ATTENDED,
            ),
        )
        val wednesday = state.day(LocalDate.of(2026, 1, 7))
        assertEquals(PlanDayTone.NO_CLASS, wednesday.tone)
        assertFalse(wednesday.isInteractive)
        assertEquals(0, wednesday.periods)
        assertEquals("Wed, 7 Jan: no class. Not editable in plan.", wednesday.contentDescription)
        assertEquals("66.67%", state.result.projectedPercentText)
        assertEquals("+66.67%", state.result.deltaText)
        assertEquals(
            "2 days attended · 1 day absent · 18 periods over 3 days",
            state.result.countsText,
        )
        assertEquals("Projected totals: 12 / 18 periods attended", state.result.projectedCountsText)
        assertEquals("8.33% short of the 75% target", state.result.outcomeText)
        assertEquals(PlanOutcomeTone.MISSED, state.result.outcomeTone)
    }

    // ---------------------------------------------------------------------------------------
    // No data, 100% target
    // ---------------------------------------------------------------------------------------

    @Test
    fun `no data yet still allows a hypothetical plan`() {
        val state = stateFor(
            semester = semester(),
            today = LocalDate.of(2026, 1, 5),
            planMarks = mapOf(
                LocalDate.of(2026, 1, 5) to PlanDayMark.ATTENDED,
                LocalDate.of(2026, 1, 6) to PlanDayMark.ABSENT,
            ),
        )
        assertEquals("No classes yet", state.hero.statusLabel)
        assertFalse(state.hero.hasData)
        assertEquals("Mark your first class to start planning.", state.hero.detail)
        assertEquals("0 / 0 periods attended", state.hero.attendedLine)
        assertEquals("50.00%", state.result.projectedPercentText)
        assertEquals("+50.00%", state.result.deltaText)
        assertEquals("25% short of the 75% target", state.result.outcomeText)
        assertEquals(PlanOutcomeTone.MISSED, state.result.outcomeTone)
        assertEquals("1 day attended · 1 day absent · 12 periods over 2 days", state.result.countsText)
    }

    @Test
    fun `a 100 percent target after an absence reports the shortfall`() {
        val state = stateFor(
            semester = semester(openingAttended = 9, openingConducted = 10, target = 100.0),
            today = LocalDate.of(2026, 1, 5),
            planMarks = mapOf(LocalDate.of(2026, 1, 5) to PlanDayMark.ATTENDED),
        )
        assertEquals("90.00%", state.hero.percentText)
        assertEquals("93.75%", state.result.projectedPercentText)
        assertEquals("+3.75%", state.result.deltaText)
        assertEquals("6.25% short of the 100% target", state.result.outcomeText)
        assertEquals(PlanOutcomeTone.MISSED, state.result.outcomeTone)
    }

    // ---------------------------------------------------------------------------------------
    // Target dialog
    // ---------------------------------------------------------------------------------------

    @Test
    fun `target dialog opens with the current target typed and its preset selected`() {
        val dialog = PlanStateFactory.targetDialog(semester(target = 75.0), "75")
        assertEquals("Semester 5", dialog.semesterName)
        assertEquals("For Semester 5 · currently 75%", dialog.subtitle)
        assertEquals("75", dialog.targetText)
        assertEquals("Enter 0 to 100. Decimals like 77.5 are fine.", dialog.helperText)
        assertEquals(
            listOf("60", "65", "70", "75", "80", "85", "90"),
            dialog.presets.map { it.valueText },
        )
        assertEquals(
            listOf("60%", "65%", "70%", "75%", "80%", "85%", "90%"),
            dialog.presets.map { it.label },
        )
        assertEquals(listOf(false, false, false, true, false, false, false), dialog.presets.map { it.selected })
        assertTrue(dialog.errors.isEmpty())
    }

    @Test
    fun `target dialog input updates presets and clears stale errors`() {
        val withError = PlanStateFactory.targetDialog(semester(target = 75.0), "abc", listOf("old error"))
        val updated = PlanStateFactory.targetDialogAfterInput(withError, "80")
        assertEquals("80", updated.targetText)
        assertTrue(updated.errors.isEmpty())
        assertEquals(
            listOf(false, false, false, false, true, false, false),
            updated.presets.map { it.selected },
        )
        val custom = PlanStateFactory.targetDialogAfterInput(updated, "77.5")
        assertTrue(custom.presets.none { it.selected })
    }

    @Test
    fun `parse target accepts decimals rounds to two places and rejects invalid input`() {
        assertEquals(TargetParseResult(80.0, null), PlanStateFactory.parseTargetInput("80"))
        assertEquals(TargetParseResult(77.5, null), PlanStateFactory.parseTargetInput("  77.5 "))
        assertEquals(TargetParseResult(77.46, null), PlanStateFactory.parseTargetInput("77.456"))
        assertEquals(TargetParseResult(0.0, null), PlanStateFactory.parseTargetInput("0"))
        assertEquals(TargetParseResult(100.0, null), PlanStateFactory.parseTargetInput("100"))

        assertEquals("Enter a target percentage.", PlanStateFactory.parseTargetInput("   ").error)
        assertNull(PlanStateFactory.parseTargetInput("   ").value)
        assertEquals("Use a number like 75 or 77.5.", PlanStateFactory.parseTargetInput("abc").error)
        assertEquals("Use a number like 75 or 77.5.", PlanStateFactory.parseTargetInput("NaN").error)
        assertEquals("Use a number like 75 or 77.5.", PlanStateFactory.parseTargetInput("Infinity").error)
        assertEquals("Target must be between 0 and 100.", PlanStateFactory.parseTargetInput("100.1").error)
        assertEquals("Target must be between 0 and 100.", PlanStateFactory.parseTargetInput("-5").error)
    }
}

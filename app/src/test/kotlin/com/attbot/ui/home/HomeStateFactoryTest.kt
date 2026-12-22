package com.attbot.ui.home

import com.attbot.core.designsystem.component.RobotMood
import com.attbot.core.designsystem.component.robotMoodFor
import com.attbot.data.sample.SampleAttendance
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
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
 * Verifies the Home presentation for the Phase 1 sample scenario and for the tricky states
 * (day-wise labels, no data, AMBER, 100% target, 0% target). All numbers come from the real
 * domain engine via [HomeStateFactory].
 */
class HomeStateFactoryTest {

    private val today: LocalDate = LocalDate.of(2026, 1, 12) // Monday
    private val now: Instant = Instant.parse("2026-01-12T08:00:00Z")

    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        // The UI formats dates with Locale.getDefault(); pin it so assertions on "Mon, 12 Jan" are stable.
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    private fun sampleState(): HomeUiState {
        val snapshot = SampleAttendance.snapshot(today, now)
        return HomeStateFactory.build(
            semester = snapshot.semester,
            timetable = snapshot.timetable,
            records = snapshot.records,
            enabledHolidayDates = snapshot.enabledHolidayDates,
            today = today,
            now = now,
            isSamplePreview = true,
        )
    }

    private fun testSemester(
        trackingMode: TrackingMode = TrackingMode.PERIOD_WISE,
        periodsPerDayDefault: Int = if (trackingMode == TrackingMode.DAY_WISE) 1 else 6,
        startDate: LocalDate = LocalDate.of(2026, 1, 5),
        endDate: LocalDate = LocalDate.of(2026, 1, 31),
        target: Double = 75.0,
        openingAttended: Int = 0,
        openingConducted: Int = 0,
    ): Semester = Semester(
        id = 1L,
        name = "Semester 5",
        startDate = startDate,
        endDate = endDate,
        isActive = true,
        trackingMode = trackingMode,
        periodsPerDayDefault = periodsPerDayDefault,
        usesWeeklyTimetable = false,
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
        records: List<com.attbot.domain.model.AttendanceRecord> = emptyList(),
        today: LocalDate = LocalDate.of(2026, 1, 5),
    ): HomeUiState = HomeStateFactory.build(
        semester = semester,
        timetable = null,
        records = records,
        enabledHolidayDates = emptySet(),
        today = today,
        now = now,
        isSamplePreview = true,
    )

    // ---------------------------------------------------------------------------------------
    // Sample preview scenario
    // ---------------------------------------------------------------------------------------

    @Test
    fun `sample snapshot has ten class days with eight full one partial and one absent`() {
        val snapshot = SampleAttendance.snapshot(today, now)
        assertEquals(10, snapshot.records.size)
        assertEquals(8, snapshot.records.count { !it.isPartial && it.periodsPresent == 6 })
        assertEquals(1, snapshot.records.count { it.isPartial && it.periodsPresent == 3 && it.periodsTotal == 6 })
        assertEquals(1, snapshot.records.count { it.status == com.attbot.domain.model.AttendanceStatus.ABSENT })
        // All sample records are strictly before today and on working days.
        assertTrue(snapshot.records.all { it.date.isBefore(today) })
        assertTrue(snapshot.records.all { it.date.dayOfWeek != DayOfWeek.SUNDAY })
        // 51 attended of 60 conducted = 85%.
        assertEquals(51, snapshot.records.sumOf { it.periodsPresent })
        assertEquals(60, snapshot.records.sumOf { it.periodsTotal })
    }

    @Test
    fun `sample home shows 85 percent green and the expected stats`() {
        val state = sampleState()
        assertEquals("Semester 5", state.semesterName)
        assertEquals("Period-wise · 6 periods/day", state.modeLabel)
        assertEquals("85.00%", state.percentText)
        assertEquals(85.0, state.percent, 0.0)
        assertEquals(75.0, state.targetPercent, 0.0)
        assertEquals("75%", state.targetText)
        assertEquals(com.attbot.domain.model.AttendanceLevel.GREEN, state.level)
        assertEquals("Safe", state.statusLabel)
        assertTrue(state.hasData)
        assertTrue(state.isSamplePreview)
        assertEquals("51 / 60 periods attended", state.attendedLine)
        assertEquals("Target 75% reached — nothing needed.", state.neededLine)
        assertTrue(state.isPeriodWise)
        assertTrue(state.todayConducted)
        assertTrue(state.today.enabled)
        assertEquals(6, state.todayScheduledPeriods)
        // Safe missable: (5100 - 4500) / 75 = 8 periods => 1 day + 2 periods at 6/day.
        assertEquals("Can still miss", state.canMiss.label)
        assertEquals("8 periods", state.canMiss.value)
        assertEquals("≈ 1 day + 2 periods", state.canMiss.caption)
        // Target already reached.
        assertEquals("To hit 75%", state.needed.label)
        assertEquals("0 periods", state.needed.value)
        assertEquals("Target reached — keep it up!", state.needed.caption)
        // Remaining and reachable messaging.
        assertTrue(state.remaining.value.endsWith(" class days"))
        assertTrue(state.remaining.caption.startsWith("Max possible "))
        assertTrue(state.remaining.caption.endsWith("%"))
        assertFalse(state.today.marked)
        assertEquals("How was today?", state.today.headline)
        assertEquals("Next up: today · 6 periods", state.today.detail)
        assertEquals("Monday, 12 January", state.todayLabel)
        assertEquals(RobotMood.CONFIDENT, state.robotMood)
    }

    @Test
    fun `robot mascot mood follows the percentage bands and stays curious without data`() {
        assertEquals(RobotMood.UNKNOWN, robotMoodFor(85.0, hasData = false))
        assertEquals(RobotMood.UNKNOWN, robotMoodFor(Double.NaN, hasData = true))
        assertEquals(RobotMood.GRAVE, robotMoodFor(0.0, hasData = true))
        assertEquals(RobotMood.GRAVE, robotMoodFor(19.99, hasData = true))
        assertEquals(RobotMood.SPOOKY, robotMoodFor(20.0, hasData = true))
        assertEquals(RobotMood.SPOOKY, robotMoodFor(39.99, hasData = true))
        assertEquals(RobotMood.SCARED, robotMoodFor(40.0, hasData = true))
        assertEquals(RobotMood.SCARED, robotMoodFor(59.99, hasData = true))
        assertEquals(RobotMood.NERVOUS, robotMoodFor(60.0, hasData = true))
        assertEquals(RobotMood.NERVOUS, robotMoodFor(69.99, hasData = true))
        assertEquals(RobotMood.ALMOST, robotMoodFor(70.0, hasData = true))
        assertEquals(RobotMood.ALMOST, robotMoodFor(74.99, hasData = true))
        assertEquals(RobotMood.CONFIDENT, robotMoodFor(75.0, hasData = true))
        assertEquals(RobotMood.CONFIDENT, robotMoodFor(89.99, hasData = true))
        assertEquals(RobotMood.BEACH, robotMoodFor(90.0, hasData = true))
        assertEquals(RobotMood.BEACH, robotMoodFor(100.0, hasData = true))
        // Empty state has no percentage yet, so the mascot is curious rather than spooky.
        assertEquals(RobotMood.UNKNOWN, stateFor(testSemester()).robotMood)
        // The 50% day-wise state in the next test falls in the scared band.
        val dayWise = stateFor(
            testSemester(trackingMode = TrackingMode.DAY_WISE),
            records = listOf(
                AttendanceRecord.present(1L, LocalDate.of(2026, 1, 5), 1, 1, now),
                AttendanceRecord.absent(1L, LocalDate.of(2026, 1, 6), 1, now),
            ),
            today = LocalDate.of(2026, 1, 7),
        )
        assertEquals(RobotMood.SCARED, dayWise.robotMood)
    }

    @Test
    fun `sample what-if projects attending and missing the next six periods`() {
        val whatIf = sampleState().whatIf
        assertEquals("What if... the next 6 periods?", whatIf.title)
        assertEquals("If you attend", whatIf.attendLabel)
        // 51+6=57 of 66 = 86.3636% -> 86.36; delta = 86.36 - 85.00 = +1.36
        assertEquals("86.36%", whatIf.attendPercentText)
        assertEquals("+1.36%", whatIf.attendDeltaText)
        assertEquals(DeltaTone.GAIN, whatIf.attendDeltaTone)
        assertEquals("If you miss", whatIf.missLabel)
        // 51 of 66 = 77.2727% -> 77.27; delta = 77.27 - 85.00 = -7.73
        assertEquals("77.27%", whatIf.missPercentText)
        assertEquals("-7.73%", whatIf.missDeltaText)
        assertEquals(DeltaTone.LOSS, whatIf.missDeltaTone)
    }

    @Test
    fun `sample state is independent of the day of the week`() {
        // Run the sample builder for every weekday of a full week; the percentages must hold.
        for (offset in 0L..6L) {
            val day = LocalDate.of(2026, 1, 12).plusDays(offset)
            val snapshot = SampleAttendance.snapshot(day, now)
            val state = HomeStateFactory.build(
                snapshot.semester, snapshot.timetable, snapshot.records, snapshot.enabledHolidayDates, day, now, true,
            )
            assertEquals("day=$day", 10, snapshot.records.size)
            assertEquals("day=$day", "85.00%", state.percentText)
            assertEquals("day=$day", "Safe", state.statusLabel)
            assertEquals("day=$day", "8 periods", state.canMiss.value)
        }
    }

    @Test
    fun `sample starting on a monday with sunday-today still shows the same totals`() {
        // 2026-01-11 is a Sunday: the sample's 10 most recent class days still exist before it.
        val sunday = LocalDate.of(2026, 1, 11)
        val snapshot = SampleAttendance.snapshot(sunday, now)
        val state = HomeStateFactory.build(
            snapshot.semester, snapshot.timetable, snapshot.records, snapshot.enabledHolidayDates, sunday, now, true,
        )
        assertEquals("85.00%", state.percentText)
        assertEquals("No classes today — enjoy the break.", state.today.headline)
        assertEquals("Next class: Mon, 12 Jan · 6 periods", state.today.detail)
        assertFalse(state.today.enabled)
        assertFalse(state.today.marked)
    }

    // ---------------------------------------------------------------------------------------
    // Day-wise labels
    // ---------------------------------------------------------------------------------------

    @Test
    fun `day-wise mode labels everything in days`() {
        val semester = testSemester(trackingMode = TrackingMode.DAY_WISE)
        val records = listOf(
            com.attbot.domain.model.AttendanceRecord.present(1, LocalDate.of(2026, 1, 5), 1, 1, now),
            com.attbot.domain.model.AttendanceRecord.absent(1, LocalDate.of(2026, 1, 6), 1, now),
        )
        val state = stateFor(semester, records, today = LocalDate.of(2026, 1, 7))
        assertEquals("Day-wise · counted in days", state.modeLabel)
        assertEquals("50.00%", state.percentText)
        assertEquals("Below target", state.statusLabel)
        // Need (75*2 - 100) / 25 = 2 days.
        assertEquals("To hit 75%", state.needed.label)
        assertEquals("2 days", state.needed.value)
        assertEquals("≈ 2 class days if you attend them", state.needed.caption)
        assertEquals("0 days", state.canMiss.value)
        assertEquals("You're below target — attend the next class", state.canMiss.caption)
        assertEquals("How was today?", state.today.headline)
        assertEquals("Next up: today · 1 day", state.today.detail)
        assertEquals("What if... the next 1 day?", state.whatIf.title)
    }

    // ---------------------------------------------------------------------------------------
    // Edge states
    // ---------------------------------------------------------------------------------------

    @Test
    fun `no conducted periods shows the empty state copy`() {
        val state = stateFor(testSemester())
        assertFalse(state.hasData)
        assertEquals("No classes yet", state.statusLabel)
        assertEquals("0.00%", state.percentText)
        assertEquals("1 period", state.needed.value)
        assertEquals("100.00%", state.whatIf.attendPercentText)
        assertEquals("+100.00%", state.whatIf.attendDeltaText)
        assertEquals(DeltaTone.GAIN, state.whatIf.attendDeltaTone)
        assertEquals("0.00%", state.whatIf.missPercentText)
        assertEquals("0.00%", state.whatIf.missDeltaText)
        assertEquals(DeltaTone.NEUTRAL, state.whatIf.missDeltaTone)
    }

    @Test
    fun `amber standing at exact target is labelled on the edge`() {
        val state = stateFor(testSemester(openingAttended = 30, openingConducted = 40))
        assertEquals("75.00%", state.percentText)
        assertEquals(com.attbot.domain.model.AttendanceLevel.AMBER, state.level)
        assertEquals("At risk", state.statusLabel)
        // Target exactly at 75% with 30/40: nothing needed, nothing missable.
        assertEquals("Target 75% reached — nothing needed.", state.neededLine)
        assertEquals("0 periods", state.canMiss.value)
        assertEquals("No buffer left — don't miss the next one", state.canMiss.caption)
    }

    @Test
    fun `red standing below target explains the deficit`() {
        val state = stateFor(testSemester(openingAttended = 28, openingConducted = 40))
        assertEquals("70.00%", state.percentText)
        assertEquals("Below target", state.statusLabel)
        // (75*40 - 2800) / 25 = 8 periods => 1 day + 2 periods.
        assertEquals("8 periods", state.needed.value)
        assertEquals("≈ 2 class days if you attend them (≈ 1 day + 2 periods)", state.needed.caption)
        assertEquals("0 periods", state.canMiss.value)
        assertEquals("You're below target — attend the next class", state.canMiss.caption)
    }

    @Test
    fun `target one hundred after an absence is shown as out of reach`() {
        val state = stateFor(testSemester(target = 100.0, openingAttended = 7, openingConducted = 8))
        assertEquals("87.50%", state.percentText)
        assertEquals("Below target", state.statusLabel)
        assertEquals("To hit 100%", state.needed.label)
        assertEquals("Out of reach", state.needed.value)
        assertEquals("Past absences keep you below 100%", state.needed.caption)
        assertEquals("0 periods", state.canMiss.value)
    }

    @Test
    fun `target zero is always on track and missable is unlimited`() {
        val state = stateFor(testSemester(target = 0.0))
        assertEquals("0%", state.targetText)
        // Nothing has been conducted yet, so the empty-state label wins over "On track".
        assertEquals("No classes yet", state.statusLabel)
        assertEquals(com.attbot.domain.model.AttendanceLevel.GREEN, state.level)
        assertEquals("To hit 0%", state.needed.label)
        assertEquals("0 periods", state.needed.value)
        assertEquals("Unlimited", state.canMiss.value)
        assertEquals("Target is 0% — miss as much as you like", state.canMiss.caption)
    }

    @Test
    fun `unreachable target shows the best possible outcome in the message`() {
        // 10/30 = 33.33%, today Jan 26 => 6 class days (36 periods) remain; need 50 > 36.
        val state = stateFor(
            testSemester(openingAttended = 10, openingConducted = 30),
            today = LocalDate.of(2026, 1, 26),
        )
        assertEquals("33.33%", state.percentText)
        assertEquals("50 periods", state.needed.value)
        assertTrue(state.needed.caption.startsWith("More than the 36 periods left"))
        assertEquals("6 class days", state.remaining.value)
        assertEquals("Max possible 69.70%", state.remaining.caption)
    }

    @Test
    fun `semester not started and ended produce clear today copy`() {
        val before = stateFor(testSemester(), today = LocalDate.of(2026, 1, 1))
        assertEquals("Semester starts Mon, 5 Jan — no classes yet.", before.today.headline)
        assertEquals("Next class: Mon, 5 Jan · 6 periods", before.today.detail)
        assertFalse(before.today.enabled)

        val after = stateFor(testSemester(openingAttended = 33, openingConducted = 40), today = LocalDate.of(2026, 2, 5))
        assertEquals("Semester ended Sat, 31 Jan.", after.today.headline)
        assertEquals("No classes left this semester", after.today.detail)
        assertFalse(after.today.enabled)
        assertEquals("0 class days", after.remaining.value)
        assertEquals("82.50%", after.percentText)
    }

    @Test
    fun `marked today shows the status in the today card and unmarked asks the question`() {
        val today = LocalDate.of(2026, 1, 6) // Tuesday, conducted
        val present = stateFor(
            testSemester(),
            records = listOf(AttendanceRecord.present(1L, today, 6, 6, now)),
            today = today,
        )
        assertTrue(present.today.marked)
        assertTrue(present.today.enabled)
        assertEquals("You marked today present.", present.today.headline)
        assertEquals("Next class: Wed, 7 Jan · 6 periods", present.today.detail)

        val partial = stateFor(
            testSemester(),
            records = listOf(AttendanceRecord.present(1L, today, 6, 4, now)),
            today = today,
        )
        assertTrue(partial.today.marked)
        assertEquals("You marked today present.", partial.today.headline)

        val absent = stateFor(
            testSemester(),
            records = listOf(AttendanceRecord.absent(1L, today, 6, now)),
            today = today,
        )
        assertTrue(absent.today.marked)
        assertEquals("You marked today absent.", absent.today.headline)

        // A record on a different day does not count as today being marked: still asks.
        val otherDay = stateFor(
            testSemester(),
            records = listOf(AttendanceRecord.present(1L, today.minusDays(1), 6, 6, now)),
            today = today,
        )
        assertFalse(otherDay.today.marked)
        assertTrue(otherDay.today.enabled)
        assertEquals("How was today?", otherDay.today.headline)
    }

    @Test
    fun `already included choice appears only with opening conducted totals`() {
        val day = LocalDate.of(2026, 1, 12) // Monday, conducted
        val withoutOpening = stateFor(testSemester(), today = day)
        assertTrue(withoutOpening.today.enabled)
        assertFalse(withoutOpening.today.marked)
        assertFalse(withoutOpening.today.canMarkAlreadyIncluded)
        assertFalse(withoutOpening.today.isAlreadyIncluded)

        val withOpening = stateFor(
            testSemester(openingAttended = 10, openingConducted = 20),
            today = day,
        )
        assertTrue(withOpening.today.canMarkAlreadyIncluded)
        assertFalse(withOpening.today.isAlreadyIncluded)
        assertFalse(withOpening.today.marked)
        assertEquals("How was today?", withOpening.today.headline)
        // The option is not offered on a non-conducted day even with opening totals.
        val sunday = stateFor(
            testSemester(openingAttended = 10, openingConducted = 20),
            today = LocalDate.of(2026, 1, 11),
        )
        assertFalse(sunday.today.canMarkAlreadyIncluded)
    }

    @Test
    fun `already included marker marks today without changing totals and skips to next class`() {
        val day = LocalDate.of(2026, 1, 12) // Monday, conducted
        val semester = testSemester(openingAttended = 10, openingConducted = 20)
        val state = stateFor(
            semester,
            records = listOf(AttendanceRecord.alreadyIncluded(1L, day, now)),
            today = day,
        )
        assertTrue(state.today.enabled)
        assertTrue(state.today.marked)
        assertTrue(state.today.isAlreadyIncluded)
        assertFalse(state.today.canMarkAlreadyIncluded)
        assertEquals("Already included in your opening totals.", state.today.headline)
        assertEquals("Next class: Tue, 13 Jan · 6 periods", state.today.detail)
        // Opening totals stay untouched: the marker carries no counted periods.
        assertEquals("50.00%", state.percentText)
        assertEquals("10 / 20 periods attended", state.attendedLine)
        assertEquals("0 periods", state.canMiss.value)

        // A leftover marker on a non-conducted day is inert.
        val sunday = LocalDate.of(2026, 1, 11)
        val inert = stateFor(
            semester,
            records = listOf(AttendanceRecord.alreadyIncluded(1L, sunday, now)),
            today = sunday,
        )
        assertFalse(inert.today.enabled)
        assertFalse(inert.today.marked)
        assertFalse(inert.today.isAlreadyIncluded)
        assertEquals("No classes today — enjoy the break.", inert.today.headline)
    }
}

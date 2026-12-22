package com.attbot.ui.calendar

import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidayType
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * CalendarViewModel + real in-memory Room tests: month navigation, selection, present/absent
 * marking, partial editor prefill/save, holiday/no-class overrides, clear, future/holiday guards
 * and summary-cache refresh rules.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CalendarViewModelTest {

    private val today = LocalDate.of(2026, 1, 12) // Monday
    private val now = Instant.parse("2026-01-12T08:00:00Z")
    private val clock = FixedTimeProvider(today, now)
    private lateinit var graph: TestGraph
    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        Dispatchers.setMain(Dispatchers.Unconfined)
        graph = TestGraph(clock)
    }

    @After
    fun tearDown() {
        graph.close()
        Dispatchers.resetMain()
        Locale.setDefault(previousLocale)
    }

    private fun createSemester(
        mode: TrackingMode = TrackingMode.PERIOD_WISE,
        periodsPerDay: Int = if (mode == TrackingMode.DAY_WISE) 1 else 6,
        start: LocalDate = LocalDate.of(2026, 1, 5),
        end: LocalDate = LocalDate.of(2026, 1, 31),
        openingAttended: Int = 0,
        openingConducted: Int = 0,
    ): Long = runBlocking {
        graph.semesterRepository.createActiveSemester(
            Semester(
                id = 0L,
                name = "Semester 5",
                startDate = start,
                endDate = end,
                isActive = true,
                trackingMode = mode,
                periodsPerDayDefault = periodsPerDay,
                usesWeeklyTimetable = false,
                targetPercentage = 75.0,
                workingDays = setOf(
                    DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
                ),
                createdAt = now,
                openingAttendedPeriods = openingAttended,
                openingConductedPeriods = openingConducted,
            ),
        )
    }

    private suspend fun CalendarViewModel.awaitState(
        predicate: (CalendarUiState) -> Boolean,
    ): CalendarUiState = withTimeout(5_000) { uiState.filterNotNull().first(predicate) }

    private suspend fun CalendarViewModel.awaitEdit(): com.attbot.ui.home.EditTodayUiState =
        withTimeout(5_000) { editState.filterNotNull().first() }

    private suspend fun awaitSummary(
        semesterId: Long,
        predicate: (com.attbot.domain.model.AttendanceSummary) -> Boolean,
    ): com.attbot.domain.model.AttendanceSummary = withTimeout(5_000) {
        while (true) {
            val summary = graph.attendanceRepository.getSummary(semesterId)
            if (summary != null && predicate(summary)) return@withTimeout summary
            delay(10)
        }
        @Suppress("UNREACHABLE_CODE")
        error("unreachable")
    }

    @Test
    fun `marks selected day present and absent and updates the cached summary`() = runBlocking {
        val semesterId = createSemester()
        val vm = graph.calendarViewModel()
        val initial = vm.awaitState { true }
        assertEquals(today, initial.selectedDay.date)
        assertEquals("Unmarked", initial.selectedDay.badge)
        assertEquals("6 periods scheduled", initial.selectedDay.headline)
        assertFalse(initial.selectedDay.isMarked)
        assertTrue(initial.selectedDay.canMarkAttendance)

        vm.markSelectedPresent()
        val present = vm.awaitState { it.selectedDay.tone == CalendarTone.PRESENT }
        assertEquals("Present", present.selectedDay.badge)
        assertEquals("Present · all 6 periods attended", present.selectedDay.headline)
        assertTrue(present.selectedDay.isMarked)
        assertTrue(present.selectedDay.canClear)
        val record = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.PRESENT, record.status)
        assertEquals(6, record.periodsPresent)
        assertEquals(6, record.periodsTotal)
        val summary = awaitSummary(semesterId) { it.conductedPeriods == 6 }
        assertEquals(6, summary.attendedPeriods)
        assertEquals(100.0, summary.attendancePercent, 0.0)

        vm.markSelectedAbsent()
        val absent = vm.awaitState { it.selectedDay.tone == CalendarTone.ABSENT }
        assertEquals("Absent", absent.selectedDay.badge)
        assertEquals("Absent · 0 of 6 periods attended", absent.selectedDay.headline)
        val absentRecord = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.ABSENT, absentRecord.status)
        assertEquals(0, absentRecord.periodsPresent)
        assertEquals(6, absentRecord.periodsTotal)
        val absentSummary = awaitSummary(semesterId) { it.attendedPeriods == 0 }
        assertEquals(6, absentSummary.conductedPeriods)
    }

    @Test
    fun `partial editor prefills saves selections and treats zero as absent`() = runBlocking {
        val semesterId = createSemester()
        val vm = graph.calendarViewModel()
        vm.awaitState { true }

        // Out-of-range toggles before opening are ignored and openEditor prefill is all selected.
        vm.toggleEditPeriod(1)
        assertNull(vm.editState.value)
        vm.openEditor()
        val first = vm.awaitEdit()
        assertEquals(6, first.totalPeriods)
        assertEquals((1..6).toSet(), first.selectedPeriods)
        assertEquals("Mon, 12 Jan 2026", first.dateLabel)
        assertTrue(first.isPeriodWise)
        assertFalse(first.isExisting)

        vm.toggleEditPeriod(6)
        vm.toggleEditPeriod(5)
        vm.toggleEditPeriod(0) // ignored
        vm.toggleEditPeriod(7) // ignored
        assertEquals((1..4).toSet(), vm.editState.value!!.selectedPeriods)
        vm.saveEdit()
        assertNull(vm.editState.value)

        val partial = vm.awaitState { it.selectedDay.badge == "Present · partial" }
        assertEquals("Present · 4 of 6 periods attended", partial.selectedDay.headline)
        val record = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.PRESENT, record.status)
        assertEquals(4, record.periodsPresent)
        assertEquals(6, record.periodsTotal)
        assertTrue(record.isPartial)
        val summary = awaitSummary(semesterId) { it.attendedPeriods == 4 }
        assertEquals(6, summary.conductedPeriods)

        // Reopening a partial PRESENT prefills exactly the saved attended periods.
        vm.openEditor()
        val reopened = vm.awaitEdit()
        assertEquals((1..4).toSet(), reopened.selectedPeriods)
        assertTrue(reopened.isExisting)

        // Saving with no periods selected stores an ABSENT record.
        vm.clearEditPeriods()
        assertEquals(emptySet<Int>(), vm.editState.value!!.selectedPeriods)
        vm.saveEdit()
        vm.awaitState { it.selectedDay.tone == CalendarTone.ABSENT }
        val absent = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.ABSENT, absent.status)
        assertEquals(0, absent.periodsPresent)
        assertEquals(6, absent.periodsTotal)

        // An ABSENT record opens with nothing selected; selecting 5 of 6 makes a partial present.
        vm.openEditor()
        val fromAbsent = vm.awaitEdit()
        assertEquals(emptySet<Int>(), fromAbsent.selectedPeriods)
        assertTrue(fromAbsent.isExisting)
        vm.selectAllEditPeriods()
        assertEquals((1..6).toSet(), vm.editState.value!!.selectedPeriods)
        vm.toggleEditPeriod(3)
        vm.saveEdit()
        vm.awaitState { it.selectedDay.headline == "Present · 5 of 6 periods attended" }
        val fiveOfSix = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(5, fiveOfSix.periodsPresent)
        assertEquals(6, fiveOfSix.periodsTotal)

        // Dismissing an editor leaves the saved record untouched.
        vm.openEditor()
        vm.awaitEdit()
        vm.toggleEditPeriod(1)
        vm.dismissEdit()
        assertNull(vm.editState.value)
        assertEquals(fiveOfSix, graph.attendanceRepository.getRecord(semesterId, today))
    }

    @Test
    fun `day wise semester edits the single present chip`() = runBlocking {
        val semesterId = createSemester(mode = TrackingMode.DAY_WISE)
        val vm = graph.calendarViewModel()
        val initial = vm.awaitState { true }
        assertEquals("1 class day scheduled", initial.selectedDay.headline)

        vm.openEditor()
        val edit = vm.awaitEdit()
        assertFalse(edit.isPeriodWise)
        assertEquals(1, edit.totalPeriods)
        assertEquals(setOf(1), edit.selectedPeriods)
        vm.toggleEditPeriod(1)
        assertEquals(emptySet<Int>(), vm.editState.value!!.selectedPeriods)
        assertEquals("Absent for the day", vm.editState.value!!.summaryText)
        vm.saveEdit()

        val absent = vm.awaitState { it.selectedDay.tone == CalendarTone.ABSENT }
        assertEquals("Absent for the day", absent.selectedDay.headline)
        val record = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.ABSENT, record.status)
        assertEquals(0, record.periodsPresent)
        assertEquals(1, record.periodsTotal)

        vm.markSelectedPresent()
        val present = vm.awaitState { it.selectedDay.tone == CalendarTone.PRESENT }
        assertEquals("Present for the day", present.selectedDay.headline)
        val marked = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.PRESENT, marked.status)
        assertEquals(1, marked.periodsPresent)
        val summary = awaitSummary(semesterId) { it.attendedPeriods == 1 }
        assertEquals(1, summary.conductedPeriods)
    }

    @Test
    fun `future days cannot be marked or edited but support overrides and clear`() = runBlocking {
        val semesterId = createSemester()
        val future = LocalDate.of(2026, 1, 13)
        val vm = graph.calendarViewModel()
        vm.awaitState { true }
        vm.selectDate(future)
        val futureState = vm.awaitState { it.selectedDay.date == future }
        assertTrue(futureState.selectedDay.isFuture)
        assertFalse(futureState.selectedDay.canMarkAttendance)
        assertFalse(futureState.selectedDay.canEditPeriods)
        assertTrue(futureState.selectedDay.canOverrideNoClass)
        assertTrue(futureState.selectedDay.canOverrideHoliday)

        vm.markSelectedPresent()
        vm.openEditor()
        delay(200)
        assertNull(graph.attendanceRepository.getRecord(semesterId, future))
        assertNull(vm.editState.value)
        assertEquals(0, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)

        // Remaining class days from Mon 12 Jan to Sat 31 Jan = 18 (no holidays seeded in this graph).
        assertEquals(18, graph.attendanceRepository.getSummary(semesterId)!!.remainingWorkingDays)

        vm.applyNoClassOverride()
        val noClass = vm.awaitState { it.selectedDay.tone == CalendarTone.NO_CLASS }
        assertEquals("No class override", noClass.selectedDay.badge)
        assertEquals(AttendanceStatus.NO_CLASS, graph.attendanceRepository.getRecord(semesterId, future)!!.status)
        assertEquals(17, awaitSummary(semesterId) { it.remainingWorkingDays == 17 }.remainingWorkingDays)

        // Holiday override replaces the no-class override; a holiday day remains uncounted.
        vm.applyHolidayOverride()
        val holiday = vm.awaitState { it.selectedDay.badge == "Holiday override" }
        assertEquals(CalendarTone.HOLIDAY, holiday.selectedDay.tone)
        assertEquals(AttendanceStatus.HOLIDAY, graph.attendanceRepository.getRecord(semesterId, future)!!.status)
        assertEquals(17, graph.attendanceRepository.getSummary(semesterId)!!.remainingWorkingDays)

        // Clearing removes the override and restores the scheduled class day.
        vm.clearSelectedDay()
        val restored = vm.awaitState { it.selectedDay.tone == CalendarTone.UNMARKED }
        assertEquals("6 periods scheduled", restored.selectedDay.headline)
        assertNull(graph.attendanceRepository.getRecord(semesterId, future))
        assertEquals(18, awaitSummary(semesterId) { it.remainingWorkingDays == 18 }.remainingWorkingDays)

        // On today, a present mark replaced by a holiday override drops out of the totals.
        vm.goToToday()
        vm.awaitState { it.selectedDay.date == today }
        vm.markSelectedPresent()
        vm.awaitState { it.selectedDay.tone == CalendarTone.PRESENT }
        assertEquals(6, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)

        vm.applyHolidayOverride()
        vm.awaitState { it.selectedDay.badge == "Holiday override" }
        val afterOverride = awaitSummary(semesterId) { it.conductedPeriods == 0 }
        assertEquals(0, afterOverride.attendedPeriods)
        assertEquals(AttendanceStatus.HOLIDAY, graph.attendanceRepository.getRecord(semesterId, today)!!.status)

        vm.clearSelectedDay()
        vm.awaitState { it.selectedDay.tone == CalendarTone.UNMARKED }
        assertNull(graph.attendanceRepository.getRecord(semesterId, today))
    }

    @Test
    fun `enabled holiday date cannot be marked until the holiday is turned off`() = runBlocking {
        val semesterId = createSemester()
        val holidayDate = LocalDate.of(2026, 1, 9) // Friday, past
        graph.holidayRepository.upsertHoliday(
            Holiday(
                id = "test-national-2026-01-09",
                date = holidayDate,
                name = "Test Holiday",
                type = HolidayType.NATIONAL,
            ),
        )
        val vm = graph.calendarViewModel()
        vm.awaitState { true }
        vm.selectDate(holidayDate)
        val holiday = vm.awaitState {
            it.selectedDay.date == holidayDate && it.selectedDay.tone == CalendarTone.HOLIDAY
        }
        assertEquals("Test Holiday", holiday.selectedDay.headline)
        assertFalse(holiday.selectedDay.canMarkAttendance)
        assertFalse(holiday.selectedDay.canOverrideHoliday)
        assertFalse(holiday.selectedDay.canOverrideNoClass)

        vm.markSelectedPresent()
        vm.openEditor()
        vm.applyHolidayOverride()
        vm.applyNoClassOverride()
        delay(200)
        assertNull(graph.attendanceRepository.getRecord(semesterId, holidayDate))
        assertNull(vm.editState.value)
        assertEquals(0, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)

        graph.holidayRepository.setHolidayEnabled("test-national-2026-01-09", false)
        val reenabled = vm.awaitState { it.selectedDay.tone == CalendarTone.UNMARKED }
        assertTrue(reenabled.selectedDay.canMarkAttendance)
        assertTrue(reenabled.selectedDay.canEditPeriods)

        vm.markSelectedPresent()
        val present = vm.awaitState { it.selectedDay.tone == CalendarTone.PRESENT }
        assertEquals("Present", present.selectedDay.badge)
        val summary = awaitSummary(semesterId) { it.conductedPeriods == 6 }
        assertEquals(6, summary.attendedPeriods)
    }

    @Test
    fun `already included day cannot be overwritten until cleared and overrides still replace it`() = runBlocking {
        val semesterId = createSemester(openingAttended = 10, openingConducted = 20)
        graph.attendanceRepository.saveRecord(AttendanceRecord.alreadyIncluded(semesterId, today, now))
        val vm = graph.calendarViewModel()
        val included = vm.awaitState { it.selectedDay.tone == CalendarTone.ALREADY_INCLUDED }
        assertEquals("Already included", included.selectedDay.badge)
        assertEquals("In your opening totals", included.selectedDay.headline)
        assertEquals(CalendarTone.ALREADY_INCLUDED, included.days.first { it.date == today }.tone)
        assertFalse(included.selectedDay.isMarked)
        assertTrue(included.selectedDay.isAlreadyIncluded)
        assertFalse(included.selectedDay.canMarkAttendance)
        assertFalse(included.selectedDay.canEditPeriods)
        assertTrue(included.selectedDay.canClear)
        assertTrue(included.selectedDay.canOverrideNoClass)
        assertTrue(included.selectedDay.canOverrideHoliday)

        // Present/Absent/Edit are refused while the marker is present.
        vm.markSelectedPresent()
        vm.markSelectedAbsent()
        vm.openEditor()
        delay(200)
        assertNull(vm.editState.value)
        val kept = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.ALREADY_INCLUDED, kept.status)
        assertEquals(0, kept.periodsPresent)
        assertEquals(0, kept.periodsTotal)
        // Opening totals do not move.
        val summary = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(10, summary.attendedPeriods)
        assertEquals(20, summary.conductedPeriods)

        // Holiday and No class overrides still replace the marker like any other record.
        vm.applyHolidayOverride()
        vm.awaitState { it.selectedDay.tone == CalendarTone.HOLIDAY }
        assertEquals(
            AttendanceStatus.HOLIDAY,
            graph.attendanceRepository.getRecord(semesterId, today)!!.status,
        )
        graph.attendanceRepository.saveRecord(AttendanceRecord.alreadyIncluded(semesterId, today, now))
        vm.awaitState { it.selectedDay.tone == CalendarTone.ALREADY_INCLUDED }
        vm.applyNoClassOverride()
        vm.awaitState { it.selectedDay.tone == CalendarTone.NO_CLASS }
        assertEquals(
            AttendanceStatus.NO_CLASS,
            graph.attendanceRepository.getRecord(semesterId, today)!!.status,
        )

        // Clear removes the marker; only then can the day be marked Present.
        graph.attendanceRepository.saveRecord(AttendanceRecord.alreadyIncluded(semesterId, today, now))
        vm.awaitState { it.selectedDay.tone == CalendarTone.ALREADY_INCLUDED }
        vm.clearSelectedDay()
        vm.awaitState { it.selectedDay.tone == CalendarTone.UNMARKED }
        assertNull(graph.attendanceRepository.getRecord(semesterId, today))
        vm.markSelectedPresent()
        val present = vm.awaitState { it.selectedDay.tone == CalendarTone.PRESENT }
        assertEquals("Present", present.selectedDay.badge)
        assertEquals(
            AttendanceStatus.PRESENT,
            graph.attendanceRepository.getRecord(semesterId, today)!!.status,
        )
    }

    @Test
    fun `stale calendar edit save cannot overwrite a freshly saved already included marker`() = runBlocking {
        val semesterId = createSemester(openingAttended = 10, openingConducted = 20)
        val vm = graph.calendarViewModel()
        vm.awaitState { it.selectedDay.date == today }
        vm.openEditor()
        vm.awaitEdit()

        // The marker appears while the edit dialog is still open (e.g. marked from Home/widget).
        graph.attendanceRepository.saveRecord(AttendanceRecord.alreadyIncluded(semesterId, today, now))
        vm.saveEdit()
        delay(200)
        assertNull(vm.editState.value)
        val stored = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.ALREADY_INCLUDED, stored.status)
        assertEquals(10, graph.attendanceRepository.getSummary(semesterId)!!.attendedPeriods)
        assertEquals(20, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)
    }

    @Test
    fun `month navigation clamps selected date and go to today resets both`() = runBlocking {
        createSemester()
        val vm = graph.calendarViewModel()
        vm.awaitState { true }

        vm.nextMonth()
        val february = vm.awaitState { it.month == YearMonth.of(2026, 2) }
        assertEquals("February 2026", february.monthLabel)
        assertEquals(LocalDate.of(2026, 2, 12), february.selectedDay.date)

        vm.selectDate(LocalDate.of(2026, 1, 31))
        vm.awaitState { it.selectedDay.date == LocalDate.of(2026, 1, 31) && it.month == YearMonth.of(2026, 1) }
        vm.nextMonth()
        val clampedFeb = vm.awaitState {
            it.month == YearMonth.of(2026, 2) && it.selectedDay.date == LocalDate.of(2026, 2, 28)
        }
        assertEquals(28, clampedFeb.selectedDay.date.dayOfMonth)

        vm.nextMonth()
        vm.awaitState { it.month == YearMonth.of(2026, 3) && it.selectedDay.date == LocalDate.of(2026, 3, 28) }
        vm.previousMonth()
        vm.awaitState { it.month == YearMonth.of(2026, 2) && it.selectedDay.date == LocalDate.of(2026, 2, 28) }

        // Selecting a date in another month moves the visible month to contain it.
        vm.selectDate(LocalDate.of(2026, 3, 31))
        vm.awaitState { it.month == YearMonth.of(2026, 3) && it.selectedDay.date == LocalDate.of(2026, 3, 31) }
        vm.previousMonth()
        vm.awaitState { it.month == YearMonth.of(2026, 2) && it.selectedDay.date == LocalDate.of(2026, 2, 28) }

        vm.goToToday()
        val back = vm.awaitState {
            it.month == YearMonth.of(2026, 1) && it.selectedDay.date == today
        }
        assertEquals("January 2026", back.monthLabel)
    }

    @Test
    fun `refresh rereads today and recomputes the cached summary`() = runBlocking {
        val semesterId = createSemester()
        val vm = graph.calendarViewModel()
        val initial = vm.awaitState { true }
        assertTrue(initial.selectedDay.detail.startsWith("Today ·"))

        val nextDay = LocalDate.of(2026, 1, 13)
        val newNow = Instant.parse("2026-01-13T09:00:00Z")
        clock.fixedToday = nextDay
        clock.fixedNow = newNow
        vm.refresh()

        // Today moved past the selected date, so Jan 12 is now a past unmarked class day.
        val after = vm.awaitState { it.selectedDay.detail.startsWith("Tap Present") }
        assertFalse(after.selectedDay.isFuture)
        assertEquals(today, after.selectedDay.date)

        val summary = awaitSummary(semesterId) { it.lastComputed == newNow }
        assertEquals(nextDay, summary.today)
        // Remaining class days from Tue 13 Jan to Sat 31 Jan = 17.
        assertEquals(17, summary.remainingWorkingDays)
    }

    @Test
    fun `no active semester yields no state and actions are safe no-ops`() = runBlocking {
        val vm = graph.calendarViewModel()
        delay(150)
        assertNull(vm.uiState.value)

        vm.markSelectedPresent()
        vm.markSelectedAbsent()
        vm.openEditor()
        vm.applyHolidayOverride()
        vm.applyNoClassOverride()
        vm.clearSelectedDay()
        vm.refresh()
        vm.nextMonth()
        vm.previousMonth()
        vm.goToToday()
        delay(150)
        assertNull(vm.uiState.value)
        assertNull(vm.editState.value)
    }
}

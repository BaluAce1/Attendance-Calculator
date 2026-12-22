package com.attbot.ui.home

import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ViewModel + real in-memory Room tests for real Home marking:
 * mark present/absent updates the gauge and stats, partial marking via the edit overlay,
 * undo restores the previous record, and non-conducted days cannot be marked.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeViewModelTest {

    private val today = LocalDate.of(2026, 1, 12) // Monday
    private val now = Instant.parse("2026-01-12T08:00:00Z")
    private val clock = FixedTimeProvider(today, now)
    private lateinit var graph: TestGraph

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        graph = TestGraph(clock)
    }

    @After
    fun tearDown() {
        graph.close()
        Dispatchers.resetMain()
    }

    private fun createSemester(
        mode: TrackingMode = TrackingMode.PERIOD_WISE,
        periodsPerDay: Int = 6,
        openingAttended: Int = 0,
        openingConducted: Int = 0,
        target: Double = 75.0,
        start: LocalDate = LocalDate.of(2026, 1, 5),
        end: LocalDate = LocalDate.of(2026, 1, 31),
        targetGraph: TestGraph = graph,
    ): Long = runBlocking {
        targetGraph.semesterRepository.createActiveSemester(
            Semester(
                id = 0,
                name = "Semester 5",
                startDate = start,
                endDate = end,
                isActive = true,
                trackingMode = mode,
                periodsPerDayDefault = periodsPerDay,
                usesWeeklyTimetable = false,
                targetPercentage = target,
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

    private suspend fun HomeViewModel.awaitState(predicate: (HomeUiState) -> Boolean): HomeUiState =
        withTimeout(5_000) { uiState.filterNotNull().first(predicate) }

    @Test
    fun `mark today present updates gauge attended count and summary cache`() = runBlocking {
        val semesterId = createSemester()
        val vm = graph.homeViewModel()
        val initial = vm.awaitState { it.today.enabled }
        assertEquals("0.00%", initial.percentText)
        assertEquals("0 / 0 periods attended", initial.attendedLine)
        assertFalse(initial.hasData)
        assertEquals("No classes yet", initial.statusLabel)
        assertTrue(initial.todayConducted)
        assertEquals(6, initial.todayScheduledPeriods)

        vm.markTodayPresent()
        val after = vm.awaitState { it.hasData }
        assertEquals("100.00%", after.percentText)
        assertEquals(100.0, after.percent, 0.0)
        assertEquals("6 / 6 periods attended", after.attendedLine)
        assertEquals("Safe", after.statusLabel)
        assertEquals("You marked today present.", after.today.headline)
        assertEquals("Marked today present", after.undo?.message)
        assertTrue(after.isPeriodWise)

        val record = graph.attendanceRepository.getRecord(semesterId, today)
        assertNotNull(record)
        assertEquals(AttendanceStatus.PRESENT, record!!.status)
        assertEquals(6, record.periodsPresent)
        assertEquals(6, record.periodsTotal)
        val summary = graph.attendanceRepository.getSummary(semesterId)
        assertEquals(6, summary?.conductedPeriods)
        assertEquals(6, summary?.attendedPeriods)
        assertEquals(100.0, summary?.attendancePercent)
    }

    @Test
    fun `mark today absent lowers percentage and shows below target`() = runBlocking {
        val semesterId = createSemester(openingAttended = 6, openingConducted = 6)
        val vm = graph.homeViewModel()
        val initial = vm.awaitState { it.percentText == "100.00%" }
        assertEquals("Safe", initial.statusLabel)

        vm.markTodayAbsent()
        val after = vm.awaitState { it.percentText == "50.00%" }
        assertEquals("50.00%", after.percentText)
        assertEquals("6 / 12 periods attended", after.attendedLine)
        assertEquals("Below target", after.statusLabel)
        assertEquals("You marked today absent.", after.today.headline)
        assertEquals("6 / 12 periods attended", after.attendedLine)

        val record = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.ABSENT, record.status)
        assertEquals(0, record.periodsPresent)
        assertEquals(6, record.periodsTotal)
        // Needed to hit 75%: (75*12 - 600)/25 = 12 periods.
        assertEquals("12 periods", after.needed.value)
        assertEquals("Needs 12 periods (≈ 2 class days) to hit 75%.", after.neededLine)
    }

    @Test
    fun `edit today starts with all periods selected and saves a partial record`() = runBlocking {
        val semesterId = createSemester()
        val vm = graph.homeViewModel()
        vm.awaitState { it.today.enabled }

        vm.openEditToday()
        val edit = withTimeout(5_000) { vm.editState.filterNotNull().first() }
        assertTrue(edit.isPeriodWise)
        assertEquals(6, edit.totalPeriods)
        assertEquals(setOf(1, 2, 3, 4, 5, 6), edit.selectedPeriods)
        assertFalse(edit.isExisting)
        assertEquals("All 6 periods attended", edit.summaryText)
        assertEquals("Period 1", edit.chipLabel(1))

        // Unselect periods 5 and 6 -> 4/6 attended = 66.67%.
        vm.toggleEditPeriod(5)
        vm.toggleEditPeriod(6)
        assertEquals(setOf(1, 2, 3, 4), vm.editState.value?.selectedPeriods)
        assertEquals("4 of 6 periods attended", vm.editState.value?.summaryText)

        vm.saveEdit()
        val after = vm.awaitState { it.percentText == "66.67%" }
        assertNull(vm.editState.value)
        assertEquals("4 / 6 periods attended", after.attendedLine)
        assertEquals("Below target", after.statusLabel)
        // Next class is tomorrow (6 periods): attend -> 10/12 = 83.33%, miss -> 4/12 = 33.33%.
        assertEquals("83.33%", after.whatIf.attendPercentText)
        assertEquals("33.33%", after.whatIf.missPercentText)
        val record = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.PRESENT, record.status)
        assertTrue(record.isPartial)
        assertEquals(4, record.periodsPresent)
        assertEquals(6, record.periodsTotal)

        // Re-opening shows the saved selection.
        vm.openEditToday()
        val reopened = withTimeout(5_000) { vm.editState.filterNotNull().first { it.isExisting } }
        assertEquals(setOf(1, 2, 3, 4), reopened.selectedPeriods)
        vm.dismissEdit()
        assertNull(vm.editState.value)
    }

    @Test
    fun `clear in edit dialog saves absent and undo restores previous state`() = runBlocking {
        val semesterId = createSemester()
        val vm = graph.homeViewModel()
        vm.awaitState { it.today.enabled }

        vm.markTodayPresent()
        vm.awaitState { it.percentText == "100.00%" }

        vm.openEditToday()
        withTimeout(5_000) { vm.editState.filterNotNull().first { it.isExisting } }
        vm.clearEditPeriods()
        assertEquals(emptySet<Int>(), vm.editState.value?.selectedPeriods)
        assertEquals("0 of 6 periods attended — will save as absent", vm.editState.value?.summaryText)
        vm.saveEdit()
        // Wait for both the Room-backed percentage and the undo message: the saved record can
        // reach the combined UI state a moment before pendingUndo is updated.
        val absentState = vm.awaitState {
            it.percentText == "0.00%" && it.undo?.message == "Marked today absent"
        }
        assertEquals(AttendanceStatus.ABSENT, graph.attendanceRepository.getRecord(semesterId, today)?.status)

        // Undo restores the previous full-present record.
        vm.undoLastChange()
        val restored = vm.awaitState { it.percentText == "100.00%" }
        assertEquals(AttendanceStatus.PRESENT, graph.attendanceRepository.getRecord(semesterId, today)?.status)
        assertEquals(6, graph.attendanceRepository.getRecord(semesterId, today)?.periodsPresent)
        assertNull(restored.undo)
    }

    @Test
    fun `undo after the first mark deletes the record`() = runBlocking {
        val semesterId = createSemester()
        val vm = graph.homeViewModel()
        vm.awaitState { it.today.enabled }

        vm.markTodayPresent()
        vm.awaitState { it.hasData }
        vm.undoLastChange()
        val undone = vm.awaitState { !it.hasData && it.undo == null }
        assertFalse(undone.hasData)
        assertNull(graph.attendanceRepository.getRecord(semesterId, today))

        // A new mark replaces the pending undo with the latest change.
        vm.markTodayAbsent()
        val absent = vm.awaitState { it.today.headline == "You marked today absent." }
        assertEquals("Marked today absent", absent.undo?.message)
        assertEquals(AttendanceStatus.ABSENT, graph.attendanceRepository.getRecord(semesterId, today)?.status)
    }

    @Test
    fun `undo prompt auto dismisses after the timeout without touching the mark`() = runBlocking {
        val shortClock = FixedTimeProvider(today, now)
        val shortGraph = TestGraph(shortClock, undoTimeoutMillis = 250L)
        try {
            val semesterId = createSemester(targetGraph = shortGraph)
            val vm = shortGraph.homeViewModel()
            vm.awaitState { it.today.enabled }

            vm.markTodayPresent()
            val marked = vm.awaitState { it.hasData && it.undo != null }
            assertEquals("Marked today present", marked.undo?.message)

            // The prompt disappears on its own; the saved record and percentage stay.
            val expired = withTimeout(2_000) {
                vm.uiState.filterNotNull().first { it.undo == null }
            }
            assertEquals("100.00%", expired.percentText)
            assertTrue(expired.hasData)
            assertNull(vm.uiState.value?.undo)
            val record = shortGraph.attendanceRepository.getRecord(semesterId, today)
            assertNotNull(record)
            assertEquals(AttendanceStatus.PRESENT, record!!.status)
            assertEquals(6, record.periodsPresent)
        } finally {
            shortGraph.close()
        }
    }

    @Test
    fun `day-wise marking uses one day as one period and edits with a single chip`() = runBlocking {
        val semesterId = createSemester(mode = TrackingMode.DAY_WISE, periodsPerDay = 1)
        val vm = graph.homeViewModel()
        val initial = vm.awaitState { it.today.enabled }
        assertEquals("Day-wise · counted in days", initial.modeLabel)
        assertEquals(1, initial.todayScheduledPeriods)
        assertFalse(initial.isPeriodWise)

        vm.markTodayPresent()
        val after = vm.awaitState { it.hasData }
        assertEquals("1 / 1 days attended", after.attendedLine)
        assertEquals("100.00%", after.percentText)
        val record = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(1, record.periodsPresent)
        assertEquals(1, record.periodsTotal)

        vm.openEditToday()
        val edit = withTimeout(5_000) { vm.editState.filterNotNull().first { it.isExisting } }
        assertFalse(edit.isPeriodWise)
        assertEquals(1, edit.totalPeriods)
        assertEquals(setOf(1), edit.selectedPeriods)
        assertEquals("Present", edit.chipLabel(1))
        vm.toggleEditPeriod(1)
        vm.saveEdit()
        val absent = vm.awaitState { it.percentText == "0.00%" && it.hasData }
        assertEquals("0 / 1 days attended", absent.attendedLine)
        assertEquals(AttendanceStatus.ABSENT, graph.attendanceRepository.getRecord(semesterId, today)?.status)
    }

    @Test
    fun `weekly timetable sets today's scheduled periods and zero means no class`() = runBlocking {
        val semesterId = createSemester(periodsPerDay = 6)
        graph.semesterRepository.updateSemester(
            graph.semesterRepository.getSemester(semesterId)!!.copy(usesWeeklyTimetable = true),
        )
        graph.timetableRepository.replaceTimetable(
            WeeklyTimetable(
                semesterId = semesterId,
                periodsByDay = mapOf(DayOfWeek.MONDAY to 4, DayOfWeek.TUESDAY to 0),
            ),
        )
        val vm = graph.homeViewModel()
        val mondayState = vm.awaitState { it.modeLabel == "Period-wise · weekly timetable" }
        assertEquals(4, mondayState.todayScheduledPeriods)

        vm.markTodayPresent()
        val after = vm.awaitState { it.hasData }
        assertEquals("4 / 4 periods attended", after.attendedLine)
        assertEquals(4, graph.attendanceRepository.getRecord(semesterId, today)?.periodsTotal)

        // Move to Tuesday (0 periods -> NO_CLASS): quick actions are disabled and marks are ignored.
        clock.fixedToday = LocalDate.of(2026, 1, 13)
        clock.fixedNow = Instant.parse("2026-01-13T08:00:00Z")
        vm.refresh()
        val tuesday = vm.awaitState { it.todayLabel.startsWith("Tuesday") }
        assertFalse(tuesday.today.enabled)
        assertFalse(tuesday.todayConducted)
        assertEquals(0, tuesday.todayScheduledPeriods)
        assertEquals("No class today.", tuesday.today.headline)
        vm.markTodayPresent()
        vm.openEditToday()
        Thread.sleep(100) // give launched coroutines a chance (they should be no-ops)
        assertNull(graph.attendanceRepository.getRecord(semesterId, LocalDate.of(2026, 1, 13)))
        assertNull(vm.editState.value)
    }

    @Test
    fun `mark today already included keeps opening totals blocks counted marks and clear supports undo`() = runBlocking {
        val semesterId = createSemester(openingAttended = 10, openingConducted = 20)
        val vm = graph.homeViewModel()
        val initial = vm.awaitState { it.today.enabled }
        assertEquals("50.00%", initial.percentText)
        assertFalse(initial.today.marked)
        assertTrue(initial.today.canMarkAlreadyIncluded)

        vm.markTodayAlreadyIncluded()
        // Wait for both the Room-backed state and the undo message: the saved record can reach
        // the combined UI state a moment before pendingUndo is updated.
        val marked = vm.awaitState {
            it.today.isAlreadyIncluded && it.undo?.message == "Marked today as already included"
        }
        assertEquals("Already included in your opening totals.", marked.today.headline)
        assertEquals("Next class: Tue, 13 Jan · 6 periods", marked.today.detail)
        assertTrue(marked.today.marked)
        assertFalse(marked.today.canMarkAlreadyIncluded)
        assertEquals("Marked today as already included", marked.undo?.message)
        // Totals, percentage and gauge do not move: the marker carries 0/0 periods.
        assertEquals("50.00%", marked.percentText)
        assertEquals("10 / 20 periods attended", marked.attendedLine)
        val record = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.ALREADY_INCLUDED, record.status)
        assertEquals(0, record.periodsPresent)
        assertEquals(0, record.periodsTotal)
        assertFalse(record.isCounted)
        val summary = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(10, summary.attendedPeriods)
        assertEquals(20, summary.conductedPeriods)

        // Present/Absent/Edit cannot silently overwrite an already-included day.
        vm.markTodayPresent()
        vm.markTodayAbsent()
        vm.openEditToday()
        Thread.sleep(150)
        assertNull(vm.editState.value)
        val stillIncluded = graph.attendanceRepository.getRecord(semesterId, today)!!
        assertEquals(AttendanceStatus.ALREADY_INCLUDED, stillIncluded.status)
        assertEquals(10, graph.attendanceRepository.getSummary(semesterId)!!.attendedPeriods)
        assertEquals(20, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)

        // Clearing removes the marker, offers Undo, and only then re-enables marking.
        vm.clearTodayAlreadyIncluded()
        val cleared = vm.awaitState {
            !it.today.marked && it.undo?.message == "Cleared already-included mark"
        }
        assertEquals("How was today?", cleared.today.headline)
        assertFalse(cleared.today.isAlreadyIncluded)
        assertTrue(cleared.today.canMarkAlreadyIncluded)
        assertNull(graph.attendanceRepository.getRecord(semesterId, today))

        vm.undoLastChange()
        val restored = vm.awaitState { it.today.isAlreadyIncluded && it.undo == null }
        assertEquals("50.00%", restored.percentText)
        assertEquals(
            AttendanceStatus.ALREADY_INCLUDED,
            graph.attendanceRepository.getRecord(semesterId, today)?.status,
        )
    }

    @Test
    fun `already included is refused without opening conducted totals or on non conducted days`() = runBlocking {
        val semesterId = createSemester()
        val vm = graph.homeViewModel()
        val initial = vm.awaitState { it.today.enabled }
        assertFalse(initial.today.canMarkAlreadyIncluded)

        vm.markTodayAlreadyIncluded()
        Thread.sleep(150)
        assertNull(graph.attendanceRepository.getRecord(semesterId, today))

        // Enable opening totals, then try the marker on a Sunday where it must still be refused.
        graph.semesterRepository.updateSemester(
            graph.semesterRepository.getSemester(semesterId)!!.copy(
                openingAttendedPeriods = 10,
                openingConductedPeriods = 20,
            ),
        )
        vm.refresh()
        val monday = vm.awaitState { it.percentText == "50.00%" }
        assertTrue(monday.today.canMarkAlreadyIncluded)

        val sunday = LocalDate.of(2026, 1, 11)
        clock.fixedToday = sunday
        clock.fixedNow = Instant.parse("2026-01-11T08:00:00Z")
        vm.refresh()
        val sundayState = vm.awaitState { it.todayLabel.startsWith("Sunday") }
        assertFalse(sundayState.today.canMarkAlreadyIncluded)
        vm.markTodayAlreadyIncluded()
        Thread.sleep(150)
        assertNull(graph.attendanceRepository.getRecord(semesterId, sunday))

        // A stale edit save after the marker was written must not overwrite it.
        clock.fixedToday = today
        clock.fixedNow = now
        vm.refresh()
        vm.awaitState { it.today.canMarkAlreadyIncluded && it.todayLabel.startsWith("Monday") }
        vm.openEditToday()
        withTimeout(5_000) { vm.editState.filterNotNull().first() }
        graph.attendanceRepository.saveRecord(AttendanceRecord.alreadyIncluded(semesterId, today, now))
        vm.saveEdit()
        Thread.sleep(150)
        assertNull(vm.editState.value)
        assertEquals(
            AttendanceStatus.ALREADY_INCLUDED,
            graph.attendanceRepository.getRecord(semesterId, today)?.status,
        )
    }

    @Test
    fun `same-day refresh does not rewrite the cached summary`() = runBlocking {
        val semesterId = createSemester()
        val vm = graph.homeViewModel()
        vm.awaitState { it.today.enabled }

        // First resume of the process refreshes today's cached fields.
        vm.refresh()
        withTimeout(5_000) {
            while (graph.attendanceRepository.getSummary(semesterId)?.lastComputed != now) delay(10)
        }
        val computedAt = graph.attendanceRepository.getSummary(semesterId)!!.lastComputed

        // A later resume on the same day must be a no-op, even though wall-clock time moved on.
        clock.fixedNow = now.plusSeconds(3_600)
        vm.refresh()
        Thread.sleep(200)

        assertEquals(computedAt, graph.attendanceRepository.getSummary(semesterId)!!.lastComputed)
    }

    @Test
    fun `non-conducted days cannot be marked`() = runBlocking {
        createSemester()
        // Sunday 2026-01-11
        clock.fixedToday = LocalDate.of(2026, 1, 11)
        clock.fixedNow = Instant.parse("2026-01-11T08:00:00Z")
        val vm = graph.homeViewModel()
        val state = vm.awaitState { it.todayLabel.startsWith("Sunday") }
        assertFalse(state.today.enabled)
        assertFalse(state.todayConducted)
        assertEquals("No classes today — enjoy the break.", state.today.headline)

        vm.markTodayPresent()
        vm.openEditToday()
        Thread.sleep(100)
        assertNull(vm.editState.value)
        assertNull(graph.attendanceRepository.getRecord(1L, LocalDate.of(2026, 1, 11)))
    }
}

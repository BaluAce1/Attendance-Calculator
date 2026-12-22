package com.attbot.ui.plan

import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidayType
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
 * ViewModel + real in-memory Room tests for the Plan simulator: the rolling 4-week window,
 * tap-attended / hold-absent hypothetical marks, read-only days, reset, day-wise wording, target
 * editing and the guarantee that planning never writes attendance records.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlanViewModelTest {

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
        periodsPerDay: Int = 6,
        openingAttended: Int = 0,
        openingConducted: Int = 0,
        target: Double = 75.0,
        start: LocalDate = LocalDate.of(2026, 1, 5),
        end: LocalDate = LocalDate.of(2026, 1, 31),
    ): Long = runBlocking {
        graph.semesterRepository.createActiveSemester(
            Semester(
                id = 0,
                name = "Semester 5",
                startDate = start,
                endDate = end,
                isActive = true,
                trackingMode = mode,
                periodsPerDayDefault = if (mode == TrackingMode.DAY_WISE) 1 else periodsPerDay,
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

    private suspend fun PlanViewModel.awaitState(predicate: (PlanUiState) -> Boolean): PlanUiState =
        withTimeout(5_000) { uiState.filterNotNull().first(predicate) }

    private suspend fun PlanViewModel.awaitDialog(predicate: (TargetEditUiState) -> Boolean): TargetEditUiState =
        withTimeout(5_000) { targetDialog.filterNotNull().first(predicate) }

    private fun PlanUiState.day(date: LocalDate): PlanDayUi = calendar.days.first { it.date == date }

    @Test
    fun `plan builds a rolling four week window from the real standing`() = runBlocking {
        createSemester(openingAttended = 51, openingConducted = 60, target = 75.0)
        val vm = graph.planViewModel()
        val state = vm.awaitState { it.hero.percentText == "85.00%" }

        assertEquals("Semester 5", state.semesterName)
        assertEquals("Semester 5 · 4-week planner", state.headerSubtitle)
        assertEquals("75%", state.targetText)
        assertEquals("Target 75%", state.targetChipText)
        assertEquals("Right now", state.hero.eyebrow)
        assertEquals("51 / 60 periods attended", state.hero.attendedLine)
        assertEquals("Safe", state.hero.statusLabel)

        assertEquals("Your 4-week plan", state.calendar.title)
        assertEquals("Next 4 weeks · 12 Jan – 8 Feb", state.calendar.windowLabel)
        assertEquals(28, state.calendar.days.size)
        assertEquals(today, state.calendar.days.first().date)
        assertEquals(LocalDate.of(2026, 2, 8), state.calendar.days.last().date)
        // The rolling window spans 28 days, but this semester ends 31 Jan: only 18 class days
        // inside the window are plannable; dates after the semester are read-only.
        assertEquals(18, state.calendar.days.count { it.isInteractive })
        assertEquals(PlanDayTone.OUTSIDE, state.day(LocalDate.of(2026, 2, 2)).tone)
        assertFalse(state.calendar.canReset)

        assertFalse(state.result.hasPlan)
        assertEquals("85.00%", state.result.projectedPercentText)
        assertEquals("Tap a class day above to add it to your plan.", state.result.countsText)
    }

    @Test
    fun `tap marks attended and hold marks absent without touching real attendance`() = runBlocking {
        val semesterId = createSemester(openingAttended = 51, openingConducted = 60)
        val vm = graph.planViewModel()
        vm.awaitState { it.hero.percentText == "85.00%" }

        val attendedDay = LocalDate.of(2026, 1, 13)
        val absentDay = LocalDate.of(2026, 1, 14)
        vm.markPlannedAttended(attendedDay)
        val withAttended = vm.awaitState { it.day(attendedDay).tone == PlanDayTone.ATTENDED }
        assertEquals("86.36%", withAttended.result.projectedPercentText)
        assertEquals("+1.36%", withAttended.result.deltaText)
        assertTrue(withAttended.calendar.canReset)

        vm.markPlannedAbsent(absentDay)
        val withBoth = vm.awaitState { it.day(absentDay).tone == PlanDayTone.ABSENT }
        assertEquals(PlanDayTone.ATTENDED, withBoth.day(attendedDay).tone)
        assertEquals("79.17%", withBoth.result.projectedPercentText)
        assertEquals("-5.83%", withBoth.result.deltaText)
        assertEquals(
            "1 day attended · 1 day absent · 12 periods over 2 days",
            withBoth.result.countsText,
        )
        assertEquals("Projected totals: 57 / 72 periods attended", withBoth.result.projectedCountsText)

        // Simulation only: nothing was persisted and the real summary is unchanged.
        assertNull(graph.attendanceRepository.getRecord(semesterId, attendedDay))
        assertNull(graph.attendanceRepository.getRecord(semesterId, absentDay))
        val summary = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(51, summary.attendedPeriods)
        assertEquals(60, summary.conductedPeriods)
    }

    @Test
    fun `re-marking a planned day replaces its previous mark`() = runBlocking {
        createSemester(openingAttended = 51, openingConducted = 60)
        val vm = graph.planViewModel()
        vm.awaitState { it.hero.percentText == "85.00%" }
        val day = LocalDate.of(2026, 1, 13)

        vm.markPlannedAttended(day)
        vm.awaitState { it.day(day).tone == PlanDayTone.ATTENDED }
        vm.markPlannedAbsent(day)
        val absent = vm.awaitState { it.day(day).tone == PlanDayTone.ABSENT }
        assertEquals("77.27%", absent.result.projectedPercentText)
        assertEquals("0 days attended · 1 day absent · 6 periods over 1 day", absent.result.countsText)

        vm.markPlannedAttended(day)
        val attended = vm.awaitState { it.day(day).tone == PlanDayTone.ATTENDED }
        assertEquals("86.36%", attended.result.projectedPercentText)
    }

    @Test
    fun `non-plannable days ignore marks`() = runBlocking {
        val semesterId = createSemester(openingAttended = 51, openingConducted = 60)
        val sunday = LocalDate.of(2026, 1, 18)
        val holiday = LocalDate.of(2026, 1, 26)
        graph.holidayRepository.upsertHoliday(
            Holiday(
                id = "test-national-2026-01-26",
                date = holiday,
                name = "Republic Day",
                type = HolidayType.NATIONAL,
            ),
        )
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(
                semesterId = semesterId,
                date = today,
                periodsTotal = 6,
                periodsPresent = 6,
                updatedAt = now,
            ),
        )
        val vm = graph.planViewModel()
        val state = vm.awaitState { it.day(holiday).tone == PlanDayTone.HOLIDAY }

        assertEquals(PlanDayTone.NON_WORKING, state.day(sunday).tone)
        assertFalse(state.day(sunday).isInteractive)
        assertFalse(state.day(holiday).isInteractive)
        assertEquals(PlanDayTone.RECORDED, state.day(today).tone)
        assertFalse(state.day(today).isInteractive)

        vm.markPlannedAttended(sunday)
        vm.markPlannedAbsent(holiday)
        vm.markPlannedAbsent(today)
        vm.markPlannedAttended(today.plusDays(40))
        val after = vm.awaitState { true }
        assertFalse(after.result.hasPlan)
        assertFalse(after.calendar.canReset)
        assertEquals(PlanDayTone.NON_WORKING, after.day(sunday).tone)
    }

    @Test
    fun `reset clears every hypothetical mark`() = runBlocking {
        createSemester(openingAttended = 51, openingConducted = 60)
        val vm = graph.planViewModel()
        vm.awaitState { it.hero.percentText == "85.00%" }

        vm.markPlannedAttended(LocalDate.of(2026, 1, 13))
        vm.markPlannedAbsent(LocalDate.of(2026, 1, 14))
        val planned = vm.awaitState { it.calendar.canReset }
        assertEquals("After your plan", planned.result.title)

        vm.resetPlan()
        val reset = vm.awaitState { !it.calendar.canReset }
        assertFalse(reset.result.hasPlan)
        assertEquals("No plan yet", reset.result.title)
        assertEquals("85.00%", reset.result.projectedPercentText)
    }

    @Test
    fun `day-wise plan speaks in days`() = runBlocking {
        createSemester(
            mode = TrackingMode.DAY_WISE,
            openingAttended = 8,
            openingConducted = 10,
            target = 75.0,
        )
        val vm = graph.planViewModel()
        vm.awaitState { it.hero.attendedLine == "8 / 10 days attended" }

        vm.markPlannedAttended(LocalDate.of(2026, 1, 13))
        vm.markPlannedAbsent(LocalDate.of(2026, 1, 14))
        vm.markPlannedAttended(LocalDate.of(2026, 1, 15))
        val state = vm.awaitState { it.result.hasPlan }
        assertEquals("76.92%", state.result.projectedPercentText)
        assertEquals("2 days attended · 1 day absent · 3 days planned", state.result.countsText)
        assertEquals("Projected totals: 10 / 13 days attended", state.result.projectedCountsText)
    }

    @Test
    fun `target editing validates and persists the new target`() = runBlocking {
        createSemester(openingAttended = 51, openingConducted = 60, target = 75.0)
        val vm = graph.planViewModel()
        vm.awaitState { it.hero.percentText == "85.00%" }
        assertNull(vm.targetDialog.value)

        vm.openTargetEditor()
        val opened = vm.awaitDialog { true }
        assertEquals("For Semester 5 · currently 75%", opened.subtitle)
        assertEquals("75", opened.targetText)

        vm.onTargetInputChange("90")
        vm.saveTarget()
        val saved = vm.awaitState { it.targetText == "90%" }
        assertEquals("Target 90%", saved.targetChipText)
        assertEquals(90.0, graph.semesterRepository.getActiveSemester()!!.targetPercentage, 0.0)
        withTimeout(5_000) { vm.targetDialog.first { it == null } }
        assertNull(vm.targetDialog.value)
    }

    @Test
    fun `target editing rejects an out-of-range value`() = runBlocking {
        createSemester(openingAttended = 51, openingConducted = 60)
        val vm = graph.planViewModel()
        vm.awaitState { it.hero.percentText == "85.00%" }

        vm.openTargetEditor()
        vm.awaitDialog { true }
        vm.onTargetInputChange("120")
        vm.saveTarget()
        val errored = vm.awaitDialog { it.errors.isNotEmpty() }
        assertEquals(listOf("Target must be between 0 and 100."), errored.errors)
        assertEquals(75.0, graph.semesterRepository.getActiveSemester()!!.targetPercentage, 0.0)
    }

    @Test
    fun `saving the unchanged target just closes the dialog`() = runBlocking {
        createSemester(openingAttended = 51, openingConducted = 60)
        val vm = graph.planViewModel()
        vm.awaitState { it.hero.percentText == "85.00%" }

        vm.openTargetEditor()
        vm.awaitDialog { true }
        vm.saveTarget()
        withTimeout(5_000) { vm.targetDialog.first { it == null } }
        assertNull(vm.targetDialog.value)
    }

    @Test
    fun `refresh rolls the window forward and drops marks that leave it`() = runBlocking {
        createSemester(openingAttended = 51, openingConducted = 60)
        val vm = graph.planViewModel()
        vm.awaitState { it.hero.percentText == "85.00%" }

        val leaving = LocalDate.of(2026, 1, 13)
        val staying = LocalDate.of(2026, 1, 27)
        vm.markPlannedAttended(leaving)
        vm.markPlannedAttended(staying)
        vm.awaitState { it.calendar.canReset }

        clock.fixedToday = LocalDate.of(2026, 1, 20)
        clock.fixedNow = Instant.parse("2026-01-20T08:00:00Z")
        vm.refresh()
        val rolled = vm.awaitState {
            it.calendar.days.any { day -> day.date == LocalDate.of(2026, 1, 20) && day.isToday }
        }
        assertEquals("Next 4 weeks · 20 Jan – 16 Feb", rolled.calendar.windowLabel)
        assertFalse(rolled.calendar.days.any { it.date == leaving })
        assertEquals(PlanDayTone.ATTENDED, rolled.day(staying).tone)
        assertEquals("1 day attended · 0 days absent · 6 periods over 1 day", rolled.result.countsText)
    }

    @Test
    fun `no active semester yields no plan state`() = runBlocking {
        val vm = graph.planViewModel()
        assertNull(vm.uiState.value)
        assertNull(vm.targetDialog.value)
    }
}

package com.attbot.ui.holidays

import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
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
 * HolidaysViewModel + real Room/asset tests: state filtering, list/toggle/delete, add-custom
 * validation and persistence, and summary recomputation on state changes and holiday mutations.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HolidaysViewModelTest {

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
        start: LocalDate = LocalDate.of(2026, 1, 5),
        end: LocalDate = LocalDate.of(2026, 1, 31),
    ): Long = runBlocking {
        graph.semesterRepository.createActiveSemester(
            Semester(
                id = 0L,
                name = "Semester 5",
                startDate = start,
                endDate = end,
                isActive = true,
                trackingMode = TrackingMode.PERIOD_WISE,
                periodsPerDayDefault = 6,
                usesWeeklyTimetable = false,
                targetPercentage = 75.0,
                workingDays = setOf(
                    DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
                ),
                createdAt = now,
            ),
        )
    }

    private suspend fun HolidaysViewModel.awaitState(
        predicate: (HolidaysUiState) -> Boolean,
    ): HolidaysUiState = withTimeout(5_000) { uiState.filterNotNull().first(predicate) }

    private suspend fun HolidaysViewModel.awaitDialog(
        predicate: (AddHolidayUiState) -> Boolean = { true },
    ): AddHolidayUiState = withTimeout(5_000) { addDialog.filterNotNull().first(predicate) }

    private suspend fun awaitDialogClosed(vm: HolidaysViewModel) {
        withTimeout(5_000) {
            while (vm.addDialog.value != null) delay(10)
        }
    }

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

    private fun rows(state: HolidaysUiState): List<HolidayRowUi> = state.groups.flatMap { it.rows }

    @Test
    fun `selecting a state updates settings visible holidays and recomputes the summary`() = runBlocking {
        clock.fixedToday = LocalDate.of(2026, 3, 19) // Thursday
        clock.fixedNow = Instant.parse("2026-03-19T08:00:00Z")
        val semesterId = createSemester(
            start = LocalDate.of(2026, 3, 16),
            end = LocalDate.of(2026, 3, 20),
        )
        graph.holidayRepository.ensureBundledHolidaysLoaded()
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, LocalDate.of(2026, 3, 18), 6, 6, clock.fixedNow),
        )
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, LocalDate.of(2026, 3, 19), 6, 6, clock.fixedNow),
        )
        assertEquals(12, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)

        val vm = graph.holidaysViewModel()
        val initial = vm.awaitState { true }
        assertNull(initial.selectedStateCode)
        assertEquals("All India (no state)", initial.selectedStateName)
        val nationalCount = rows(initial).size
        assertTrue(nationalCount > 30)
        assertTrue(rows(initial).all { it.scopeLabel == "National holiday" })
        assertEquals("$nationalCount holidays · $nationalCount on", initial.summaryLine)
        assertNull(initial.emptyMessage)
        assertEquals(listOf(2026, 2027), initial.groups.map { it.year })

        // KA: Ugadi on Mar 19 applies, becomes a state holiday row, and drops Mar 19 from totals.
        vm.selectState("KA")
        val ka = vm.awaitState { it.selectedStateCode == "KA" }
        assertEquals("Karnataka", ka.selectedStateName)
        assertTrue(rows(ka).any { it.id == "in-ka-2026-03-19" && it.scopeLabel == "State holiday · Karnataka" })
        assertFalse(rows(ka).any { it.id == "in-mh-2026-03-19" })
        assertEquals("KA", graph.settingsRepository.getSettings().selectedStateCode)
        val kaSummary = awaitSummary(semesterId) { it.conductedPeriods == 6 }
        assertEquals(6, kaSummary.attendedPeriods)

        // GA: no holiday on Mar 19, so both days count again and KA rows disappear.
        vm.selectState("GA")
        val ga = vm.awaitState { it.selectedStateCode == "GA" }
        assertEquals("Goa", ga.selectedStateName)
        assertTrue(rows(ga).any { it.id == "in-ga-2026-12-19" })
        assertFalse(rows(ga).any { it.id == "in-ka-2026-03-19" })
        assertEquals("GA", graph.settingsRepository.getSettings().selectedStateCode)
        val gaSummary = awaitSummary(semesterId) { it.conductedPeriods == 12 }
        assertEquals(12, gaSummary.attendedPeriods)
    }

    @Test
    fun `toggling a holiday row updates state and recomputes the summary`(): Unit = runBlocking {
        clock.fixedToday = LocalDate.of(2026, 3, 19)
        clock.fixedNow = Instant.parse("2026-03-19T08:00:00Z")
        val semesterId = createSemester(
            start = LocalDate.of(2026, 3, 16),
            end = LocalDate.of(2026, 3, 20),
        )
        graph.settingsRepository.updateSettings { it.copy(selectedStateCode = "KA") }
        graph.holidayRepository.ensureBundledHolidaysLoaded()
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, LocalDate.of(2026, 3, 18), 6, 6, clock.fixedNow),
        )
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, LocalDate.of(2026, 3, 19), 6, 6, clock.fixedNow),
        )
        assertEquals(6, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)

        val vm = graph.holidaysViewModel()
        val initial = vm.awaitState { it.selectedStateCode == "KA" }
        val row = rows(initial).first { it.id == "in-ka-2026-03-19" }
        assertTrue(row.enabled)
        assertFalse(row.canDelete)
        assertEquals("State holiday · Karnataka", row.scopeLabel)

        vm.toggleHoliday(row.id, false)
        val disabled = vm.awaitState { s -> rows(s).first { it.id == row.id }.enabled == false }
        assertFalse(rows(disabled).first { it.id == row.id }.enabled)
        assertEquals(12, awaitSummary(semesterId) { it.conductedPeriods == 12 }.attendedPeriods)

        vm.toggleHoliday(row.id, true)
        val enabled = vm.awaitState { s -> rows(s).first { it.id == row.id }.enabled }
        assertTrue(rows(enabled).first { it.id == row.id }.enabled)
        awaitSummary(semesterId) { it.conductedPeriods == 6 }
    }

    @Test
    fun `adding a custom holiday validates input and persists a user row`() = runBlocking {
        createSemester()
        graph.holidayRepository.ensureBundledHolidaysLoaded()
        val vm = graph.holidaysViewModel()
        vm.awaitState { true }

        vm.openAddHoliday()
        val dialog = vm.awaitDialog()
        assertEquals("Applies to All India (no state)", dialog.scopeLine)
        assertEquals("Holiday name", dialog.nameLabel)
        assertEquals("YYYY-MM-DD", dialog.dateHelper)
        assertEquals("", dialog.nameText)
        assertEquals("", dialog.dateText)
        assertTrue(dialog.errors.isEmpty())

        // Empty fields -> both validation messages; dialog stays open.
        vm.saveAddHoliday()
        val bothErrors = vm.awaitDialog { it.errors.isNotEmpty() }
        assertEquals(2, bothErrors.errors.size)
        assertTrue(bothErrors.errors.any { it.contains("Give the holiday a name.") })
        assertTrue(bothErrors.errors.any { it.contains("YYYY-MM-DD") })
        assertNotNull(vm.addDialog.value)

        // Editing clears the errors; a bad date alone blocks saving and adds a unique id only on save.
        vm.updateAddName("College fest")
        val renamed = vm.awaitDialog { it.nameText == "College fest" }
        assertTrue(renamed.errors.isEmpty())
        vm.updateAddDate("15-08-2026")
        vm.saveAddHoliday()
        val dateError = vm.awaitDialog { it.errors.isNotEmpty() }
        assertEquals(1, dateError.errors.size)
        assertTrue(dateError.errors.single().contains("YYYY-MM-DD"))
        assertNull(graph.holidayRepository.observeHolidays(null).first().firstOrNull { it.name == "College fest" })

        // Valid name + ISO date saves a USER/CUSTOM row and closes the dialog.
        vm.updateAddDate("2026-08-15")
        assertTrue(vm.addDialog.value!!.errors.isEmpty())
        vm.saveAddHoliday()
        awaitDialogClosed(vm)

        val state = vm.awaitState { s -> rows(s).any { it.name == "College fest" } }
        val row = rows(state).first { it.name == "College fest" }
        assertTrue(row.canDelete)
        assertEquals("Custom holiday · All India", row.scopeLabel)
        assertEquals("Sat, 15 Aug 2026", row.dateLabel)
        assertTrue(row.enabled)
        assertTrue(row.id.startsWith("custom-")) // custom-<epochDay>-<millis>
        assertTrue(row.id.contains(LocalDate.of(2026, 8, 15).toEpochDay().toString()))

        val stored = graph.holidayRepository.observeHolidays(null).first().first { it.name == "College fest" }
        assertEquals(LocalDate.of(2026, 8, 15), stored.date)
        assertEquals(2026, stored.year)
        assertEquals(HolidayType.CUSTOM, stored.type)
        assertEquals(HolidaySource.USER, stored.source)
        assertNull(stored.stateCode)
        assertTrue(LocalDate.of(2026, 8, 15) in graph.holidayRepository.observeEnabledHolidayDates(null).first())
    }

    @Test
    fun `custom holiday belongs to selected state and hides when that state is not selected`(): Unit = runBlocking {
        createSemester()
        graph.settingsRepository.updateSettings { it.copy(selectedStateCode = "KA") }
        graph.holidayRepository.ensureBundledHolidaysLoaded()
        val vm = graph.holidaysViewModel()
        vm.awaitState { it.selectedStateCode == "KA" }

        vm.openAddHoliday()
        val dialog = vm.awaitDialog()
        assertEquals("Applies to Karnataka", dialog.scopeLine)
        vm.updateAddName("Mysuru fest")
        vm.updateAddDate("2026-06-15")
        vm.saveAddHoliday()
        awaitDialogClosed(vm)

        val kaState = vm.awaitState { s -> rows(s).any { it.name == "Mysuru fest" } }
        val row = rows(kaState).first { it.name == "Mysuru fest" }
        assertEquals("Custom holiday · Karnataka", row.scopeLabel)
        val stored = graph.holidayRepository.observeHolidays("KA").first().first { it.name == "Mysuru fest" }
        assertEquals("KA", stored.stateCode)
        assertEquals(HolidaySource.USER, stored.source)
        val june15 = LocalDate.of(2026, 6, 15)
        assertTrue(june15 in graph.holidayRepository.observeEnabledHolidayDates("KA").first())
        assertFalse(june15 in graph.holidayRepository.observeEnabledHolidayDates("MH").first())

        // Not visible outside its state, then visible again when KA returns.
        vm.selectState(null)
        val allIndia = vm.awaitState { it.selectedStateCode == null }
        assertFalse(rows(allIndia).any { it.name == "Mysuru fest" })
        vm.selectState("KA")
        vm.awaitState { s -> s.selectedStateCode == "KA" && rows(s).any { it.name == "Mysuru fest" } }
    }

    @Test
    fun `only user-created holidays can be deleted and bundled rows remain`() = runBlocking {
        createSemester()
        graph.holidayRepository.ensureBundledHolidaysLoaded()
        val custom = Holiday(
            id = "custom-picnic",
            date = LocalDate.of(2026, 6, 16),
            name = "Picnic",
            type = HolidayType.CUSTOM,
            source = HolidaySource.USER,
        )
        graph.holidayRepository.upsertHoliday(custom)
        val vm = graph.holidaysViewModel()
        val initial = vm.awaitState { s -> rows(s).any { it.id == custom.id } }
        val bundledRow = rows(initial).first { it.id == "in-national-2026-01-26" }
        assertFalse(bundledRow.canDelete)
        val customRow = rows(initial).first { it.id == custom.id }
        assertTrue(customRow.canDelete)
        assertEquals("Delete Picnic", customRow.deleteDescription)

        // Deleting a bundled row is ignored by the ViewModel and repository.
        vm.deleteHoliday("in-national-2026-01-26")
        delay(100)
        assertNotNull(graph.holidayRepository.getHoliday("in-national-2026-01-26"))
        assertTrue(rows(vm.uiState.value!!).any { it.id == "in-national-2026-01-26" })

        // Deleting a custom row removes it from the list and database.
        vm.deleteHoliday(custom.id)
        val afterDelete = vm.awaitState { s -> rows(s).none { it.id == custom.id } }
        assertFalse(rows(afterDelete).any { it.id == custom.id })
        assertNull(graph.holidayRepository.getHoliday(custom.id))
    }

    @Test
    fun `no holidays yields an explicit empty state message`() = runBlocking {
        createSemester()
        // Deliberately do NOT seed bundled holidays.
        val vm = graph.holidaysViewModel()
        val state = vm.awaitState { true }
        assertTrue(rows(state).isEmpty())
        assertEquals("0 holidays · 0 on", state.summaryLine)
        assertEquals("No holidays apply to All India (no state) yet.", state.emptyMessage)
    }
}

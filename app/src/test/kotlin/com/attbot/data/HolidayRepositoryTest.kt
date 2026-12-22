package com.attbot.data

import com.attbot.data.local.seed.HolidaySeedParser
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import com.attbot.ui.onboarding.IndianStates
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
 * Room + bundled-asset holiday tests: idempotent seeding from `assets/holidays.json`, dataset
 * coverage, state filtering, toggle/delete invariants and transactional summary recomputation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HolidayRepositoryTest {

    private val today = LocalDate.of(2026, 1, 12) // Monday
    private val now = Instant.parse("2026-01-12T08:00:00Z")
    private val clock = FixedTimeProvider(today, now)
    private lateinit var graph: TestGraph

    @Before
    fun setUp() {
        graph = TestGraph(clock)
    }

    @After
    fun tearDown() {
        graph.close()
    }

    private fun createSemester(
        start: LocalDate = LocalDate.of(2026, 1, 5),
        end: LocalDate = LocalDate.of(2026, 1, 31),
        periodsPerDay: Int = 6,
    ): Long = runBlocking {
        graph.semesterRepository.createActiveSemester(
            Semester(
                id = 0L,
                name = "Semester 5",
                startDate = start,
                endDate = end,
                isActive = true,
                trackingMode = TrackingMode.PERIOD_WISE,
                periodsPerDayDefault = periodsPerDay,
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

    @Test
    fun `bundled seeding loads national holidays idempotently and preserves user toggles`() = runBlocking {
        createSemester()
        graph.holidayRepository.ensureBundledHolidaysLoaded()

        val seeded = graph.holidayRepository.observeHolidays(null).first()
        assertTrue("Expected a substantial bundled dataset, got ${seeded.size}", seeded.size > 30)
        assertTrue(seeded.all { it.source == HolidaySource.BUNDLED })
        assertTrue(seeded.all { it.type == HolidayType.NATIONAL })
        assertTrue(seeded.all { it.stateCode == null })
        assertTrue(seeded.any { it.id == "in-national-2026-01-26" })
        assertTrue(seeded.any { it.id == "in-national-2027-01-26" })
        assertEquals(seeded.sortedWith(compareBy<Holiday> { it.date }.thenBy { it.id }), seeded)

        val enabledBefore = graph.holidayRepository.observeEnabledHolidayDates(null).first()
        assertTrue(LocalDate.of(2026, 1, 26) in enabledBefore)
        assertTrue(LocalDate.of(2026, 3, 4) in enabledBefore) // Holi
        assertTrue(LocalDate.of(2027, 8, 15) in enabledBefore) // Independence Day

        // A user toggle turns the bundled row off...
        graph.holidayRepository.setHolidayEnabled("in-national-2026-01-26", false)
        assertFalse(LocalDate.of(2026, 1, 26) in graph.holidayRepository.observeEnabledHolidayDates(null).first())
        assertNotNull(graph.holidayRepository.getHoliday("in-national-2026-01-26"))

        // ...and survives a real re-merge (INSERT OR IGNORE must not reset it or add duplicates).
        // Reset the version marker so this exercises the parsing/merge path, not the fast path.
        graph.holidaySeedMarker.reset()
        graph.holidayRepository.ensureBundledHolidaysLoaded()
        val afterReseed = graph.holidayRepository.observeHolidays(null).first()
        assertEquals(seeded.size, afterReseed.size)
        val republicDay = afterReseed.first { it.id == "in-national-2026-01-26" }
        assertFalse(republicDay.enabled)
        assertFalse(LocalDate.of(2026, 1, 26) in graph.holidayRepository.observeEnabledHolidayDates(null).first())
        // The disabled row stays visible for management.
        assertTrue(afterReseed.any { it.date == LocalDate.of(2026, 1, 26) })
    }

    @Test
    fun `bundled dataset covers every state and union territory for both years`() = runBlocking {
        createSemester()
        graph.holidayRepository.ensureBundledHolidaysLoaded()

        val codes = IndianStates.list.map { it.code }.toSet()
        assertEquals(36, codes.size)
        for (code in codes) {
            val visible = graph.holidayRepository.observeHolidays(code).first()
            assertTrue("$code should see national holidays", visible.any { it.type == HolidayType.NATIONAL })
            val stateRows = visible.filter { it.type == HolidayType.STATE }
            assertTrue(stateRows.isNotEmpty())
            assertTrue("$code should only see its own state rows", stateRows.all { it.stateCode == code })
            assertTrue("$code is missing a 2026 holiday", stateRows.any { it.year == 2026 && it.date.year == 2026 })
            assertTrue("$code is missing a 2027 holiday", stateRows.any { it.year == 2027 && it.date.year == 2027 })
            assertTrue(visible.all { it.appliesTo(code) })
        }

        // National anchors exist in both years.
        val national = graph.holidayRepository.observeHolidays(null).first()
        for (year in listOf(2026, 2027)) {
            val dates = national.filter { it.year == year }.map { it.date }.toSet()
            assertTrue("$year Republic Day", LocalDate.of(year, 1, 26) in dates)
            assertTrue("$year Independence Day", LocalDate.of(year, 8, 15) in dates)
            assertTrue("$year Gandhi Jayanti", LocalDate.of(year, 10, 2) in dates)
        }
        // Stable ids are unique across the whole dataset.
        assertEquals(national.size, national.map { it.id }.toSet().size)
    }

    @Test
    fun `seeding recomputes the active summary so marked holiday dates become inert`() = runBlocking {
        val semesterId = createSemester()
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, LocalDate.of(2026, 1, 26), 6, 6, now),
        )
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, LocalDate.of(2026, 1, 27), 6, 3, now),
        )
        val before = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(12, before.conductedPeriods)
        assertEquals(9, before.attendedPeriods)

        graph.holidayRepository.ensureBundledHolidaysLoaded()
        val after = graph.attendanceRepository.getSummary(semesterId)!!
        // Jan 26 (Republic Day) is excluded; its PRESENT record is kept but inert.
        assertEquals(6, after.conductedPeriods)
        assertEquals(3, after.attendedPeriods)
        assertNotNull(graph.attendanceRepository.getRecord(semesterId, LocalDate.of(2026, 1, 26)))

        // Turning the holiday off counts the marked date again.
        graph.holidayRepository.setHolidayEnabled("in-national-2026-01-26", false)
        val reenabled = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(12, reenabled.conductedPeriods)
        assertEquals(9, reenabled.attendedPeriods)
    }

    @Test
    fun `state change custom holidays and toggles recompute the cached summary`() = runBlocking {
        clock.fixedToday = LocalDate.of(2026, 3, 19) // Thursday
        clock.fixedNow = Instant.parse("2026-03-19T08:00:00Z")
        val semesterId = createSemester(
            start = LocalDate.of(2026, 3, 16),
            end = LocalDate.of(2026, 3, 20),
        )
        graph.holidayRepository.ensureBundledHolidaysLoaded()
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, LocalDate.of(2026, 3, 18), 6, 6, now),
        )
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, LocalDate.of(2026, 3, 19), 6, 6, now),
        )
        // All-India selection: Mar 19 (Ugadi is a state holiday) counts.
        assertEquals(12, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)

        // Selecting KA makes Mar 19 (Ugadi) a holiday; recomputeSummary applies it.
        graph.settingsRepository.updateSettings { it.copy(selectedStateCode = "KA") }
        graph.attendanceRepository.recomputeSummary(semesterId)
        val karnataka = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(6, karnataka.conductedPeriods)
        assertEquals(6, karnataka.attendedPeriods)

        // Turning the state holiday off auto-recomputes back to both days.
        graph.holidayRepository.setHolidayEnabled("in-ka-2026-03-19", false)
        assertEquals(12, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)

        // A user custom holiday on Mar 18 recomputes inside upsert.
        val allIndiaFest = Holiday(
            id = "custom-2026-03-18-1",
            date = LocalDate.of(2026, 3, 18),
            name = "College fest",
            type = HolidayType.CUSTOM,
            source = HolidaySource.USER,
        )
        graph.holidayRepository.upsertHoliday(allIndiaFest)
        val withCustom = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(6, withCustom.conductedPeriods)
        assertEquals(6, withCustom.attendedPeriods)

        // Deleting the custom holiday recomputes again.
        graph.holidayRepository.deleteHoliday(allIndiaFest.id)
        assertEquals(12, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)

        // A KA-scoped custom holiday applies in KA but not in All India.
        val karnatakaFest = allIndiaFest.copy(
            id = "custom-2026-03-19-2",
            date = LocalDate.of(2026, 3, 19),
            stateCode = "KA",
        )
        graph.holidayRepository.upsertHoliday(karnatakaFest)
        // In KA: Mar 19 is custom holiday; Mar 18 counts.
        assertEquals(6, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)
        graph.settingsRepository.updateSettings { it.copy(selectedStateCode = null) }
        graph.attendanceRepository.recomputeSummary(semesterId)
        // In All India: both Mar 18 and Mar 19 count.
        assertEquals(12, graph.attendanceRepository.getSummary(semesterId)!!.conductedPeriods)
    }

    @Test
    fun `bundled holidays cannot be deleted but user holidays can`() = runBlocking {
        createSemester()
        graph.holidayRepository.ensureBundledHolidaysLoaded()
        val custom = Holiday(
            id = "custom-2026-01-13-99",
            date = LocalDate.of(2026, 1, 13),
            name = "Class picnic",
            type = HolidayType.CUSTOM,
            source = HolidaySource.USER,
        )
        graph.holidayRepository.upsertHoliday(custom)
        assertTrue(graph.holidayRepository.observeHolidays(null).first().any { it.id == custom.id })

        graph.holidayRepository.deleteHoliday(custom.id)
        assertNull(graph.holidayRepository.getHoliday(custom.id))

        graph.holidayRepository.deleteHoliday("in-national-2026-01-26")
        val bundled = graph.holidayRepository.getHoliday("in-national-2026-01-26")
        assertNotNull(bundled)
        assertTrue(bundled!!.enabled)

        // Bundled rows remain toggleable after a refused delete.
        graph.holidayRepository.setHolidayEnabled("in-national-2026-01-26", false)
        assertFalse(graph.holidayRepository.getHoliday("in-national-2026-01-26")!!.enabled)
    }

    @Test
    fun `state filter and enabled date queries respect custom scope and disabled rows`() = runBlocking {
        createSemester()
        graph.holidayRepository.ensureBundledHolidaysLoaded()
        val allIndia = Holiday(
            id = "custom-2026-06-01-all",
            date = LocalDate.of(2026, 6, 1),
            name = "All-India fest",
            type = HolidayType.CUSTOM,
            source = HolidaySource.USER,
        )
        val karnataka = allIndia.copy(
            id = "custom-2026-06-02-ka",
            date = LocalDate.of(2026, 6, 2),
            name = "Karnataka fest",
            stateCode = "KA",
        )
        val disabledKarnataka = karnataka.copy(
            id = "custom-2026-06-03-ka",
            date = LocalDate.of(2026, 6, 3),
            name = "Disabled fest",
            enabled = false,
        )
        graph.holidayRepository.upsertHoliday(allIndia)
        graph.holidayRepository.upsertHoliday(karnataka)
        graph.holidayRepository.upsertHoliday(disabledKarnataka)

        val june1 = LocalDate.of(2026, 6, 1)
        val june2 = LocalDate.of(2026, 6, 2)
        val june3 = LocalDate.of(2026, 6, 3)

        val forNull = graph.holidayRepository.observeEnabledHolidayDates(null).first()
        assertTrue(june1 in forNull)
        assertFalse(june2 in forNull)
        assertFalse(june3 in forNull)

        val forKa = graph.holidayRepository.observeEnabledHolidayDates("KA").first()
        assertTrue(june1 in forKa)
        assertTrue(june2 in forKa)
        assertFalse(june3 in forKa)
        assertTrue(LocalDate.of(2026, 3, 19) in forKa) // bundled Ugadi
        assertFalse(LocalDate.of(2026, 3, 19) in forNull)

        val forMh = graph.holidayRepository.observeEnabledHolidayDates("MH").first()
        assertTrue(june1 in forMh)
        assertFalse(june2 in forMh)

        // Disabled custom rows remain visible in management for their state (and All India).
        assertTrue(graph.holidayRepository.observeHolidays("KA").first().any { it.id == disabledKarnataka.id })
        assertFalse(graph.holidayRepository.observeHolidays("MH").first().any { it.id == disabledKarnataka.id })
        assertFalse(graph.holidayRepository.observeHolidays(null).first().any { it.id == karnataka.id })
        assertTrue(graph.holidayRepository.observeHolidays(null).first().any { it.id == allIndia.id })

        // Sorted by date then id.
        val kaList = graph.holidayRepository.observeHolidays("KA").first()
        assertEquals(kaList.sortedWith(compareBy<Holiday> { it.date }.thenBy { it.id }), kaList)
    }

    @Test
    fun `seeding is versioned so later app starts skip the asset parse and summary recompute`() = runBlocking {
        val semesterId = createSemester()
        graph.holidayRepository.ensureBundledHolidaysLoaded()
        assertEquals(
            HolidaySeedParser.SUPPORTED_SCHEMA_VERSION,
            graph.holidaySeedMarker.version,
        )

        val summaryBefore = graph.attendanceRepository.getSummary(semesterId)!!
        val markCallsBefore = graph.holidaySeedMarker.markCalls

        // Next launch: clock moved on, but the same bundled version is already merged.
        clock.fixedNow = now.plusSeconds(86_400)
        graph.holidayRepository.ensureBundledHolidaysLoaded()

        assertEquals(markCallsBefore, graph.holidaySeedMarker.markCalls)
        assertEquals(
            summaryBefore.lastComputed,
            graph.attendanceRepository.getSummary(semesterId)!!.lastComputed,
        )
    }

    @Test
    fun `reset after restore re-merges bundled rows without losing restored toggles`() = runBlocking {
        createSemester()
        graph.holidayRepository.ensureBundledHolidaysLoaded()
        graph.holidayRepository.setHolidayEnabled("in-national-2026-01-26", false)

        graph.holidaySeedMarker.reset()
        graph.holidayRepository.ensureBundledHolidaysLoaded()

        assertFalse(graph.holidayRepository.getHoliday("in-national-2026-01-26")!!.enabled)
        assertEquals(
            HolidaySeedParser.SUPPORTED_SCHEMA_VERSION,
            graph.holidaySeedMarker.version,
        )
    }
}

package com.attbot.data

import com.attbot.domain.calculator.AttendanceEngine
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.WeeklyTimetable
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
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
 * Room DAO / repository tests against a real in-memory database (Robolectric):
 * unique (semesterId, date) behaviour, queries by date and date range, transactional summary
 * recomputation and cascade cleanup.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AttBotRepositoriesTest {

    private val today = LocalDate.of(2026, 1, 12) // Monday
    private val now = Instant.parse("2026-01-12T08:00:00Z")
    private lateinit var graph: TestGraph

    @Before
    fun setUp() {
        graph = TestGraph(FixedTimeProvider(today, now))
    }

    @After
    fun tearDown() {
        graph.close()
    }

    private fun semester(
        name: String = "Semester 5",
        start: LocalDate = LocalDate.of(2026, 1, 5),
        end: LocalDate = LocalDate.of(2026, 1, 31),
        mode: TrackingMode = TrackingMode.PERIOD_WISE,
        periodsPerDay: Int = 6,
        weekly: Boolean = false,
        target: Double = 75.0,
        openingAttended: Int = 0,
        openingConducted: Int = 0,
    ) = Semester(
        id = 0L,
        name = name,
        startDate = start,
        endDate = end,
        isActive = true,
        trackingMode = mode,
        periodsPerDayDefault = periodsPerDay,
        usesWeeklyTimetable = weekly,
        targetPercentage = target,
        workingDays = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
        ),
        createdAt = now,
        openingAttendedPeriods = openingAttended,
        openingConductedPeriods = openingConducted,
    )

    @Test
    fun `createActiveSemester deactivates previous and keeps only one active`() = runBlocking {
        val firstId = graph.semesterRepository.createActiveSemester(semester(name = "Sem 1"))
        val secondId = graph.semesterRepository.createActiveSemester(semester(name = "Sem 2"))

        val active = graph.semesterRepository.getActiveSemester()
        assertNotNull(active)
        assertEquals(secondId, active!!.id)
        assertEquals("Sem 2", active.name)
        assertTrue(active.isActive)

        val all = graph.semesterRepository.observeSemesters().first()
        assertEquals(2, all.size)
        assertEquals(secondId, all.first().id) // active first
        assertFalse(all.first { it.id == firstId }.isActive)

        val activeFromFlow = graph.semesterRepository.observeActiveSemester().first()
        assertEquals(secondId, activeFromFlow?.id)
        assertTrue(firstId != secondId)
    }

    @Test
    fun `semester round trips all fields including working days and opening balance`() = runBlocking {
        val id = graph.semesterRepository.createActiveSemester(
            semester(mode = TrackingMode.DAY_WISE, periodsPerDay = 1, openingAttended = 7, openingConducted = 10),
        )
        val stored = graph.semesterRepository.getSemester(id)!!
        assertEquals(TrackingMode.DAY_WISE, stored.trackingMode)
        assertEquals(1, stored.periodsPerDayDefault)
        assertEquals(7, stored.openingAttendedPeriods)
        assertEquals(10, stored.openingConductedPeriods)
        assertEquals(today.atStartOfDay().toLocalDate(), today)
        assertEquals(now, stored.createdAt)
        assertEquals(6, stored.workingDays.size)
    }

    @Test
    fun `saveRecord for the same semester and date replaces instead of doubling`() = runBlocking {
        val semesterId = graph.semesterRepository.createActiveSemester(semester())
        val monday = LocalDate.of(2026, 1, 5)

        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, monday, periodsTotal = 6, periodsPresent = 6, updatedAt = now),
        )
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.absent(semesterId, monday, periodsTotal = 6, updatedAt = now.plusSeconds(60)),
        )

        val records = graph.attendanceRepository.observeRecords(semesterId).first()
        assertEquals(1, records.size)
        assertEquals(AttendanceStatus.ABSENT, records.single().status)
        assertEquals(0, records.single().periodsPresent)
        assertEquals(6, records.single().periodsTotal)
        assertEquals(now.plusSeconds(60), records.single().updatedAt)

        val byDate = graph.attendanceRepository.getRecord(semesterId, monday)!!
        assertEquals(AttendanceStatus.ABSENT, byDate.status)
        assertNull(graph.attendanceRepository.getRecord(semesterId, monday.plusDays(1)))

        // Summary reflects only the single (replaced) record.
        val summary = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(0, summary.attendedPeriods)
        assertEquals(6, summary.conductedPeriods)
    }

    @Test
    fun `records can be queried by month range`() = runBlocking {
        val semesterId = graph.semesterRepository.createActiveSemester(
            semester(end = LocalDate.of(2026, 3, 31)),
        )
        val dec = LocalDate.of(2025, 12, 30) // before month
        val jan1 = LocalDate.of(2026, 1, 1)
        val jan15 = LocalDate.of(2026, 1, 15)
        val jan31 = LocalDate.of(2026, 1, 31)
        val feb1 = LocalDate.of(2026, 2, 1)
        for ((date, present) in listOf(dec to true, jan1 to true, jan15 to false, jan31 to true, feb1 to true)) {
            val record = if (present) {
                AttendanceRecord.present(semesterId, date, 6, 6, now)
            } else {
                AttendanceRecord.absent(semesterId, date, 6, now)
            }
            graph.attendanceRepository.saveRecord(record)
        }

        val january = graph.attendanceRepository
            .observeRecordsInRange(semesterId, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
            .first()
        assertEquals(listOf(jan1, jan15, jan31), january.map { it.date })
        assertEquals(listOf(true, false, true), january.map { it.status == AttendanceStatus.PRESENT })

        val decJan = graph.attendanceRepository
            .observeRecordsInRange(semesterId, LocalDate.of(2025, 12, 1), LocalDate.of(2026, 1, 31))
            .first()
        assertEquals(listOf(dec, jan1, jan15, jan31), decJan.map { it.date })
    }

    @Test
    fun `summary cache is recomputed consistently after every mark and delete`() = runBlocking {
        val semesterId = graph.semesterRepository.createActiveSemester(semester())
        val stored = graph.semesterRepository.getSemester(semesterId)!!

        // Seeded on creation.
        val initial = graph.attendanceRepository.getSummary(semesterId)
        assertNotNull(initial)
        assertEquals(0, initial!!.conductedPeriods)
        assertEquals(0.0, initial.attendancePercent, 0.0)

        val day1 = LocalDate.of(2026, 1, 5)
        val day2 = LocalDate.of(2026, 1, 6)
        val day3 = LocalDate.of(2026, 1, 7)
        // 6/6 present, partial 3/6 present, absent 0/6 => 9 / 18 = 50%
        graph.attendanceRepository.saveRecord(AttendanceRecord.present(semesterId, day1, 6, 6, now))
        graph.attendanceRepository.saveRecord(AttendanceRecord.present(semesterId, day2, 6, 3, now))
        graph.attendanceRepository.saveRecord(AttendanceRecord.absent(semesterId, day3, 6, now))

        val cached = graph.attendanceRepository.getSummary(semesterId)!!
        val expected = AttendanceEngine.computeSummary(
            semester = stored,
            timetable = null,
            records = graph.attendanceRepository.observeRecords(semesterId).first(),
            enabledHolidayDates = emptySet(),
            today = today,
            lastComputed = now,
        )
        assertEquals(expected, cached)
        assertEquals(9, cached.attendedPeriods)
        assertEquals(18, cached.conductedPeriods)
        assertEquals(50.0, cached.attendancePercent, 0.0)
        assertEquals(expected, graph.attendanceRepository.observeSummary(semesterId).first())

        // Delete the absent day => 9 / 12 = 75% (exactly at target -> AMBER).
        graph.attendanceRepository.deleteRecord(semesterId, day3)
        val afterDelete = graph.attendanceRepository.getSummary(semesterId)!!
        assertEquals(9, afterDelete.attendedPeriods)
        assertEquals(12, afterDelete.conductedPeriods)
        assertEquals(75.0, afterDelete.attendancePercent, 0.0)
        assertEquals(
            com.attbot.domain.model.AttendanceLevel.AMBER,
            afterDelete.status,
        )
    }

    @Test
    fun `weekly timetable replace and observe round trip and cascade with semester delete`() = runBlocking {
        val semesterId = graph.semesterRepository.createActiveSemester(semester(weekly = true))
        assertTrue(graph.timetableRepository.getTimetable(semesterId).periodsByDay.isEmpty())

        val timetable = WeeklyTimetable(
            semesterId = semesterId,
            periodsByDay = mapOf(
                DayOfWeek.MONDAY to 6,
                DayOfWeek.WEDNESDAY to 4,
                DayOfWeek.SATURDAY to 0,
            ),
        )
        graph.timetableRepository.replaceTimetable(timetable)
        val loaded = graph.timetableRepository.observeTimetable(semesterId).first()
        assertEquals(timetable, loaded)

        graph.timetableRepository.replaceTimetable(timetable.copy(periodsByDay = mapOf(DayOfWeek.FRIDAY to 3)))
        assertEquals(
            mapOf(DayOfWeek.FRIDAY to 3),
            graph.timetableRepository.getTimetable(semesterId).periodsByDay,
        )

        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, LocalDate.of(2026, 1, 5), 6, 6, now),
        )
        graph.semesterRepository.deleteSemester(semesterId)
        assertNull(graph.semesterRepository.getSemester(semesterId))
        assertNull(graph.attendanceRepository.getRecord(semesterId, LocalDate.of(2026, 1, 5)))
        assertNull(graph.attendanceRepository.getSummary(semesterId))
        assertTrue(graph.timetableRepository.getTimetable(semesterId).periodsByDay.isEmpty())
    }

    @Test
    fun `holiday repository filters by state and enabled dates and feeds the summary cache`() = runBlocking {
        val semesterId = graph.semesterRepository.createActiveSemester(semester())
        val national = Holiday(
            id = "in-national-2026-01-26",
            date = LocalDate.of(2026, 1, 26),
            name = "Republic Day",
            type = HolidayType.NATIONAL,
            source = HolidaySource.BUNDLED,
        )
        val karnataka = Holiday(
            id = "in-ka-2026-01-15",
            date = LocalDate.of(2026, 1, 15),
            name = "Kannada Rajyotsava (test)",
            type = HolidayType.STATE,
            stateCode = "KA",
            source = HolidaySource.BUNDLED,
        )
        val disabledNational = Holiday(
            id = "in-national-2026-01-14",
            date = LocalDate.of(2026, 1, 14),
            name = "Disabled test holiday",
            type = HolidayType.NATIONAL,
            enabled = false,
        )
        graph.holidayRepository.upsertHoliday(national)
        graph.holidayRepository.upsertHoliday(karnataka)
        graph.holidayRepository.upsertHoliday(disabledNational)

        assertEquals(setOf(LocalDate.of(2026, 1, 26)), graph.holidayRepository.observeEnabledHolidayDates("MH").first())
        assertEquals(
            setOf(LocalDate.of(2026, 1, 15), LocalDate.of(2026, 1, 26)),
            graph.holidayRepository.observeEnabledHolidayDates("KA").first(),
        )
        graph.holidayRepository.setHolidayEnabled("in-national-2026-01-26", false)
        assertEquals(emptySet<LocalDate>(), graph.holidayRepository.observeEnabledHolidayDates("MH").first())

        // Summary sees enabled holidays for the selected state (KA): marking Jan 15 becomes inert.
        graph.settingsRepository.updateSettings { it.copy(selectedStateCode = "KA") }
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, LocalDate.of(2026, 1, 15), 6, 6, now),
        )
        graph.attendanceRepository.saveRecord(
            AttendanceRecord.present(semesterId, LocalDate.of(2026, 1, 16), 6, 6, now),
        )
        val summary = graph.attendanceRepository.getSummary(semesterId)!!
        // Jan 26 is disabled and Jan 15 is a KA holiday -> only Jan 16 counts.
        assertEquals(6, summary.conductedPeriods)
        assertEquals(6, summary.attendedPeriods)
    }
}

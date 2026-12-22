package com.attbot.ui.start

import com.attbot.data.local.seed.HolidaySeedParser
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** App-start side effects: holiday seeding and scheduling the midnight widget refresh. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppStartViewModelTest {

    private val clock = FixedTimeProvider(
        LocalDate.of(2026, 1, 12),
        Instant.parse("2026-01-12T08:00:00Z"),
    )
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

    @Test
    fun `start schedules the midnight widget refresh once and seeds bundled holidays`() = runBlocking {
        val vm = graph.startViewModel()

        withTimeout(5_000) {
            while (graph.widgetRefreshScheduler.syncCount == 0) delay(10)
        }
        assertEquals(1, graph.widgetRefreshScheduler.syncCount)

        // Seeding ran once for this new marker, and the bundled rows are present.
        withTimeout(5_000) {
            while (vm.stage.value == AppStage.LOADING) delay(10)
        }
        assertEquals(AppStage.ONBOARDING, vm.stage.value)
        assertTrue(graph.holidayRepository.getAllHolidays().isNotEmpty())
    }

    @Test
    fun `already seeded launch skips parsing but still schedules the widget refresh`() = runBlocking {
        graph.holidaySeedMarker.markSeeded(HolidaySeedParser.SUPPORTED_SCHEMA_VERSION)
        val markCallsBefore = graph.holidaySeedMarker.markCalls

        val vm = graph.startViewModel()

        withTimeout(5_000) {
            while (vm.stage.value == AppStage.LOADING) delay(10)
        }
        assertEquals(1, graph.widgetRefreshScheduler.syncCount)
        assertEquals(markCallsBefore, graph.holidaySeedMarker.markCalls)
        assertTrue(graph.holidayRepository.getAllHolidays().isEmpty())
    }

    @Test
    fun `launch refreshes a stale cached summary once but skips a fresh one`() = runBlocking {
        val semesterId = graph.semesterRepository.createActiveSemester(
            Semester(
                id = 0,
                name = "Semester 5",
                startDate = LocalDate.of(2026, 1, 5),
                endDate = LocalDate.of(2026, 4, 30),
                isActive = true,
                trackingMode = TrackingMode.DAY_WISE,
                periodsPerDayDefault = 1,
                usesWeeklyTimetable = false,
                targetPercentage = 75.0,
                workingDays = setOf(
                    DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
                ),
                createdAt = clock.now(),
            ),
        )
        val staleComputedAt = graph.attendanceRepository.getSummary(semesterId)!!.lastComputed

        // Next day: the cached summary's `today` fields belong to yesterday.
        val nextDay = clock.fixedToday.plusDays(1)
        clock.fixedToday = nextDay
        clock.fixedNow = clock.fixedNow.plusSeconds(86_400)
        graph.startViewModel()

        withTimeout(5_000) {
            while (graph.attendanceRepository.getSummary(semesterId)?.today != nextDay) delay(10)
        }
        val refreshedAt = graph.attendanceRepository.getSummary(semesterId)!!.lastComputed
        assertTrue(refreshedAt != staleComputedAt)

        // A later same-day launch finds the summary fresh and leaves it untouched.
        clock.fixedNow = clock.fixedNow.plusSeconds(3_600)
        graph.startViewModel()
        Thread.sleep(500)
        assertEquals(refreshedAt, graph.attendanceRepository.getSummary(semesterId)!!.lastComputed)
    }
}

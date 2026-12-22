package com.attbot.widget

import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies the in-app widget sync: an initial refresh at start, a refresh after Room writes and
 * settings changes, coalescing of bursts and idempotent start. Uses the real in-memory database and
 * the fake [WidgetUpdater] so no Glance/launcher is involved.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetRefreshObserverTest {

    private val clock = FixedTimeProvider(
        LocalDate.of(2026, 1, 12),
        Instant.parse("2026-01-12T08:00:00Z"),
    )
    private lateinit var graph: TestGraph
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        graph = TestGraph(clock)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @After
    fun tearDown() {
        scope.cancel()
        graph.close()
    }

    private fun observer() = WidgetRefreshObserver(
        database = graph.db,
        settingsRepository = graph.settingsRepository,
        widgetUpdater = graph.widgetUpdater,
        scope = scope,
    )

    private suspend fun awaitUpdates(predicate: (Int) -> Boolean) {
        withTimeout(5_000) {
            while (!predicate(graph.widgetUpdater.updateCount)) delay(20)
        }
    }

    @Test
    fun `start refreshes once and is idempotent`() = runBlocking {
        val observer = observer()
        observer.start()
        awaitUpdates { it >= 1 }
        // Let any coalesced trigger settle, then prove a second start does not add a collector.
        Thread.sleep(400)
        val settled = graph.widgetUpdater.updateCount
        observer.start()
        Thread.sleep(400)
        assertEquals(settled, graph.widgetUpdater.updateCount)
    }

    @Test
    fun `room writes trigger a widget refresh`() = runBlocking {
        val observer = observer()
        observer.start()
        awaitUpdates { it >= 1 }
        val baseline = graph.widgetUpdater.updateCount

        graph.holidayRepository.upsertHoliday(
            Holiday(
                id = "custom-widget-refresh",
                date = LocalDate.of(2026, 1, 13),
                name = "Class picnic",
                type = HolidayType.CUSTOM,
                source = HolidaySource.USER,
            ),
        )

        awaitUpdates { it > baseline }
        assertTrue(graph.widgetUpdater.updateCount > baseline)
    }

    @Test
    fun `settings changes trigger a widget refresh`() = runBlocking {
        val observer = observer()
        observer.start()
        awaitUpdates { it >= 1 }
        val baseline = graph.widgetUpdater.updateCount

        graph.settingsRepository.updateSettings { it.copy(selectedStateCode = "KA") }

        awaitUpdates { it > baseline }
        assertTrue(graph.widgetUpdater.updateCount > baseline)
    }

    @Test
    fun `a burst of writes is coalesced and failures never stop the observer`() = runBlocking {
        graph.widgetUpdater.throwOnUpdate = true
        val observer = observer()
        observer.start()
        awaitUpdates { it >= 1 }
        Thread.sleep(300)
        val baseline = graph.widgetUpdater.updateCount

        graph.settingsRepository.updateSettings { it.copy(selectedStateCode = "KA") }
        graph.settingsRepository.updateSettings { it.copy(selectedStateCode = "MH") }
        graph.settingsRepository.updateSettings { it.copy(selectedStateCode = "TN") }

        awaitUpdates { it > baseline }
        Thread.sleep(400)
        // Three rapid settings writes collapse into a single debounced refresh.
        assertEquals(baseline + 1, graph.widgetUpdater.updateCount)

        // The failed refresh was swallowed and the observer still reacts afterwards.
        graph.widgetUpdater.throwOnUpdate = false
        val afterFailure = graph.widgetUpdater.updateCount
        graph.settingsRepository.updateSettings { it.copy(selectedStateCode = "KA") }
        awaitUpdates { it > afterFailure }
    }
}

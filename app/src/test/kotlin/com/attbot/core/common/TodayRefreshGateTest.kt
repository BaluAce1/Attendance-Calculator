package com.attbot.core.common

import com.attbot.domain.time.TimeProvider
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM test for the resume-refresh gate used by Home, Calendar and Plan. */
class TodayRefreshGateTest {

    private class MutableClock(var day: LocalDate) : TimeProvider {
        override fun now(): Instant = Instant.parse("2026-01-12T08:00:00Z")
        override fun today(): LocalDate = day
    }

    @Test
    fun `first call always refreshes so a new process refreshes its cached today fields`() {
        val gate = TodayRefreshGate(MutableClock(LocalDate.of(2026, 1, 12)))

        assertTrue(gate.shouldRefresh())
    }

    @Test
    fun `same-day resumes are skipped and a date rollover refreshes again`() {
        val clock = MutableClock(LocalDate.of(2026, 1, 12))
        val gate = TodayRefreshGate(clock)

        assertTrue(gate.shouldRefresh())
        assertFalse(gate.shouldRefresh())
        assertFalse(gate.shouldRefresh())

        clock.day = LocalDate.of(2026, 1, 13)
        assertTrue(gate.shouldRefresh())
        assertFalse(gate.shouldRefresh())
    }

    @Test
    fun `moving the clock back to another day also refreshes`() {
        val clock = MutableClock(LocalDate.of(2026, 1, 12))
        val gate = TodayRefreshGate(clock)
        assertTrue(gate.shouldRefresh())

        clock.day = LocalDate.of(2026, 1, 11)
        assertTrue(gate.shouldRefresh())
        assertFalse(gate.shouldRefresh())
    }
}

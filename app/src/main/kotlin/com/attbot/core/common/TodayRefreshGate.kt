package com.attbot.core.common

import com.attbot.domain.time.TimeProvider
import java.time.LocalDate

/**
 * Decides whether an `ON_RESUME` should rebuild a screen's "today"-dependent state.
 *
 * Every resume used to bump a refresh tick (re-subscribing every Room/DataStore flow) **and**
 * recompute the cached summary in a write transaction — even when the day had not changed, which is
 * the overwhelmingly common case. Data changes already arrive through the observed flows, so a
 * resume only needs to do that work when [TimeProvider.today] actually rolled over (or the clock
 * moved backwards). The first call in each process always returns true so the cached summary's
 * `today` fields are refreshed at least once per launch.
 *
 * Not thread-safe on purpose: callers invoke it from the main thread.
 */
class TodayRefreshGate(private val timeProvider: TimeProvider) {

    private var lastDay: LocalDate? = null

    fun shouldRefresh(): Boolean {
        val today = timeProvider.today()
        if (today == lastDay) return false
        lastDay = today
        return true
    }
}

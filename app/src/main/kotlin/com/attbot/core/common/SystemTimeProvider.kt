package com.attbot.core.common

import com.attbot.domain.time.TimeProvider
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Production [TimeProvider] backed by the device clock in the user's default time zone
 * (the local calendar day is what "today" means for attendance).
 */
class SystemTimeProvider(
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) : TimeProvider {
    override fun now(): Instant = Instant.now()
    override fun today(): LocalDate = LocalDate.now(zoneId)
}

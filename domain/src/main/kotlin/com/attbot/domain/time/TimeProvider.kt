package com.attbot.domain.time

import java.time.Instant
import java.time.LocalDate

/**
 * Abstraction over "now" so domain use cases, ViewModels and tests never call
 * [LocalDate.now] / [Instant.now] directly. The production implementation uses the system
 * default time zone (the student's local calendar day).
 */
interface TimeProvider {
    fun now(): Instant
    fun today(): LocalDate
}

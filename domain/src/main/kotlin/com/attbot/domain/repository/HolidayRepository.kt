package com.attbot.domain.repository

import com.attbot.domain.model.Holiday
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Holidays visible to the user: bundled national holidays, bundled holidays of the selected
 * state, and user-created / user-modified entries (with their enabled flags).
 *
 * Implemented in Phase 3; the contract is declared here so higher layers depend on the domain.
 */
interface HolidayRepository {
    /**
     * All holidays relevant to [stateCode] (national + that state + custom), ordered by date,
     * including disabled ones so the management screen can re-enable them.
     */
    fun observeHolidays(stateCode: String?): Flow<List<Holiday>>

    /**
     * Every stored holiday row (national + every state + custom, enabled and disabled). Used by
     * backups so restoring keeps the user's per-holiday toggles even after changing state.
     */
    suspend fun getAllHolidays(): List<Holiday>

    /**
     * Dates of *enabled* holidays that apply to [stateCode]. This is exactly the set passed to
     * [com.attbot.domain.calculator.AttendanceEngine.computeSummary].
     */
    fun observeEnabledHolidayDates(stateCode: String?): Flow<Set<LocalDate>>

    suspend fun getHoliday(id: String): Holiday?

    /** Inserts or replaces a holiday (user-created entries and edited/toggled overrides). */
    suspend fun upsertHoliday(holiday: Holiday)

    suspend fun setHolidayEnabled(holidayId: String, enabled: Boolean)

    /** Deletes a user-created holiday and recomputes the active summary; bundled rows are ignored. */
    suspend fun deleteHoliday(holidayId: String)

    /** Idempotently seeds bundled holiday data into the database (first launch / import). */
    suspend fun ensureBundledHolidaysLoaded()
}

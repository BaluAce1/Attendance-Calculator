package com.attbot.domain.model

import java.time.LocalDate

/**
 * A holiday definition.
 *
 * v1 uses explicit calendar dates (no recurring rules): bundled data ships one entry per date
 * per year, which keeps lookup O(1) by date and makes state/year handling unambiguous.
 *
 * [id] is a stable string so bundled data and backups can be merged deterministically later.
 */
data class Holiday(
    val id: String,
    val date: LocalDate,
    val name: String,
    val type: HolidayType,
    /** ISO 3166-2:IN state code (e.g. "KA", "MH"); required for STATE holidays only. */
    val stateCode: String? = null,
    val year: Int = date.year,
    val enabled: Boolean = true,
    val source: HolidaySource = HolidaySource.BUNDLED,
) {
    init {
        require(id.isNotBlank()) { "Holiday id must not be blank" }
        require(name.isNotBlank()) { "Holiday name must not be blank" }
        require(type != HolidayType.STATE || !stateCode.isNullOrBlank()) {
            "STATE holidays require a stateCode"
        }
        require(type != HolidayType.NATIONAL || stateCode == null) {
            "NATIONAL holidays must not have a stateCode"
        }
    }

    /** True when this holiday applies when [selectedStateCode] is chosen. */
    fun appliesTo(selectedStateCode: String?): Boolean = when (type) {
        HolidayType.NATIONAL -> true
        HolidayType.STATE -> stateCode == selectedStateCode
        HolidayType.CUSTOM -> stateCode == null || stateCode == selectedStateCode
    }
}

enum class HolidayType { NATIONAL, STATE, CUSTOM }

enum class HolidaySource { BUNDLED, USER }

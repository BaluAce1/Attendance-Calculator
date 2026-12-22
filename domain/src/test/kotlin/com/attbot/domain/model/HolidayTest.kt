package com.attbot.domain.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure domain rules for holiday definitions: applicability per state and validation. */
class HolidayTest {

    private val date = LocalDate.of(2026, 1, 26)

    @Test
    fun `national holidays apply to every state selection including none`() {
        val national = Holiday(
            id = "in-national-2026-01-26",
            date = date,
            name = "Republic Day",
            type = HolidayType.NATIONAL,
        )
        assertTrue(national.appliesTo(null))
        assertTrue(national.appliesTo("KA"))
        assertTrue(national.appliesTo("MH"))
    }

    @Test
    fun `state holidays apply only when that exact state is selected`() {
        val karnataka = Holiday(
            id = "in-ka-2026-03-19",
            date = LocalDate.of(2026, 3, 19),
            name = "Ugadi",
            type = HolidayType.STATE,
            stateCode = "KA",
        )
        assertTrue(karnataka.appliesTo("KA"))
        assertFalse(karnataka.appliesTo("MH"))
        assertFalse(karnataka.appliesTo(null))
    }

    @Test
    fun `custom holidays with no state are all-India and with a state follow that state`() {
        val allIndia = Holiday(
            id = "custom-all",
            date = date,
            name = "College fest",
            type = HolidayType.CUSTOM,
            source = HolidaySource.USER,
        )
        assertTrue(allIndia.appliesTo(null))
        assertTrue(allIndia.appliesTo("KA"))
        assertTrue(allIndia.appliesTo("MH"))

        val goaFest = allIndia.copy(id = "custom-ga", stateCode = "GA")
        assertTrue(goaFest.appliesTo("GA"))
        assertFalse(goaFest.appliesTo(null))
        assertFalse(goaFest.appliesTo("KA"))
    }

    @Test
    fun `construction validates id name and holiday type rules`() {
        assertThrows(IllegalArgumentException::class.java) {
            Holiday(id = " ", date = date, name = "Republic Day", type = HolidayType.NATIONAL)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Holiday(id = "x", date = date, name = "  ", type = HolidayType.NATIONAL)
        }
        // STATE requires a non-blank state code.
        assertThrows(IllegalArgumentException::class.java) {
            Holiday(id = "x", date = date, name = "Ugadi", type = HolidayType.STATE, stateCode = null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Holiday(id = "x", date = date, name = "Ugadi", type = HolidayType.STATE, stateCode = " ")
        }
        // NATIONAL must not carry a state code.
        assertThrows(IllegalArgumentException::class.java) {
            Holiday(
                id = "x",
                date = date,
                name = "Republic Day",
                type = HolidayType.NATIONAL,
                stateCode = "KA",
            )
        }
    }

    @Test
    fun `defaults derive year from date and enable bundled rows`() {
        val holiday = Holiday(
            id = "in-national-2026-01-26",
            date = date,
            name = "Republic Day",
            type = HolidayType.NATIONAL,
        )
        assertEquals(2026, holiday.year)
        assertTrue(holiday.enabled)
        assertEquals(HolidaySource.BUNDLED, holiday.source)
    }
}

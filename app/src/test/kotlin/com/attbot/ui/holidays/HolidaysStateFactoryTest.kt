package com.attbot.ui.holidays

import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Pure JVM tests for the holiday-management state factory. */
class HolidaysStateFactoryTest {

    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    private fun national(
        id: String = "in-national-2026-01-26",
        date: LocalDate = LocalDate.of(2026, 1, 26),
        name: String = "Republic Day",
        enabled: Boolean = true,
    ) = Holiday(id = id, date = date, name = name, type = HolidayType.NATIONAL, enabled = enabled)

    @Test
    fun `groups rows by year sorts by date and formats scope labels`() {
        val holidays = listOf(
            national(id = "in-national-2027-01-26", date = LocalDate.of(2027, 1, 26), name = "Republic Day"),
            national(id = "in-national-2026-03-04", date = LocalDate.of(2026, 3, 4), name = "Holi", enabled = false),
            national(),
            Holiday(
                id = "in-ka-2026-03-19",
                date = LocalDate.of(2026, 3, 19),
                name = "Ugadi",
                type = HolidayType.STATE,
                stateCode = "KA",
            ),
            Holiday(
                id = "custom-ka",
                date = LocalDate.of(2026, 6, 15),
                name = "Mysuru fest",
                type = HolidayType.CUSTOM,
                stateCode = "KA",
                source = HolidaySource.USER,
            ),
            Holiday(
                id = "custom-all",
                date = LocalDate.of(2026, 8, 15),
                name = "College fest",
                type = HolidayType.CUSTOM,
                source = HolidaySource.USER,
                enabled = false,
            ),
        )

        val state = HolidaysStateFactory.build(holidays, "KA")
        assertEquals("KA", state.selectedStateCode)
        assertEquals("Karnataka", state.selectedStateName)
        assertEquals("6 holidays · 4 on", state.summaryLine)
        assertNull(state.emptyMessage)
        assertEquals(listOf(2026, 2027), state.groups.map { it.year })
        assertEquals(listOf("2026", "2027"), state.groups.map { it.label })

        val rows = state.groups[0].rows
        assertEquals(
            listOf("in-national-2026-01-26", "in-national-2026-03-04", "in-ka-2026-03-19", "custom-ka", "custom-all"),
            rows.map { it.id },
        )
        val republic = rows[0]
        assertEquals("Republic Day", republic.name)
        assertEquals("Mon, 26 Jan 2026", republic.dateLabel)
        assertEquals("National holiday", republic.scopeLabel)
        assertTrue(republic.enabled)
        assertFalse(republic.canDelete)
        assertEquals("Turn off Republic Day on Mon, 26 Jan 2026", republic.toggleDescription)
        assertEquals("Delete Republic Day", republic.deleteDescription)
        assertEquals("holiday-row-in-national-2026-01-26", republic.rowTestTag)
        assertEquals("holiday-toggle-in-national-2026-01-26", republic.toggleTestTag)
        assertEquals("holiday-delete-in-national-2026-01-26", republic.deleteTestTag)

        val holi = rows[1]
        assertFalse(holi.enabled)
        assertEquals("Turn on Holi on Wed, 4 Mar 2026", holi.toggleDescription)
        assertFalse(holi.canDelete)

        val ugadi = rows[2]
        assertEquals("State holiday · Karnataka", ugadi.scopeLabel)
        assertEquals("Thu, 19 Mar 2026", ugadi.dateLabel)
        assertFalse(ugadi.canDelete)

        val stateCustom = rows[3]
        assertEquals("Custom holiday · Karnataka", stateCustom.scopeLabel)
        assertTrue(stateCustom.canDelete)

        val allIndiaCustom = rows[4]
        assertEquals("Custom holiday · All India", allIndiaCustom.scopeLabel)
        assertFalse(allIndiaCustom.enabled)
        assertTrue(allIndiaCustom.canDelete)
    }

    @Test
    fun `summary pluralises one holiday and empty selection gets an explicit message`() {
        val one = HolidaysStateFactory.build(
            listOf(national()),
            null,
        )
        assertEquals("All India (no state)", one.selectedStateName)
        assertEquals("1 holiday · 1 on", one.summaryLine)
        assertNull(one.emptyMessage)

        val none = HolidaysStateFactory.build(emptyList(), "MH")
        assertEquals("Maharashtra", none.selectedStateName)
        assertEquals("0 holidays · 0 on", none.summaryLine)
        assertTrue(none.groups.isEmpty())
        assertEquals("No holidays apply to Maharashtra yet.", none.emptyMessage)
    }

    @Test
    fun `add dialog scope line follows the selected state`() {
        val allIndia = HolidaysStateFactory.addDialog(null)
        assertEquals("Applies to All India (no state)", allIndia.scopeLine)
        assertEquals("", allIndia.nameText)
        assertEquals("", allIndia.dateText)
        assertEquals("Holiday name", allIndia.nameLabel)
        assertEquals("Date", allIndia.dateLabel)
        assertEquals("YYYY-MM-DD", allIndia.dateHelper)
        assertTrue(allIndia.errors.isEmpty())

        val karnataka = HolidaysStateFactory.addDialog("KA")
        assertEquals("Applies to Karnataka", karnataka.scopeLine)
    }
}

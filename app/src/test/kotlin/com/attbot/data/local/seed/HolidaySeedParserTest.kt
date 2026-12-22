package com.attbot.data.local.seed

import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM tests for the bundled holiday JSON parser/validator (schema version 1). */
class HolidaySeedParserTest {

    private fun json(body: String, schemaVersion: Int = 1): String =
        """{ "schemaVersion": $schemaVersion, "holidays": [ $body ] }"""

    private fun entry(
        id: String = "in-national-2026-01-26",
        date: String = "2026-01-26",
        name: String = "Republic Day",
        type: String = "NATIONAL",
        stateCode: String? = null,
        year: Int? = 2026,
    ): String = buildString {
        append("""{ "id": "$id", "date": "$date", "name": "$name", "type": "$type"""")
        if (stateCode != null) append(""", "stateCode": "$stateCode"""")
        if (year != null) append(""", "year": $year""")
        append(" }")
    }

    private fun assertInvalid(source: String, messageFragment: String? = null) {
        val error = assertThrows(IllegalArgumentException::class.java) {
            HolidaySeedParser.parse(source)
        }
        if (messageFragment != null) {
            assertTrue(
                "Expected message to contain '$messageFragment' but was '${error.message}'",
                error.message.orEmpty().contains(messageFragment),
            )
        }
    }

    @Test
    fun `parses valid national and state entries into bundled enabled holidays`() {
        val parsed = HolidaySeedParser.parse(
            json(
                listOf(
                    entry(),
                    entry(
                        id = "in-ka-2026-03-19",
                        date = "2026-03-19",
                        name = "Ugadi",
                        type = "STATE",
                        stateCode = "KA",
                    ),
                ).joinToString(","),
            ),
        )
        assertEquals(2, parsed.size)
        val national = parsed[0]
        assertEquals("in-national-2026-01-26", national.id)
        assertEquals(LocalDate.of(2026, 1, 26), national.date)
        assertEquals("Republic Day", national.name)
        assertEquals(HolidayType.NATIONAL, national.type)
        assertEquals(null, national.stateCode)
        assertEquals(2026, national.year)
        assertTrue(national.enabled)
        assertEquals(HolidaySource.BUNDLED, national.source)

        val state = parsed[1]
        assertEquals(HolidayType.STATE, state.type)
        assertEquals("KA", state.stateCode)
        assertEquals(LocalDate.of(2026, 3, 19), state.date)
    }

    @Test
    fun `keeps explicit year and trims surrounding name whitespace`() {
        val parsed = HolidaySeedParser.parse(
            json(entry(name = "  Holi  ")),
        )
        assertEquals("Holi", parsed.single().name)
        assertEquals(2026, parsed.single().year)
    }

    @Test
    fun `rejects unsupported schema version and malformed json`() {
        assertInvalid(json(entry(), schemaVersion = 2), "schemaVersion")
        assertInvalid("{ not json", "Invalid holiday seed JSON")
        assertInvalid("""{ "schemaVersion": 1 }""", "Invalid holiday seed JSON")
    }

    @Test
    fun `rejects blank duplicate or missing ids`() {
        assertInvalid(json(entry(id = " ")), "id must not be blank")
        assertInvalid(
            json(listOf(entry(), entry(date = "2026-03-04", name = "Holi")).joinToString(",")),
            "Duplicate holiday id",
        )
        // Missing required id key fails deserialization cleanly.
        assertInvalid(
            """{ "schemaVersion": 1, "holidays": [ { "date": "2026-01-26", "name": "Republic Day", "type": "NATIONAL", "year": 2026 } ] }""",
            "Invalid holiday seed JSON",
        )
    }

    @Test
    fun `rejects blank name invalid date and missing or mismatched year`() {
        assertInvalid(json(entry(name = "  ")), "name must not be blank")
        assertInvalid(json(entry(date = "2026-02-30")), "invalid date")
        assertInvalid(json(entry(date = "26-01-2026")), "invalid date")
        assertInvalid(json(entry(year = null)), "must include year")
        assertInvalid(json(entry(year = 2025)), "does not match date")
    }

    @Test
    fun `rejects unknown holiday type`() {
        assertInvalid(json(entry(type = "REGIONAL")), "unknown type")
        assertInvalid(json(entry(type = "national")), "unknown type")
    }

    @Test
    fun `rejects malformed state codes and enforces type-state rules`() {
        // The date's year is 2026, so the bad state code is the only problem.
        assertInvalid(
            json(entry(id = "in-ka-2026-03-19", date = "2026-03-19", type = "STATE", stateCode = "karnataka", year = 2026)),
            "two-letter ISO code",
        )
        // STATE without stateCode violates Holiday's validation.
        assertInvalid(
            json(entry(id = "in-ka-2026-03-19", date = "2026-03-19", type = "STATE", stateCode = null, year = 2026)),
            "STATE holidays require a stateCode",
        )
        // NATIONAL with a stateCode violates Holiday's validation.
        assertInvalid(json(entry(stateCode = "KA")), "NATIONAL holidays must not have a stateCode")
    }
}

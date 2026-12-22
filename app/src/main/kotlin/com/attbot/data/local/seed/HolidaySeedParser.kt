package com.attbot.data.local.seed

import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Parser/validator for the bundled Indian holiday JSON asset.
 *
 * Format (schemaVersion 1): one explicit entry per date per year with a stable id, so bundled
 * rows merge deterministically with user edits/toggles and future backups. Parsing either returns
 * valid [Holiday] values (source BUNDLED, enabled by default) or throws [IllegalArgumentException]
 * describing the first problem — malformed bundled data can never silently reach the database.
 */
object HolidaySeedParser {

    const val SUPPORTED_SCHEMA_VERSION = 1
    const val BUNDLED_ASSET_NAME = "holidays.json"

    private val json = Json { ignoreUnknownKeys = true }
    private val stateCodePattern = Regex("^[A-Z]{2}$")

    fun parse(source: String): List<Holiday> {
        val file = try {
            json.decodeFromString(HolidaySeedFile.serializer(), source)
        } catch (error: SerializationException) {
            throw IllegalArgumentException("Invalid holiday seed JSON: ${error.message}", error)
        }
        require(file.schemaVersion == SUPPORTED_SCHEMA_VERSION) {
            "Unsupported holiday schemaVersion ${file.schemaVersion}; expected $SUPPORTED_SCHEMA_VERSION"
        }
        val seenIds = HashSet<String>(file.holidays.size * 2)
        return file.holidays.mapIndexed { index, dto ->
            val label = "holiday[$index]"
            require(dto.id.isNotBlank()) { "$label id must not be blank" }
            require(seenIds.add(dto.id)) { "Duplicate holiday id: ${dto.id}" }
            require(dto.name.isNotBlank()) { "$label (${dto.id}) name must not be blank" }
            val date = try {
                LocalDate.parse(dto.date)
            } catch (error: DateTimeParseException) {
                throw IllegalArgumentException("$label (${dto.id}) has invalid date '${dto.date}'", error)
            }
            val year = dto.year
            require(year != null) { "$label (${dto.id}) must include year" }
            require(year == date.year) {
                "$label (${dto.id}) year $year does not match date ${dto.date}"
            }
            val type = HolidayType.entries.firstOrNull { it.name == dto.type }
                ?: throw IllegalArgumentException(
                    "$label (${dto.id}) has unknown type '${dto.type}'",
                )
            val stateCode = dto.stateCode
            require(stateCode == null || stateCodePattern.matches(stateCode)) {
                "$label (${dto.id}) stateCode '$stateCode' must be a two-letter ISO code"
            }
            Holiday(
                id = dto.id,
                date = date,
                name = dto.name.trim(),
                type = type,
                stateCode = stateCode,
                year = year,
                enabled = true,
                source = HolidaySource.BUNDLED,
            )
        }
    }

    @Serializable
    private data class HolidaySeedFile(
        val schemaVersion: Int,
        val holidays: List<HolidaySeedDto>,
    )

    @Serializable
    private data class HolidaySeedDto(
        val id: String,
        val date: String,
        val name: String,
        val type: String,
        val stateCode: String? = null,
        val year: Int? = null,
    )
}

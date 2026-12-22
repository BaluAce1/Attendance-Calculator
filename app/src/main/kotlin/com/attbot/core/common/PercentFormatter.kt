package com.attbot.core.common

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Locale-independent number formatting for attendance values.
 *
 * Always uses [RoundingMode.HALF_UP] and plain dot decimal separators so screenshots, tests and
 * notifications read the same everywhere (no locale-dependent comma). Non-finite inputs can
 * never reach the UI from the calculator, but are defensively rendered as zero.
 */
object PercentFormatter {

    /** `85.0` -> `"85.00"`, `66.666...` -> `"66.67"`. Always two decimals. */
    fun formatPercent(value: Double): String {
        val safe = if (value.isFinite()) value else 0.0
        return BigDecimal.valueOf(safe)
            .setScale(2, RoundingMode.HALF_UP)
            .let { if (it.signum() == 0) BigDecimal.ZERO.setScale(2) else it }
            .toPlainString()
    }

    /** `75.0` -> `"75"`, `77.5` -> `"77.5"`, `66.67` -> `"66.67"`: at most two decimals, no trailing zeros. */
    fun formatTrimmed(value: Double): String {
        val safe = if (value.isFinite()) value else 0.0
        val rounded = BigDecimal.valueOf(safe)
            .setScale(2, RoundingMode.HALF_UP)
            .let { if (it.signum() == 0) BigDecimal.ZERO.setScale(2) else it }
        return rounded.stripTrailingZeros().toPlainString()
    }

    /** `2.28` -> `"+2.28"`, `-10.76` -> `"-10.76"`, `0.0` -> `"0.00"`. Display-consistent with formatted percentages. */
    fun formatSignedDelta(delta: Double): String {
        val safe = if (delta.isFinite()) delta else 0.0
        val rounded = BigDecimal.valueOf(safe).setScale(2, RoundingMode.HALF_UP)
        return when {
            rounded.signum() > 0 -> "+${rounded.toPlainString()}"
            rounded.signum() < 0 -> rounded.toPlainString()
            else -> "0.00"
        }
    }

    /** `51, 60` -> `"51 / 60"`. */
    fun formatCounts(attended: Int, conducted: Int): String = "$attended / $conducted"
}

package com.attbot.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class PercentFormatterTest {

    @Test
    fun `formatPercent always shows two decimals with HALF_UP rounding`() {
        assertEquals("85.00", PercentFormatter.formatPercent(85.0))
        assertEquals("66.67", PercentFormatter.formatPercent(66.66666666666667))
        assertEquals("33.33", PercentFormatter.formatPercent(100.0 / 3.0))
        assertEquals("100.00", PercentFormatter.formatPercent(100.0))
        assertEquals("0.00", PercentFormatter.formatPercent(0.0))
        assertEquals("3.13", PercentFormatter.formatPercent(3.125))
        assertEquals("84.78", PercentFormatter.formatPercent(39.0 / 46.0 * 100.0))
    }

    @Test
    fun `formatPercent never renders negative zero or non-finite input`() {
        assertEquals("0.00", PercentFormatter.formatPercent(-0.0))
        assertEquals("0.00", PercentFormatter.formatPercent(-0.001))
        assertEquals("0.00", PercentFormatter.formatPercent(Double.NaN))
        assertEquals("0.00", PercentFormatter.formatPercent(Double.POSITIVE_INFINITY))
        assertEquals("0.00", PercentFormatter.formatPercent(Double.NEGATIVE_INFINITY))
    }

    @Test
    fun `formatTrimmed drops unnecessary trailing zeros`() {
        assertEquals("75", PercentFormatter.formatTrimmed(75.0))
        assertEquals("100", PercentFormatter.formatTrimmed(100.0))
        assertEquals("0", PercentFormatter.formatTrimmed(0.0))
        assertEquals("0", PercentFormatter.formatTrimmed(-0.0))
        assertEquals("77.5", PercentFormatter.formatTrimmed(77.50))
        assertEquals("33.3", PercentFormatter.formatTrimmed(33.30))
        assertEquals("66.67", PercentFormatter.formatTrimmed(66.666666))
        // At most two decimals are kept, rounded HALF_UP.
        assertEquals("8.13", PercentFormatter.formatTrimmed(8.125))
    }

    @Test
    fun `formatSignedDelta uses explicit plus and minus signs`() {
        assertEquals("+2.28", PercentFormatter.formatSignedDelta(2.282608695652172))
        assertEquals("-10.76", PercentFormatter.formatSignedDelta(-10.76086956521739))
        assertEquals("0.00", PercentFormatter.formatSignedDelta(0.0))
        assertEquals("0.00", PercentFormatter.formatSignedDelta(-0.0))
        assertEquals("0.00", PercentFormatter.formatSignedDelta(0.001))
        assertEquals("0.00", PercentFormatter.formatSignedDelta(-0.001))
        assertEquals("+1.01", PercentFormatter.formatSignedDelta(1.005))
        assertEquals("0.00", PercentFormatter.formatSignedDelta(Double.NaN))
    }

    @Test
    fun `formatCounts renders attended and conducted with a spaced slash`() {
        assertEquals("51 / 60", PercentFormatter.formatCounts(51, 60))
        assertEquals("0 / 0", PercentFormatter.formatCounts(0, 0))
        assertEquals("8 / 8", PercentFormatter.formatCounts(8, 8))
    }
}

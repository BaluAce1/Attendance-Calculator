package com.attbot.domain.calculator

import com.attbot.domain.jan
import com.attbot.domain.model.AttendanceLevel
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.MissLimit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the pure attendance math: percentage, rounding, required-to-target,
 * safe-missable, predictions, status level and invalid-input rejection.
 */
class AttendanceCalculatorTest {

    private val delta = 1e-9

    // ---------------------------------------------------------------------------------------
    // 1. Percentage & rounding
    // ---------------------------------------------------------------------------------------

    @Test
    fun `percentage of normal case uses attended times hundred over conducted`() {
        assertEquals(82.5, AttendanceCalculator.percentage(33, 40), delta)
        assertEquals(50.0, AttendanceCalculator.percentage(1, 2), delta)
        assertEquals(100.0, AttendanceCalculator.percentage(8, 8), delta)
        assertEquals(0.0, AttendanceCalculator.percentage(0, 8), delta)
    }

    @Test
    fun `percentage with zero conducted is zero and never NaN or Infinity`() {
        val result = AttendanceCalculator.percentage(0, 0)
        assertEquals(0.0, result, 0.0)
        assertFalse(result.isNaN())
        assertFalse(result.isInfinite())
    }

    @Test
    fun `rounded percentage rounds HALF_UP to two decimals`() {
        // 1/32 = 3.125% exactly: HALF_UP must give 3.13 (HALF_EVEN would give 3.12).
        assertEquals(3.13, AttendanceCalculator.roundedPercentage(1, 32), 0.0)
        // 3/32 = 9.375% -> 9.38
        assertEquals(9.38, AttendanceCalculator.roundedPercentage(3, 32), 0.0)
        // 2/3 = 66.666...% -> 66.67
        assertEquals(66.67, AttendanceCalculator.roundedPercentage(2, 3), 0.0)
        // 1/3 = 33.333...% -> 33.33
        assertEquals(33.33, AttendanceCalculator.roundedPercentage(1, 3), 0.0)
        // 1/6 = 16.666...% -> 16.67
        assertEquals(16.67, AttendanceCalculator.roundedPercentage(1, 6), 0.0)
        // Exact two-decimal values stay unchanged.
        assertEquals(82.5, AttendanceCalculator.roundedPercentage(33, 40), 0.0)
        assertEquals(75.0, AttendanceCalculator.roundedPercentage(3, 4), 0.0)
        assertEquals(0.0, AttendanceCalculator.roundedPercentage(0, 0), 0.0)
    }

    @Test
    fun `roundPercent rounds generic values HALF_UP and normalises negative zero`() {
        assertEquals(82.35, AttendanceCalculator.roundPercent(82.3456), 0.0)
        assertEquals(84.78, AttendanceCalculator.roundPercent(84.78260869565217), 0.0)
        assertEquals(0.0, AttendanceCalculator.roundPercent(-0.001), 0.0)
        // -0.0 must not survive (it would render as "-0.00").
        assertEquals(0L, AttendanceCalculator.roundPercent(-0.001).toRawBits())
        assertEquals(75.0, AttendanceCalculator.roundPercent(75.0), 0.0)
    }

    @Test
    fun `roundPercent rejects NaN and Infinity`() {
        assertThrows(IllegalArgumentException::class.java) { AttendanceCalculator.roundPercent(Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) { AttendanceCalculator.roundPercent(Double.POSITIVE_INFINITY) }
    }

    // ---------------------------------------------------------------------------------------
    // 2. Invalid inputs
    // ---------------------------------------------------------------------------------------

    @Test
    fun `attended greater than conducted is rejected everywhere`() {
        assertThrows(IllegalArgumentException::class.java) { AttendanceCalculator.percentage(5, 4) }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceCalculator.requiredPeriodsToReachTarget(5, 4, 75.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceCalculator.safeMissablePeriods(5, 4, 75.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceCalculator.predict(5, 4, 1, attendNext = true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceCalculator.statusLevel(5, 4, 75.0)
        }
        assertThrows(IllegalArgumentException::class.java) { AttendanceCalculator.roundedPercentage(5, 4) }
    }

    @Test
    fun `negative counts are rejected`() {
        assertThrows(IllegalArgumentException::class.java) { AttendanceCalculator.percentage(-1, 4) }
        assertThrows(IllegalArgumentException::class.java) { AttendanceCalculator.percentage(0, -1) }
        assertThrows(IllegalArgumentException::class.java) { AttendanceCalculator.percentage(-1, -1) }
    }

    @Test
    fun `invalid target values are rejected`() {
        for (bad in listOf(-0.01, -75.0, 100.01, 150.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertThrows("target=$bad", IllegalArgumentException::class.java) {
                AttendanceCalculator.requiredPeriodsToReachTarget(10, 20, bad)
            }
            assertThrows("target=$bad", IllegalArgumentException::class.java) {
                AttendanceCalculator.safeMissablePeriods(10, 20, bad)
            }
            assertThrows("target=$bad", IllegalArgumentException::class.java) {
                AttendanceCalculator.statusLevel(10, 20, bad)
            }
        }
    }

    @Test
    fun `negative nextPeriods is rejected and zero nextPeriods is a no-op prediction`() {
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceCalculator.predict(33, 40, -1, attendNext = true)
        }
        val prediction = AttendanceCalculator.predict(33, 40, 0, attendNext = true)
        assertEquals(82.5, prediction.projectedPercent, delta)
        assertEquals(0.0, prediction.deltaPercent, 0.0)
        assertEquals(0.0, prediction.deltaPercentRaw, 0.0)
        assertEquals(40, prediction.conductedAfter)
        assertEquals(33, prediction.attendedAfter)
    }

    // ---------------------------------------------------------------------------------------
    // 3. AttendanceRecord validation gate
    // ---------------------------------------------------------------------------------------

    @Test
    fun `record with attended greater than conducted is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceRecord(
                semesterId = 1,
                date = jan(5),
                status = AttendanceStatus.PRESENT,
                periodsPresent = 7,
                periodsTotal = 6,
                updatedAt = com.attbot.domain.T0,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceRecord.present(1, jan(5), periodsTotal = 6, periodsPresent = 7, updatedAt = com.attbot.domain.T0)
        }
    }

    @Test
    fun `record status must agree with its period counts`() {
        val updatedAt = com.attbot.domain.T0
        // PRESENT needs at least one attended period.
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceRecord(1, jan(5), AttendanceStatus.PRESENT, 0, 6, updatedAt = updatedAt)
        }
        // ABSENT cannot carry attended periods.
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceRecord(1, jan(5), AttendanceStatus.ABSENT, 1, 6, updatedAt = updatedAt)
        }
        // Non-conducted states (and the already-included marker) cannot carry periods.
        for (status in listOf(
            AttendanceStatus.ALREADY_INCLUDED,
            AttendanceStatus.HOLIDAY,
            AttendanceStatus.NO_CLASS,
            AttendanceStatus.UNMARKED,
        )) {
            assertThrows("status=$status", IllegalArgumentException::class.java) {
                AttendanceRecord(1, jan(5), status, 0, 6, updatedAt = updatedAt)
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceRecord(1, jan(5), AttendanceStatus.ALREADY_INCLUDED, 1, 1, updatedAt = updatedAt)
        }
        // Valid partial record.
        val partial = AttendanceRecord.present(1, jan(5), periodsTotal = 6, periodsPresent = 4, updatedAt = updatedAt)
        assertTrue(partial.isPartial)
        assertTrue(partial.isCounted)
        assertFalse(AttendanceRecord.present(1, jan(5), 6, 6, updatedAt).isPartial)
        assertTrue(AttendanceRecord.absent(1, jan(5), 6, updatedAt).isCounted)
    }

    @Test
    fun `already included factory is a zero-period marker that is not counted`() {
        val marker = AttendanceRecord.alreadyIncluded(1, jan(5), com.attbot.domain.T0)
        assertEquals(AttendanceStatus.ALREADY_INCLUDED, marker.status)
        assertEquals(0, marker.periodsPresent)
        assertEquals(0, marker.periodsTotal)
        assertFalse(marker.isCounted)
        assertFalse(marker.isPartial)
        assertFalse(marker.status.isAttendanceMarked)
    }

    // ---------------------------------------------------------------------------------------
    // 4. Required periods to reach target
    // ---------------------------------------------------------------------------------------

    @Test
    fun `required periods when below target uses the ceil formula`() {
        // 28/40 = 70%, target 75%: (75*40 - 100*28) / 25 = 8 -> 36/48 = 75%.
        val result = AttendanceCalculator.requiredPeriodsToReachTarget(28, 40, 75.0)
        assertEquals(8, result.neededPeriods)
        assertFalse(result.targetMet)
        assertFalse(result.conductedIsZero)
        assertEquals(70.0, result.currentPercent, delta)
        assertTrue(result.isReachableByAttending)
        // Sanity: the computed number actually reaches target, one fewer does not.
        assertTrue(AttendanceCalculator.percentage(28 + 8, 40 + 8) >= 75.0)
        assertTrue(AttendanceCalculator.percentage(28 + 7, 40 + 7) < 75.0)
    }

    @Test
    fun `required periods rounds up because a fraction of a period cannot be attended`() {
        // 1/3 = 33.33%, target 75%: (225 - 100) / 25 = 5 -> 6/8 = 75% (4 gives 5/7 = 71.43%).
        val result = AttendanceCalculator.requiredPeriodsToReachTarget(1, 3, 75.0)
        assertEquals(5, result.neededPeriods)
        assertTrue(AttendanceCalculator.percentage(1 + 4, 3 + 4) < 75.0)
        assertTrue(AttendanceCalculator.percentage(1 + 5, 3 + 5) >= 75.0)
    }

    @Test
    fun `required periods is zero when exactly at target or above target`() {
        val atTarget = AttendanceCalculator.requiredPeriodsToReachTarget(30, 40, 75.0)
        assertEquals(0, atTarget.neededPeriods)
        assertTrue(atTarget.targetMet)

        val aboveTarget = AttendanceCalculator.requiredPeriodsToReachTarget(33, 40, 75.0)
        assertEquals(0, aboveTarget.neededPeriods)
        assertTrue(aboveTarget.targetMet)

        val perfect = AttendanceCalculator.requiredPeriodsToReachTarget(8, 8, 75.0)
        assertEquals(0, perfect.neededPeriods)
        assertTrue(perfect.targetMet)
    }

    @Test
    fun `required periods with target zero is always zero and met`() {
        val nothing = AttendanceCalculator.requiredPeriodsToReachTarget(0, 0, 0.0)
        assertEquals(0, nothing.neededPeriods)
        assertTrue(nothing.targetMet)
        assertTrue(nothing.conductedIsZero)

        val some = AttendanceCalculator.requiredPeriodsToReachTarget(10, 40, 0.0)
        assertEquals(0, some.neededPeriods)
        assertTrue(some.targetMet)
    }

    @Test
    fun `nothing conducted yet needs one period for any positive target`() {
        for (target in listOf(1.0, 75.0, 99.0, 100.0)) {
            val result = AttendanceCalculator.requiredPeriodsToReachTarget(0, 0, target)
            assertEquals("target=$target", 1, result.neededPeriods)
            assertFalse("target=$target", result.targetMet)
            assertTrue("target=$target", result.conductedIsZero)
            assertEquals(0.0, result.currentPercent, 0.0)
        }
    }

    @Test
    fun `target one hundred is already met at full attendance`() {
        val result = AttendanceCalculator.requiredPeriodsToReachTarget(8, 8, 100.0)
        assertEquals(0, result.neededPeriods)
        assertTrue(result.targetMet)
        assertFalse(result.conductedIsZero)
    }

    @Test
    fun `target one hundred is unreachable after any absence`() {
        // 33/40 = 82.5%: 7 absences already exist. Attending any number k gives
        // (33 + k) / (40 + k) = 1 - 7/(40 + k) < 1, so 100% can never be reached.
        val result = AttendanceCalculator.requiredPeriodsToReachTarget(33, 40, 100.0)
        assertNull(result.neededPeriods)
        assertFalse(result.targetMet)
        assertFalse(result.isReachableByAttending)
        assertFalse(result.conductedIsZero)
        // Even attending 1000 more periods stays below 100%.
        assertTrue(AttendanceCalculator.percentage(33 + 1000, 40 + 1000) < 100.0)
    }

    @Test
    fun `required periods handles decimal targets exactly`() {
        // 1/2 = 50%, target 80%: (160 - 100) / 20 = 3 -> 4/5 = 80%.
        val eighty = AttendanceCalculator.requiredPeriodsToReachTarget(1, 2, 80.0)
        assertEquals(3, eighty.neededPeriods)
        // 1/2 = 50%, target 66.67%: attending 1 gives 2/3 = 66.666...% < 66.67%, so 2 are needed.
        val decimal = AttendanceCalculator.requiredPeriodsToReachTarget(1, 2, 66.67)
        assertEquals(2, decimal.neededPeriods)
        assertTrue(AttendanceCalculator.percentage(2, 3) < 66.67)
        assertTrue(AttendanceCalculator.percentage(3, 4) >= 66.67)
    }

    @Test
    fun `required periods works for high targets`() {
        // 70/80 = 87.5%, target 90%: (7200 - 7000) / 10 = 20 -> 90/100 = 90%.
        val result = AttendanceCalculator.requiredPeriodsToReachTarget(70, 80, 90.0)
        assertEquals(20, result.neededPeriods)
        assertTrue(AttendanceCalculator.percentage(70 + 19, 80 + 19) < 90.0)
        assertTrue(AttendanceCalculator.percentage(70 + 20, 80 + 20) >= 90.0)
    }

    // ---------------------------------------------------------------------------------------
    // 5. Safe missable
    // ---------------------------------------------------------------------------------------

    @Test
    fun `safe missable normal case floors the surplus over target`() {
        // 33/40 = 82.5%, target 75%: (3300 - 3000) / 75 = 4.
        val result = AttendanceCalculator.safeMissablePeriods(33, 40, 75.0)
        assertEquals(MissLimit.Limited(4), result.limit)
        assertFalse(result.currentlyBelowTarget)
        // Missing 4 keeps exactly 75%; missing 5 drops below.
        assertTrue(AttendanceCalculator.percentage(33, 40 + 4) >= 75.0)
        assertTrue(AttendanceCalculator.percentage(33, 40 + 5) < 75.0)
    }

    @Test
    fun `safe missable at target exactly is zero`() {
        val result = AttendanceCalculator.safeMissablePeriods(30, 40, 75.0)
        assertEquals(MissLimit.Limited(0), result.limit)
        assertFalse(result.currentlyBelowTarget)
    }

    @Test
    fun `safe missable when already below target is zero and flagged`() {
        val result = AttendanceCalculator.safeMissablePeriods(28, 40, 75.0)
        assertEquals(MissLimit.Limited(0), result.limit)
        assertTrue(result.currentlyBelowTarget)
    }

    @Test
    fun `safe missable with target zero is unlimited`() {
        for ((attended, conducted) in listOf(0 to 0, 0 to 10, 10 to 40, 40 to 40)) {
            val result = AttendanceCalculator.safeMissablePeriods(attended, conducted, 0.0)
            assertEquals("$attended/$conducted", MissLimit.Unlimited, result.limit)
            assertFalse(result.currentlyBelowTarget)
        }
    }

    @Test
    fun `safe missable with nothing conducted yet is zero`() {
        val result = AttendanceCalculator.safeMissablePeriods(0, 0, 75.0)
        assertEquals(MissLimit.Limited(0), result.limit)
        assertFalse(result.currentlyBelowTarget)
    }

    @Test
    fun `safe missable with full attendance floors properly`() {
        // 8/8 = 100%, target 75%: (800 - 600) / 75 = 2.67 -> 2. Missing 2 gives 8/10 = 80%.
        assertEquals(MissLimit.Limited(2), AttendanceCalculator.safeMissablePeriods(8, 8, 75.0).limit)
        // Target 100%: (800 - 800) / 100 = 0.
        assertEquals(MissLimit.Limited(0), AttendanceCalculator.safeMissablePeriods(8, 8, 100.0).limit)
        // 17/20 = 85%, target 80%: 1.25 -> 1 (17/21 = 80.95%, 17/22 = 77.27%).
        assertEquals(MissLimit.Limited(1), AttendanceCalculator.safeMissablePeriods(17, 20, 80.0).limit)
    }

    // ---------------------------------------------------------------------------------------
    // 6. Predictions
    // ---------------------------------------------------------------------------------------

    @Test
    fun `attend next adds periods to both attended and conducted`() {
        // 33/40, attend 6: 39/46 = 84.7826...% -> 84.78, +2.28 from 82.50%.
        val prediction = AttendanceCalculator.predictAttendNext(33, 40, 6)
        assertTrue(prediction.attendNext)
        assertEquals(6, prediction.periodsAdded)
        assertEquals(39, prediction.attendedAfter)
        assertEquals(46, prediction.conductedAfter)
        assertEquals(82.5, prediction.currentPercent, delta)
        assertEquals(82.5, prediction.currentPercentRounded, 0.0)
        assertEquals(39.0 / 46.0 * 100.0, prediction.projectedPercent, delta)
        assertEquals(84.78, prediction.projectedPercentRounded, 0.0)
        assertEquals(2.28, prediction.deltaPercent, 0.0) // 84.78 - 82.50
        assertEquals(39.0 / 46.0 * 100.0 - 82.5, prediction.deltaPercentRaw, delta) // 2.2826...
    }

    @Test
    fun `miss next adds periods only to conducted`() {
        // 33/40, miss 6: 33/46 = 71.7391...% -> 71.74, -10.76 from 82.50%.
        val prediction = AttendanceCalculator.predictMissNext(33, 40, 6)
        assertFalse(prediction.attendNext)
        assertEquals(33, prediction.attendedAfter)
        assertEquals(46, prediction.conductedAfter)
        assertEquals(33.0 / 46.0 * 100.0, prediction.projectedPercent, delta)
        assertEquals(71.74, prediction.projectedPercentRounded, 0.0)
        assertEquals(-10.76, prediction.deltaPercent, 0.0) // 71.74 - 82.50
        assertEquals(33.0 / 46.0 * 100.0 - 82.5, prediction.deltaPercentRaw, delta) // -10.7608...
    }

    @Test
    fun `prediction from nothing conducted behaves sensibly`() {
        val attend = AttendanceCalculator.predictAttendNext(0, 0, 6)
        assertEquals(100.0, attend.projectedPercent, 0.0)
        assertEquals(100.0, attend.deltaPercent, 0.0)

        val miss = AttendanceCalculator.predictMissNext(0, 0, 6)
        assertEquals(0.0, miss.projectedPercent, 0.0)
        assertEquals(0.0, miss.deltaPercent, 0.0)
    }

    @Test
    fun `prediction delta is display consistent with rounded percentages`() {
        // 5/12 = 41.666...% -> 41.67; attending 1 gives 6/13 = 46.1538...% -> 46.15.
        // Displayed delta = 46.15 - 41.67 = 4.48 (rounding the raw delta would give 4.49).
        val prediction = AttendanceCalculator.predictAttendNext(5, 12, 1)
        assertEquals(41.67, prediction.currentPercentRounded, 0.0)
        assertEquals(46.15, prediction.projectedPercentRounded, 0.0)
        assertEquals(4.48, prediction.deltaPercent, 0.0)
        assertEquals(46.15 - 41.67, prediction.deltaPercent, 1e-9)
        assertEquals(4.487179487, prediction.deltaPercentRaw, 1e-6)
    }

    // ---------------------------------------------------------------------------------------
    // 6b. Remaining-semester projections (Plan)
    // ---------------------------------------------------------------------------------------

    @Test
    fun `project remaining with nothing missed is the best possible finish`() {
        // 51/60 = 85%, 40 periods left, attend all: 91/100 = 91.00%, +6.00.
        val projection = AttendanceCalculator.projectRemaining(51, 60, 40, missedPeriods = 0)
        assertEquals(40, projection.remainingPeriods)
        assertEquals(0, projection.missedPeriods)
        assertEquals(91, projection.attendedAfter)
        assertEquals(100, projection.conductedAfter)
        assertEquals(85.0, projection.currentPercentRounded, 0.0)
        assertEquals(91.0, projection.projectedPercentRounded, 0.0)
        assertEquals(6.0, projection.deltaPercent, 0.0)
        assertEquals(6.0, projection.deltaPercentRaw, delta)
    }

    @Test
    fun `project remaining with partial misses mixes attended and missed periods`() {
        // 51/60, 40 left, miss 10 -> attend 30: 81/100 = 81.00%, -4.00 from 85.00.
        val projection = AttendanceCalculator.projectRemaining(51, 60, 40, missedPeriods = 10)
        assertEquals(10, projection.missedPeriods)
        assertEquals(81, projection.attendedAfter)
        assertEquals(100, projection.conductedAfter)
        assertEquals(81.0, projection.projectedPercentRounded, 0.0)
        assertEquals(-4.0, projection.deltaPercent, 0.0)
        assertEquals(-4.0, projection.deltaPercentRaw, delta)
    }

    @Test
    fun `project remaining with everything missed is the worst possible finish`() {
        // 51/60, 40 left, miss all: 51/100 = 51.00%, -34.00.
        val projection = AttendanceCalculator.projectRemaining(51, 60, 40, missedPeriods = 40)
        assertEquals(51, projection.attendedAfter)
        assertEquals(100, projection.conductedAfter)
        assertEquals(51.0, projection.projectedPercentRounded, 0.0)
        assertEquals(-34.0, projection.deltaPercent, 0.0)
    }

    @Test
    fun `project remaining with zero remaining equals current standing with zero delta`() {
        for (missed in 0..0) {
            val projection = AttendanceCalculator.projectRemaining(33, 40, 0, missedPeriods = missed)
            assertEquals(33, projection.attendedAfter)
            assertEquals(40, projection.conductedAfter)
            assertEquals(82.5, projection.projectedPercentRounded, 0.0)
            assertEquals(0.0, projection.deltaPercent, 0.0)
        }
    }

    @Test
    fun `project remaining from nothing conducted handles best and worst cases`() {
        val best = AttendanceCalculator.projectRemaining(0, 0, 10, missedPeriods = 0)
        assertEquals(10, best.attendedAfter)
        assertEquals(10, best.conductedAfter)
        assertEquals(100.0, best.projectedPercentRounded, 0.0)
        // Nothing conducted currently displays 0.00%, so the display delta is +100.00.
        assertEquals(100.0, best.deltaPercent, 0.0)

        val worst = AttendanceCalculator.projectRemaining(0, 0, 10, missedPeriods = 10)
        assertEquals(0, worst.attendedAfter)
        assertEquals(10, worst.conductedAfter)
        assertEquals(0.0, worst.projectedPercentRounded, 0.0)
        assertEquals(0.0, worst.deltaPercent, 0.0)
    }

    @Test
    fun `project remaining delta is display consistent with rounded percentages`() {
        // 1/3 = 33.33%; remaining 1, miss 1 -> 1/4 = 25.00%; delta = -8.33 (raw -8.333...).
        val projection = AttendanceCalculator.projectRemaining(1, 3, 1, missedPeriods = 1)
        assertEquals(33.33, projection.currentPercentRounded, 0.0)
        assertEquals(25.0, projection.projectedPercentRounded, 0.0)
        assertEquals(-8.33, projection.deltaPercent, 0.0)
        assertEquals(25.0 - 1.0 / 3.0 * 100.0, projection.deltaPercentRaw, delta)
    }

    @Test
    fun `project remaining rejects invalid remaining and missed periods`() {
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceCalculator.projectRemaining(10, 20, -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceCalculator.projectRemaining(10, 20, 5, missedPeriods = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceCalculator.projectRemaining(10, 20, 5, missedPeriods = 6)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceCalculator.projectRemaining(21, 20, 5)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceCalculator.projectRemaining(Int.MAX_VALUE, Int.MAX_VALUE, 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceCalculator.projectRemaining(0, 1, Int.MAX_VALUE, missedPeriods = 0)
        }
    }

    // ---------------------------------------------------------------------------------------
    // 7. Status level (RED / AMBER / GREEN)
    // ---------------------------------------------------------------------------------------

    @Test
    fun `below target is red`() {
        assertEquals(AttendanceLevel.RED, AttendanceCalculator.statusLevel(28, 40, 75.0))
        assertEquals(AttendanceLevel.RED, AttendanceCalculator.statusLevel(749, 1000, 75.0))
        // 14999/20000 = 74.995%, which displays as "75.00" after rounding but is still below 75%.
        assertEquals(AttendanceLevel.RED, AttendanceCalculator.statusLevel(14999, 20000, 75.0))
    }

    @Test
    fun `at target and within two points above is amber`() {
        assertEquals(AttendanceLevel.AMBER, AttendanceCalculator.statusLevel(30, 40, 75.0)) // exactly 75%
        assertEquals(AttendanceLevel.AMBER, AttendanceCalculator.statusLevel(755, 1000, 75.0)) // +0.5
        assertEquals(AttendanceLevel.AMBER, AttendanceCalculator.statusLevel(77, 100, 75.0)) // +2.0 inclusive
        assertEquals(AttendanceLevel.AMBER, AttendanceCalculator.statusLevel(750, 1000, 75.0)) // exact target
    }

    @Test
    fun `more than two points above target is green`() {
        assertEquals(AttendanceLevel.GREEN, AttendanceCalculator.statusLevel(78, 100, 75.0)) // +3.0
        assertEquals(AttendanceLevel.GREEN, AttendanceCalculator.statusLevel(33, 40, 75.0)) // 82.5%
        assertEquals(AttendanceLevel.GREEN, AttendanceCalculator.statusLevel(7701, 10000, 75.0)) // 77.01%
    }

    @Test
    fun `full attendance is green even when target is one hundred`() {
        assertEquals(AttendanceLevel.GREEN, AttendanceCalculator.statusLevel(8, 8, 100.0))
        assertEquals(AttendanceLevel.GREEN, AttendanceCalculator.statusLevel(8, 8, 75.0))
    }

    @Test
    fun `target zero is always green`() {
        assertEquals(AttendanceLevel.GREEN, AttendanceCalculator.statusLevel(0, 0, 0.0))
        assertEquals(AttendanceLevel.GREEN, AttendanceCalculator.statusLevel(0, 10, 0.0))
        assertEquals(AttendanceLevel.GREEN, AttendanceCalculator.statusLevel(10, 40, 0.0))
    }

    @Test
    fun `nothing conducted yet is red for a positive target`() {
        assertEquals(AttendanceLevel.RED, AttendanceCalculator.statusLevel(0, 0, 75.0))
    }

    @Test
    fun `amber margin is configurable and zero margin puts only exact target in amber`() {
        // With a zero-point margin, any value strictly above target is already GREEN.
        assertEquals(AttendanceLevel.GREEN, AttendanceCalculator.statusLevel(76, 100, 75.0, amberMargin = 0.0))
        // Exactly at target is always AMBER (the next miss drops below).
        assertEquals(AttendanceLevel.AMBER, AttendanceCalculator.statusLevel(75, 100, 75.0, amberMargin = 0.0))
        assertEquals(AttendanceLevel.GREEN, AttendanceCalculator.statusLevel(77, 100, 75.0, amberMargin = 1.0))
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceCalculator.statusLevel(76, 100, 75.0, amberMargin = -1.0)
        }
    }

    // ---------------------------------------------------------------------------------------
    // 8. Display conversions
    // ---------------------------------------------------------------------------------------

    @Test
    fun `toDaysAndPeriods splits periods into nominal days and leftover periods`() {
        assertEquals(DayPeriodBreakdown(days = 1, periods = 2), AttendanceCalculator.toDaysAndPeriods(8, 6))
        assertEquals(DayPeriodBreakdown(days = 1, periods = 0), AttendanceCalculator.toDaysAndPeriods(6, 6))
        assertEquals(DayPeriodBreakdown(days = 0, periods = 5), AttendanceCalculator.toDaysAndPeriods(5, 6))
        assertEquals(DayPeriodBreakdown(days = 0, periods = 0), AttendanceCalculator.toDaysAndPeriods(0, 6))
        assertEquals(DayPeriodBreakdown(days = 3, periods = 0), AttendanceCalculator.toDaysAndPeriods(3, 1))
    }

    @Test
    fun `toDaysAndPeriods rejects invalid arguments`() {
        assertThrows(IllegalArgumentException::class.java) { AttendanceCalculator.toDaysAndPeriods(-1, 6) }
        assertThrows(IllegalArgumentException::class.java) { AttendanceCalculator.toDaysAndPeriods(6, 0) }
    }
}

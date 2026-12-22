package com.attbot.domain.calculator

import com.attbot.domain.model.AttendanceLevel
import com.attbot.domain.model.MissLimit
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Pure, deterministic attendance math. No Android imports, no clocks, no I/O.
 *
 * The single canonical unit is **periods** (Int). Day-wise mode maps one day to one period.
 *
 * Exactness: percentage comparisons (target met? below target? within the amber margin?) and
 * the "needed" / "safe missable" divisions use [BigDecimal] built from the integer inputs and
 * the decimal target, so boundary cases like `attended = 30, conducted = 40, target = 75.0`
 * (exactly at target) never flip because of binary floating-point error.
 *
 * Invalid input is rejected with [IllegalArgumentException] through the `requireValid*`
 * guards; no function can return NaN or Infinity.
 */
object AttendanceCalculator {

    /** Default amber ("near risk") margin in percentage points above target. */
    const val DEFAULT_AMBER_MARGIN = 2.0

    private val HUNDRED: BigDecimal = BigDecimal(100)

    // ---------------------------------------------------------------------------------------
    // Validation
    // ---------------------------------------------------------------------------------------

    /**
     * Attended/conducted counts must be non-negative and `attended <= conducted`.
     * This is the "attended > conducted rejected" rule at the calculator boundary.
     */
    fun requireValidCounts(attended: Int, conducted: Int) {
        require(conducted >= 0) { "Conducted periods must be >= 0, was $conducted" }
        require(attended >= 0) { "Attended periods must be >= 0, was $attended" }
        require(attended <= conducted) {
            "Attended periods ($attended) cannot exceed conducted periods ($conducted)"
        }
    }

    /** Target must be a finite percentage in `0..100` (inclusive). */
    fun requireValidTarget(targetPercent: Double) {
        require(targetPercent.isFinite() && targetPercent in 0.0..100.0) {
            "Target percentage must be a finite number between 0 and 100, was $targetPercent"
        }
    }

    // ---------------------------------------------------------------------------------------
    // Percentage
    // ---------------------------------------------------------------------------------------

    /**
     * Raw attendance percentage: `attended * 100.0 / conducted`, or `0.0` when nothing has been
     * conducted yet. Never NaN or Infinity.
     */
    fun percentage(attended: Int, conducted: Int): Double {
        requireValidCounts(attended, conducted)
        return if (conducted == 0) 0.0 else attended * 100.0 / conducted
    }

    /** Rounds any finite value HALF_UP to 2 decimals; normalises `-0.0` to `0.0`. */
    fun roundPercent(value: Double): Double {
        require(value.isFinite()) { "Cannot round a non-finite percentage: $value" }
        val rounded = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP)
        return if (rounded.signum() == 0) 0.0 else rounded.toDouble()
    }

    /**
     * Exact 2-decimal HALF_UP rounding of `attended * 100 / conducted` from the integer inputs.
     * (Rounding the already-lossy `Double` can differ by 0.01 at exact half-way values, e.g.
     * 1/32 = 3.125% must round to 3.13, which exact rational rounding guarantees.)
     */
    fun roundedPercentage(attended: Int, conducted: Int): Double {
        requireValidCounts(attended, conducted)
        return roundedRatio(attended.toLong() * 100L, conducted.toLong())
    }

    /**
     * Exact 2-decimal HALF_UP rounding of `numerator / denominator` (a *percentage* value, i.e.
     * the caller has already multiplied by 100). Returns 0.0 when the denominator is 0.
     */
    fun roundedRatio(numerator: Long, denominator: Long): Double {
        require(numerator >= 0) { "Numerator must be >= 0, was $numerator" }
        require(denominator >= 0) { "Denominator must be >= 0, was $denominator" }
        if (denominator == 0L) return 0.0
        val rounded = BigDecimal.valueOf(numerator)
            .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP)
        return if (rounded.signum() == 0) 0.0 else rounded.toDouble()
    }

    // ---------------------------------------------------------------------------------------
    // Required to reach target
    // ---------------------------------------------------------------------------------------

    /**
     * Abstract number of additional periods the student must attend to reach [targetPercent],
     * assuming every additional conducted period is attended.
     *
     * Rules:
     * - target met now (exact comparison `attended * 100 >= target * conducted`) -> 0.
     * - nothing conducted yet: target 0 -> 0; any target > 0 -> 1 (the first attended class
     *   already gives 100% >= target).
     * - `0 < target < 100`: `ceil((target * conducted - 100 * attended) / (100 - target))`.
     * - `target == 100` with existing absences (`attended < conducted`): `null` — unreachable by
     *   attending more. (Attending `conducted - attended` periods would only bring
     *   `attended == conducted` at that moment; the historical absences stay in the ratio, so
     *   the percentage can approach 100% but never reach it. This differs from the naive
     *   `conducted - attended` shortcut, which would contradict "max possible" results.)
     * - `target == 100`, `attended == conducted > 0`: already met -> 0.
     */
    fun requiredPeriodsToReachTarget(
        attended: Int,
        conducted: Int,
        targetPercent: Double,
    ): RequiredPeriodsResult {
        requireValidCounts(attended, conducted)
        requireValidTarget(targetPercent)

        val currentPercent = percentage(attended, conducted)
        val target = BigDecimal.valueOf(targetPercent)
        val a = BigDecimal(attended)
        val c = BigDecimal(conducted)

        if (conducted == 0) {
            return if (target.signum() == 0) {
                RequiredPeriodsResult(
                    neededPeriods = 0,
                    targetMet = true,
                    conductedIsZero = true,
                    currentPercent = currentPercent,
                    targetPercent = targetPercent,
                )
            } else {
                RequiredPeriodsResult(
                    neededPeriods = 1,
                    targetMet = false,
                    conductedIsZero = true,
                    currentPercent = currentPercent,
                    targetPercent = targetPercent,
                )
            }
        }

        val metNow = a.multiply(HUNDRED).compareTo(target.multiply(c)) >= 0
        if (metNow) {
            return RequiredPeriodsResult(
                neededPeriods = 0,
                targetMet = true,
                conductedIsZero = false,
                currentPercent = currentPercent,
                targetPercent = targetPercent,
            )
        }

        if (target.compareTo(HUNDRED) == 0) {
            // Below 100% with conducted > 0 implies at least one absence: 100% is unreachable.
            return RequiredPeriodsResult(
                neededPeriods = null,
                targetMet = false,
                conductedIsZero = false,
                currentPercent = currentPercent,
                targetPercent = targetPercent,
            )
        }

        val numerator = target.multiply(c).subtract(a.multiply(HUNDRED)) // > 0 here
        val denominator = HUNDRED.subtract(target) // > 0 here
        val needed = numerator.divide(denominator, 0, RoundingMode.CEILING).toIntClamped()
        return RequiredPeriodsResult(
            neededPeriods = needed,
            targetMet = false,
            conductedIsZero = false,
            currentPercent = currentPercent,
            targetPercent = targetPercent,
        )
    }

    // ---------------------------------------------------------------------------------------
    // Safe missable
    // ---------------------------------------------------------------------------------------

    /**
     * How many upcoming periods can be missed while staying at/above [targetPercent]
     * (each missed period adds 1 to conducted and 0 to attended):
     * `floor(max(0, (100 * attended - target * conducted) / target))`.
     *
     * - target <= 0 -> [MissLimit.Unlimited].
     * - already below target -> 0 (miss nothing).
     * - at target exactly -> 0.
     * - `attended == 0` -> 0.
     */
    fun safeMissablePeriods(
        attended: Int,
        conducted: Int,
        targetPercent: Double,
    ): SafeMissableResult {
        requireValidCounts(attended, conducted)
        requireValidTarget(targetPercent)

        val currentPercent = percentage(attended, conducted)
        if (targetPercent <= 0.0) {
            return SafeMissableResult(
                limit = MissLimit.Unlimited,
                currentlyBelowTarget = false,
                currentPercent = currentPercent,
                targetPercent = targetPercent,
            )
        }

        val target = BigDecimal.valueOf(targetPercent)
        val surplus = BigDecimal(attended).multiply(HUNDRED)
            .subtract(target.multiply(BigDecimal(conducted)))
        val belowTarget = surplus.signum() < 0
        val limit = if (surplus.signum() <= 0) {
            MissLimit.Limited(0)
        } else {
            MissLimit.Limited(surplus.divide(target, 0, RoundingMode.FLOOR).toIntClamped())
        }
        return SafeMissableResult(
            limit = limit,
            currentlyBelowTarget = belowTarget,
            currentPercent = currentPercent,
            targetPercent = targetPercent,
        )
    }

    // ---------------------------------------------------------------------------------------
    // Predictions ("what if I attend / miss the next N periods")
    // ---------------------------------------------------------------------------------------

    /**
     * Attend-next projection: `(attended + N) / (conducted + N)`.
     * Miss-next projection: `attended / (conducted + N)`.
     *
     * N = 0 returns the current percentage with a zero delta.
     */
    fun predict(
        attended: Int,
        conducted: Int,
        nextPeriods: Int,
        attendNext: Boolean,
    ): Prediction {
        requireValidCounts(attended, conducted)
        require(nextPeriods >= 0) { "nextPeriods must be >= 0, was $nextPeriods" }
        val conductedAfterLong = conducted.toLong() + nextPeriods.toLong()
        require(conductedAfterLong <= Int.MAX_VALUE) { "conducted + nextPeriods overflows Int" }

        val currentPercent = percentage(attended, conducted)
        val currentPercentRounded = roundedPercentage(attended, conducted)

        val attendedAfter = if (attendNext) attended + nextPeriods else attended
        val conductedAfter = conductedAfterLong.toInt()
        val projectedPercent = percentage(attendedAfter, conductedAfter)
        val projectedPercentRounded = roundedPercentage(attendedAfter, conductedAfter)

        // Display-consistent delta: (new displayed %) - (old displayed %).
        val displayDelta = BigDecimal.valueOf(projectedPercentRounded)
            .subtract(BigDecimal.valueOf(currentPercentRounded))
            .toDouble()
            .let { if (it == 0.0) 0.0 else it }

        return Prediction(
            attendNext = attendNext,
            periodsAdded = nextPeriods,
            attendedAfter = attendedAfter,
            conductedAfter = conductedAfter,
            currentPercent = currentPercent,
            currentPercentRounded = currentPercentRounded,
            projectedPercent = projectedPercent,
            projectedPercentRounded = projectedPercentRounded,
            deltaPercent = displayDelta,
            deltaPercentRaw = projectedPercent - currentPercent,
        )
    }

    fun predictAttendNext(attended: Int, conducted: Int, nextPeriods: Int): Prediction =
        predict(attended, conducted, nextPeriods, attendNext = true)

    fun predictMissNext(attended: Int, conducted: Int, nextPeriods: Int): Prediction =
        predict(attended, conducted, nextPeriods, attendNext = false)

    /**
     * Project the final standing after [remainingPeriods] more periods are
     * conducted, of which [missedPeriods] are missed and the rest (`remainingPeriods - missedPeriods`)
     * are attended.
     *
     * - `missedPeriods == 0` -> best possible finish (attend everything left).
     * - `missedPeriods == remainingPeriods` -> worst possible finish (miss everything left).
     * - `remainingPeriods == 0` -> current standing with a zero delta.
     *
     * Display delta follows the same rule as [predict]: rounded(projected) - rounded(current).
     */
    fun projectRemaining(
        attended: Int,
        conducted: Int,
        remainingPeriods: Int,
        missedPeriods: Int = 0,
    ): RemainingProjection {
        requireValidCounts(attended, conducted)
        require(remainingPeriods >= 0) {
            "remainingPeriods must be >= 0, was $remainingPeriods"
        }
        require(missedPeriods in 0..remainingPeriods) {
            "missedPeriods ($missedPeriods) must be between 0 and remainingPeriods ($remainingPeriods)"
        }
        val conductedAfterLong = conducted.toLong() + remainingPeriods.toLong()
        require(conductedAfterLong <= Int.MAX_VALUE) { "conducted + remainingPeriods overflows Int" }

        val attendedAfterLong = attended.toLong() + (remainingPeriods - missedPeriods).toLong()
        require(attendedAfterLong <= Int.MAX_VALUE) { "attended + attendedRemaining overflows Int" }
        val attendedAfter = attendedAfterLong.toInt()
        val conductedAfter = conductedAfterLong.toInt()

        val currentPercent = percentage(attended, conducted)
        val currentPercentRounded = roundedPercentage(attended, conducted)
        val projectedPercent = percentage(attendedAfter, conductedAfter)
        val projectedPercentRounded = roundedPercentage(attendedAfter, conductedAfter)
        val displayDelta = BigDecimal.valueOf(projectedPercentRounded)
            .subtract(BigDecimal.valueOf(currentPercentRounded))
            .toDouble()
            .let { if (it == 0.0) 0.0 else it }

        return RemainingProjection(
            remainingPeriods = remainingPeriods,
            missedPeriods = missedPeriods,
            attendedAfter = attendedAfter,
            conductedAfter = conductedAfter,
            currentPercent = currentPercent,
            currentPercentRounded = currentPercentRounded,
            projectedPercent = projectedPercent,
            projectedPercentRounded = projectedPercentRounded,
            deltaPercent = displayDelta,
            deltaPercentRaw = projectedPercent - currentPercent,
        )
    }

    // ---------------------------------------------------------------------------------------
    // Status level (gauge colour)
    // ---------------------------------------------------------------------------------------

    /**
     * Classifies the current standing:
     * - RED: `attended * 100 < target * conducted` (this includes "nothing conducted yet" for
     *   any target > 0 — Home renders the empty state separately when conducted == 0).
     * - GREEN: target <= 0, or 100% attendance, or more than [amberMargin] points above target.
     * - AMBER: at/above target but within [amberMargin] points of it (at target exactly counts
     *   as AMBER, because the next miss drops below target).
     */
    fun statusLevel(
        attended: Int,
        conducted: Int,
        targetPercent: Double,
        amberMargin: Double = DEFAULT_AMBER_MARGIN,
    ): AttendanceLevel {
        requireValidCounts(attended, conducted)
        requireValidTarget(targetPercent)
        require(amberMargin.isFinite() && amberMargin >= 0.0) {
            "amberMargin must be a finite number >= 0, was $amberMargin"
        }

        if (targetPercent <= 0.0) return AttendanceLevel.GREEN
        if (conducted == 0) return AttendanceLevel.RED

        val scaledAttended = BigDecimal(attended).multiply(HUNDRED)
        val scaledTarget = BigDecimal.valueOf(targetPercent).multiply(BigDecimal(conducted))
        return when {
            scaledAttended < scaledTarget -> AttendanceLevel.RED
            scaledAttended >= HUNDRED.multiply(BigDecimal(conducted)) -> AttendanceLevel.GREEN
            scaledAttended.subtract(scaledTarget) <=
                BigDecimal.valueOf(amberMargin).multiply(BigDecimal(conducted)) -> AttendanceLevel.AMBER
            else -> AttendanceLevel.GREEN
        }
    }

    // ---------------------------------------------------------------------------------------
    // Unit conversions for display
    // ---------------------------------------------------------------------------------------

    /**
     * Splits [periods] into whole nominal days plus leftover periods using
     * [periodsPerDay] (>= 1). E.g. 8 periods with 6 periods/day -> 1 day + 2 periods.
     */
    fun toDaysAndPeriods(periods: Int, periodsPerDay: Int): DayPeriodBreakdown {
        require(periods >= 0) { "periods must be >= 0, was $periods" }
        require(periodsPerDay >= 1) { "periodsPerDay must be >= 1, was $periodsPerDay" }
        return DayPeriodBreakdown(days = periods / periodsPerDay, periods = periods % periodsPerDay)
    }

    private fun BigDecimal.toIntClamped(): Int =
        if (this > MAX_INT_DECIMAL) Int.MAX_VALUE else this.toInt()

    private val MAX_INT_DECIMAL: BigDecimal = BigDecimal.valueOf(Int.MAX_VALUE.toLong())
}

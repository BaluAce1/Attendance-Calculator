package com.attbot.domain.model

/**
 * How many additional periods the student can miss and still stay at/above target.
 *
 * [Unlimited] is used when the target is 0% (staying at/above 0% is always true, so the
 * question is meaningless). Using a sealed type instead of a magic number keeps that case
 * impossible to confuse with "0 periods can be missed".
 */
sealed interface MissLimit {
    data object Unlimited : MissLimit

    data class Limited(val periods: Int) : MissLimit {
        init {
            require(periods >= 0) { "Safe missable periods must be >= 0, was $periods" }
        }
    }
}

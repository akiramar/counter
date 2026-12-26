package me.tsukanov.counter.domain

import kotlin.math.abs
import kotlin.math.roundToLong

/** A ratio in whole numbers that are easy to read, such as 3:4 or 6:7:4. A part is null if there is nothing to compare. */
data class WholeRatio(val parts: List<Long?>) {
    override fun toString(): String = parts.joinToString(":") { it?.toString() ?: "–" }

    companion object {
        /** How far each part may be from the exact ratio to the smallest one. */
        private const val TOLERANCE = 0.05

        /**
         * The smallest whole numbers that are close enough to the ratio of [totals].
         * Null if there are fewer than two totals, if all are zero or if any is negative.
         */
        fun of(totals: List<Long?>): WholeRatio? {
            val present = totals.filterNotNull()
            if (present.size < 2 || present.any { it < 0 }) {
                return null
            }
            val smallest = present.filter { it > 0 }.minOrNull() ?: return null
            // Ends by 10 at the latest, where rounding changes no part by more than a twentieth
            return generateSequence(1L) { it + 1 }.firstNotNullOf { scale ->
                val exact = totals.map { it?.let { total -> total * scale / smallest.toDouble() } }
                val isClose = exact.filterNotNull().all { abs(it.roundToLong() - it) <= TOLERANCE * it }
                if (isClose) WholeRatio(exact.map { it?.roundToLong() }) else null
            }
        }
    }
}

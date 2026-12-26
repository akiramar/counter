package me.tsukanov.counter.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

/** A ratio in whole numbers that are easy to read, such as 3:4. */
data class WholeRatio(
    val first: Long,
    val second: Long,
) {
    override fun toString(): String = "$first:$second"

    companion object {
        /** How far the whole numbers may be from the exact ratio. */
        private const val TOLERANCE = 0.05

        /** The smallest whole numbers that are close enough to [ratio], or null if it's negative. */
        fun of(ratio: Double): WholeRatio? {
            if (ratio < 0) {
                return null
            }
            if (ratio == 0.0) {
                return WholeRatio(0, 1)
            }
            // At least 1, so that both directions are rounded the same way
            val exact = max(ratio, 1 / ratio)
            val smaller = generateSequence(1L) { it + 1 }.first {
                abs((it * exact).roundToLong() / it.toDouble() - exact) <=
                    TOLERANCE * exact
            }
            val larger = (smaller * exact).roundToLong()
            return if (ratio < 1) WholeRatio(smaller, larger) else WholeRatio(larger, smaller)
        }
    }
}

package me.tsukanov.counter.domain

/** Round numbers for the vertical axis of a chart, from the lowest. Zero is always one of them. */
object ChartScale {
    private const val INTERVALS = 4

    fun ticks(lowest: Long, highest: Long): List<Long> {
        val low = minOf(lowest, 0)
        val high = maxOf(highest, 0)
        if (low == high) {
            return listOf(0, 1)
        }
        val step = step((high - low + INTERVALS - 1) / INTERVALS)
        val first = Math.floorDiv(low, step)
        val last = -Math.floorDiv(-high, step)
        return (first..last).map { it * step }
    }

    /** The first of 1, 2, 5, 10, 20, 50... that is not below [atLeast]. */
    private fun step(atLeast: Long): Long {
        var power = 1L
        while (true) {
            for (factor in longArrayOf(1, 2, 5)) {
                if (factor * power >= atLeast) {
                    return factor * power
                }
            }
            power *= 10
        }
    }
}

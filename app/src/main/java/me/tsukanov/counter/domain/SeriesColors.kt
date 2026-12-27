package me.tsukanov.counter.domain

/** Picks colors for counters that are in one chart, so that no two are the same. */
object SeriesColors {
    /**
     * Counters keep their [own] color, unless an earlier one has the same. The others get the colors from [series] that
     * differ the most from those already picked. If nobody has an own color, they are in the order of [series].
     */
    fun of(own: List<Int?>, series: List<Int>): List<Int> {
        val kept = own.mapIndexed { index, color -> color?.takeIf { own.indexOf(it) == index } }
        if (kept.all { it == null }) {
            return own.indices.map { series[it % series.size] }
        }
        val used = kept.filterNotNull().toMutableList()
        return kept.map { color ->
            color ?: series.maxBy { candidate -> used.minOf { distance(it, candidate) } }.also { used.add(it) }
        }
    }

    private fun distance(first: Int, second: Int): Int = intArrayOf(0, 8, 16).sumOf { shift ->
        val difference = (first shr shift and 0xFF) - (second shr shift and 0xFF)
        difference * difference
    }
}

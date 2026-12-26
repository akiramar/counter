package me.tsukanov.counter.domain

import org.joda.time.LocalDate

/** Totals, monthly averages and ratios of counters by year. */
data class YearlyOverview(
    val counterNames: List<String>,
    val rows: List<Row>,
) {
    /** [cells] are in the order of [counterNames]. A cell is null if its counter didn't exist that year. */
    data class Row(
        val year: Int,
        val cells: List<Cell?>,
    ) {
        /** The first counter's total divided by that of the counter at [index], if there is anything to divide. */
        fun ratioToFirst(index: Int): Double? {
            val first = cells[0] ?: return null
            val other = cells[index] ?: return null
            return if (other.total == 0L) null else first.total.toDouble() / other.total
        }
    }

    data class Cell(
        val total: Long,
        val months: Double,
        val hasSummary: Boolean,
    ) {
        val monthlyAverage: Double get() = total / months
    }

    companion object {
        /**
         * Every year from a counter's first record until [today] gets a row, even if nothing was counted in it.
         * Months that are only partly covered, at the start or now, count as a fraction by days.
         */
        fun of(counterNames: List<String>, records: List<CounterRecord>, today: LocalDate): YearlyOverview {
            val byCounter = records.groupBy { it.counterName }
            val starts = byCounter.mapValues { (_, own) -> own.minOf(::startOf) }
            val firstYear = starts.values.minOrNull()?.year ?: return YearlyOverview(counterNames, emptyList())

            val rows =
                (firstYear..today.year).map { year ->
                    Row(
                        year,
                        counterNames.map { name ->
                            val months = starts[name]?.let { coveredMonths(year, it, today) } ?: 0.0
                            if (months == 0.0) {
                                null
                            } else {
                                val own = byCounter.getValue(name).filter { it.year == year }
                                Cell(own.sumOf { it.value.toLong() }, months, own.any { it is CounterRecord.Summary })
                            }
                        },
                    )
                }
            return YearlyOverview(counterNames, rows)
        }

        private fun startOf(record: CounterRecord): LocalDate = when (record) {
            is CounterRecord.Click -> record.at.toLocalDate()
            is CounterRecord.Correction -> record.at.toLocalDate()
            is CounterRecord.Summary -> record.from.toLocalDate(1)
        }

        /** How many months of [year] lie between [start] and [today], both included. */
        fun coveredMonths(year: Int, start: LocalDate, today: LocalDate): Double = (1..12).sumOf { month ->
            val first = LocalDate(year, month, 1)
            val daysInMonth = first.dayOfMonth().maximumValue
            val last = first.withDayOfMonth(daysInMonth)
            val from = maxOf(first, start)
            val to = minOf(last, today)
            if (from > to) 0.0 else (to.dayOfMonth - from.dayOfMonth + 1).toDouble() / daysInMonth
        }
    }
}

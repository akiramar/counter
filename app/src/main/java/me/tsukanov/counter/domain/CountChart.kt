package me.tsukanov.counter.domain

import org.joda.time.LocalDate
import org.joda.time.YearMonth

/**
 * Records added up for a bar chart. [hidesSummaries] tells that there are totals of a whole year (or several months)
 * whose exact time isn't known, so that they are in none of the [bars].
 */
data class CountChart(
    val bars: List<Bar>,
    val hidesSummaries: Boolean,
) {
    /** [key] is the hour, or the year, month or day in the ISO format. [totals] are in the order of the counters. */
    data class Bar(
        val key: String,
        val totals: List<Long>,
    )

    /** What one bar stands for. */
    enum class Unit {
        /** An hour of the day, on all days together. */
        HOUR,
        DAY,
        MONTH,
        YEAR,
        ;

        /** The day in the same place on the previous or the next page, or null if everything is on one page. */
        fun turn(day: LocalDate, pages: Int): LocalDate? = when (this) {
            DAY -> day.plusMonths(pages)
            MONTH -> day.plusYears(pages)
            HOUR, YEAR -> null
        }

        companion object {
            fun of(name: String?): Unit = entries.firstOrNull { it.name == name } ?: DAY
        }
    }

    companion object {
        /** The first and the last day that a chart of [records] has something to show for. */
        fun range(records: List<CounterRecord>, today: LocalDate): ClosedRange<LocalDate> {
            val first = records.minOfOrNull(::firstDay) ?: today
            val last = records.maxOfOrNull(::firstDay) ?: today
            return minOf(first, today)..maxOf(last, today)
        }

        /**
         * Days are those of the month around [day], months those of its year, and years are all in [range]. [records]
         * can also be of other counters than [names].
         */
        fun of(
            names: List<String>,
            records: List<CounterRecord>,
            unit: Unit,
            day: LocalDate,
            range: ClosedRange<LocalDate>,
        ): CountChart {
            val keys = when (unit) {
                Unit.HOUR -> (0..23).map { it.toString() }
                Unit.DAY -> (1..day.dayOfMonth().maximumValue).map { day.withDayOfMonth(it).toString() }
                Unit.MONTH -> (1..12).map { YearMonth(day.year, it).toString() }
                Unit.YEAR -> (range.start.year..range.endInclusive.year).map { it.toString() }
            }
            val totals = keys.associateWith { LongArray(names.size) }
            var hidesSummaries = false
            for (record in records) {
                val counter = names.indexOf(record.counterName)
                if (counter < 0) {
                    continue
                }
                val key = keyOf(record, unit)
                if (key != null) {
                    totals[key]?.let { it[counter] += record.value.toLong() }
                } else if (record is CounterRecord.Summary) {
                    val isOnPage = when (unit) {
                        Unit.DAY -> YearMonth(day) in record.from..record.to
                        Unit.MONTH -> record.year == day.year
                        else -> true
                    }
                    hidesSummaries = hidesSummaries || isOnPage
                }
            }
            return CountChart(totals.map { (key, sums) -> Bar(key, sums.toList()) }, hidesSummaries)
        }

        /** The key of the bar a record belongs to, or null if its time isn't exact enough for the [unit]. */
        fun keyOf(record: CounterRecord, unit: Unit): String? = when (record) {
            is CounterRecord.Click ->
                if (unit == Unit.HOUR) record.at.hourOfDay.toString() else keyOf(record.at.toLocalDate(), unit)

            // A reset says nothing about the hours in which the user counts
            is CounterRecord.Correction -> if (unit == Unit.HOUR) null else keyOf(record.at.toLocalDate(), unit)

            is CounterRecord.Summary -> when {
                unit == Unit.YEAR -> record.year.toString()
                unit == Unit.MONTH && record.from == record.to -> record.from.toString()
                else -> null
            }
        }

        private fun keyOf(day: LocalDate, unit: Unit): String = when (unit) {
            Unit.DAY -> day.toString()
            Unit.MONTH -> day.toString("yyyy-MM")
            else -> day.toString("yyyy")
        }

        private fun firstDay(record: CounterRecord): LocalDate = when (record) {
            is CounterRecord.Click -> record.at.toLocalDate()
            is CounterRecord.Correction -> record.at.toLocalDate()
            is CounterRecord.Summary -> record.from.toLocalDate(1)
        }
    }
}

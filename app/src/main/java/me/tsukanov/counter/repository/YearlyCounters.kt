package me.tsukanov.counter.repository

import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.IntegerCounter
import org.joda.time.YearMonth

/**
 * Recognizes counters that were kept per year in the original app, such as "2025 P" or "2023 P od 06/2023", and
 * turns them into yearly summaries of one counter ("P").
 */
object YearlyCounters {
    private val NAME = Regex("""\s*(\d{4})\s+(.+?)(?:\s+(?:od|from)\s+(\d{1,2})/(\d{4}))?\s*""")
    private const val FIRST_YEAR = 1970

    data class Split(
        val summaries: List<CounterRecord.Summary>,
        val others: List<IntegerCounter>,
    )

    fun split(counters: List<IntegerCounter>, now: YearMonth): Split {
        val summaries = mutableListOf<CounterRecord.Summary>()
        val others = mutableListOf<IntegerCounter>()
        for (counter in counters) {
            val summary = toSummary(counter, now)
            if (summary == null) others.add(counter) else summaries.add(summary)
        }
        // A counter has one summary per year
        val merged =
            summaries.groupBy { it.counterName to it.year }.values.map { same ->
                same.minBy { it.from }.copy(value = same.sumOf { it.value })
            }
        return Split(merged, others)
    }

    private fun toSummary(counter: IntegerCounter, now: YearMonth): CounterRecord.Summary? {
        val (yearText, name, monthText, monthYearText) = NAME.matchEntire(counter.name)?.destructured ?: return null
        val year = yearText.toInt()
        val month = if (monthText.isEmpty()) 1 else monthText.toInt()
        val lastMonth = if (year == now.year) now.monthOfYear else 12
        if (year !in FIRST_YEAR..now.year || month !in 1..lastMonth) {
            return null
        }
        if (monthYearText.isNotEmpty() && monthYearText.toInt() != year) {
            return null
        }
        return CounterRecord.Summary(name, counter.value, YearMonth(year, month), YearMonth(year, lastMonth))
    }
}

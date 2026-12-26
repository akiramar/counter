package me.tsukanov.counter.domain

import org.joda.time.DateTime
import org.joda.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryStatsTest {
    private val summary = CounterRecord.Summary("P", 29, YearMonth(2023, 6), YearMonth(2023, 12))

    private fun click(at: String) = CounterRecord.Click("P", 2, DateTime(at))

    @Test
    fun noRecords() {
        assertEquals(HistoryStats(0, 0, null, null), HistoryStats.of(emptyList()))
    }

    @Test
    fun timesOfTheFirstAndLastRecord() {
        val records = listOf(click("2025-01-02T10:00:05"), click("2025-03-04T11:30:00"))

        assertEquals(HistoryStats(4, 2, "2025-01-02 10:00", "2025-03-04 11:30"), HistoryStats.of(records))
    }

    @Test
    fun totalsWithoutTimesGiveMonths() {
        assertEquals(HistoryStats(29, 1, "2023-06", "2023-12"), HistoryStats.of(listOf(summary)))

        val laterSummary = summary.copy(from = YearMonth(2024, 1), to = YearMonth(2024, 12))
        val records = listOf(summary, click("2023-08-01T09:00:00"), laterSummary)
        assertEquals(HistoryStats(60, 3, "2023-06", "2023-08-01 09:00"), HistoryStats.of(records))
    }
}

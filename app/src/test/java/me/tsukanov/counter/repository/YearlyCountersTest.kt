package me.tsukanov.counter.repository

import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.IntegerCounter
import org.joda.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class YearlyCountersTest {
    private val now = YearMonth(2026, 11)

    private fun summary(name: String, value: Int, from: String, to: String) =
        CounterRecord.Summary(name, value, YearMonth.parse(from), YearMonth.parse(to))

    @Test
    fun turnsAnExportOfYearlyCountersIntoSummaries() {
        val csv =
            """
            "Name","Value","Last Update"
            "2023 P od 06/2023 ","10",""
            "2023 R od 06/2023","20",""
            "2024 P od 01/2024","30",""
            "2025 P","40","20260101T002544+0100"
            "2026 R","50","20261015T085716+0100"
            """.trimIndent() + "\n"

        val split = YearlyCounters.split(CounterCsv.read(csv).counters, now)

        assertEquals(
            listOf(
                summary("P", 10, "2023-06", "2023-12"),
                summary("R", 20, "2023-06", "2023-12"),
                summary("P", 30, "2024-01", "2024-12"),
                summary("P", 40, "2025-01", "2025-12"),
                summary("R", 50, "2026-01", "2026-11"),
            ),
            split.summaries,
        )
        assertEquals(emptyList<IntegerCounter>(), split.others)
    }

    @Test
    fun leavesOtherCountersAlone() {
        val names = listOf("Laps", "2025", "2027 P", "2023 P od 13/2023", "2023 P od 06/2024", "12345 steps")

        val split = YearlyCounters.split(names.map { IntegerCounter(it, 1) }, now)

        assertEquals(names, split.others.map { it.name })
        assertEquals(emptyList<CounterRecord.Summary>(), split.summaries)
    }

    @Test
    fun addsUpCountersForTheSameYear() {
        val counters = listOf(IntegerCounter("2023 P", 1), IntegerCounter("2023 P od 06/2023", 2))

        assertEquals(
            listOf(summary("P", 3, "2023-01", "2023-12")),
            YearlyCounters.split(counters, now).summaries,
        )
    }
}

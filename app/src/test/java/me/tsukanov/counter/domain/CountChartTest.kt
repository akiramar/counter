package me.tsukanov.counter.domain

import org.joda.time.DateTime
import org.joda.time.LocalDate
import org.joda.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CountChartTest {
    private val today = LocalDate(2026, 12, 26)

    private fun click(name: String, value: Int, at: String) = CounterRecord.Click(name, value, DateTime.parse(at))

    private val records =
        listOf(
            CounterRecord.Summary("P", 100, YearMonth(2024, 1), YearMonth(2024, 12)),
            CounterRecord.Summary("P", 7, YearMonth(2026, 2), YearMonth(2026, 2)),
            click("P", 1, "2026-02-28T23:59:59+01:00"),
            click("P", 2, "2026-12-01T00:00:00+01:00"),
            click("R", 5, "2026-12-01T10:30:00+01:00"),
            click("P", -4, "2026-12-26T10:00:00+01:00"),
            click("Other", 50, "2026-12-26T10:00:00+01:00"),
            CounterRecord.Correction("P", -9, DateTime.parse("2025-06-10T10:00:00+02:00")),
        )

    private fun chart(unit: CountChart.Unit, day: LocalDate = today) =
        CountChart.of(listOf("P", "R"), records, unit, day, CountChart.range(records, today))

    private fun nonZero(chart: CountChart) = chart.bars.filter { bar -> bar.totals.any { it != 0L } }.map {
        it.key to
            it.totals
    }

    @Test
    fun daysAreThoseOfOneMonth() {
        val december = chart(CountChart.Unit.DAY)

        assertEquals(31, december.bars.size)
        assertEquals(listOf("2026-12-01" to listOf(2L, 5L), "2026-12-26" to listOf(-4L, 0L)), nonZero(december))
        assertFalse(december.hidesSummaries)

        val february = chart(CountChart.Unit.DAY, LocalDate(2026, 2, 10))
        assertEquals(28, february.bars.size)
        assertEquals(listOf("2026-02-28" to listOf(1L, 0L)), nonZero(february))
        assertTrue(february.hidesSummaries)
    }

    @Test
    fun monthsHaveSummariesOfASingleMonth() {
        val chart = chart(CountChart.Unit.MONTH)

        assertEquals(12, chart.bars.size)
        assertEquals(listOf("2026-02" to listOf(8L, 0L), "2026-12" to listOf(-2L, 5L)), nonZero(chart))
        assertFalse(chart.hidesSummaries)
        assertTrue(chart(CountChart.Unit.MONTH, LocalDate(2024, 5, 1)).hidesSummaries)
    }

    @Test
    fun yearsHaveEverything() {
        val chart = chart(CountChart.Unit.YEAR)

        assertEquals(
            listOf("2024" to listOf(100L, 0L), "2025" to listOf(-9L, 0L), "2026" to listOf(6L, 5L)),
            chart.bars.map { it.key to it.totals },
        )
        assertFalse(chart.hidesSummaries)
    }

    @Test
    fun hoursAreOfAllDaysWithoutCorrections() {
        val chart = chart(CountChart.Unit.HOUR)

        assertEquals(24, chart.bars.size)
        assertEquals(listOf("0" to listOf(2L, 0L), "10" to listOf(-4L, 5L), "23" to listOf(1L, 0L)), nonZero(chart))
        assertTrue(chart.hidesSummaries)
    }

    @Test
    fun pagesTurnByMonthOrYear() {
        assertEquals(LocalDate(2026, 11, 26), CountChart.Unit.DAY.turn(today, -1))
        assertEquals(LocalDate(2027, 12, 26), CountChart.Unit.MONTH.turn(today, 1))
        assertNull(CountChart.Unit.YEAR.turn(today, 1))
        assertNull(CountChart.Unit.HOUR.turn(today, 1))
        assertEquals(LocalDate(2024, 1, 1)..today, CountChart.range(records, today))
        assertEquals(today..today, CountChart.range(emptyList(), today))
    }

    @Test
    fun scaleHasRoundNumbersAndZero() {
        assertEquals(listOf(0L, 1L), ChartScale.ticks(0, 0))
        assertEquals(listOf(0L, 1L, 2L, 3L), ChartScale.ticks(0, 3))
        assertEquals(listOf(0L, 5L, 10L, 15L, 20L), ChartScale.ticks(1, 17))
        assertEquals(listOf(-5L, 0L, 5L, 10L), ChartScale.ticks(-4, 9))
        assertEquals(listOf(-200L, -150L, -100L, -50L, 0L), ChartScale.ticks(-151, -3))
        assertEquals(0L, ChartScale.ticks(0, Int.MAX_VALUE * 5L).first())
    }

    @Test
    fun goalIsAPercentageOfWhatIsCounted() {
        val goal = Goal(8, CountPeriod.DAY)
        assertEquals(listOf(0, 0, 62, 100, 100), listOf(-3, 0, 5, 8, Int.MAX_VALUE).map(goal::percent))
    }
}

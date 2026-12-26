package me.tsukanov.counter.domain

import org.joda.time.DateTime
import org.joda.time.LocalDate
import org.joda.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YearlyOverviewTest {
    private fun summary(
        name: String,
        value: Int,
        year: Int,
        from: Int = 1,
        to: Int = 12,
    ) = CounterRecord.Summary(name, value, YearMonth(year, from), YearMonth(year, to))

    private fun click(name: String, at: String, value: Int = 1) = CounterRecord.Click(name, value, DateTime.parse(at))

    @Test
    fun partialFirstYearIsAveragedOverItsOwnMonths() {
        val overview =
            YearlyOverview.of(
                listOf("P", "R"),
                listOf(summary("P", 70, 2023, from = 6), summary("R", 35, 2023, from = 6), summary("P", 120, 2024)),
                LocalDate(2025, 1, 1),
            )

        val row = overview.rows[0]
        assertEquals(2023, row.year)
        assertEquals(7.0, row.cells[0]!!.months, 1e-9)
        assertEquals(10.0, row.cells[0]!!.monthlyAverage, 1e-9)
        assertEquals(2.0, row.ratioToFirst(1)!!, 1e-9)
        assertTrue(row.cells[0]!!.hasSummary)
        assertEquals(10.0, overview.rows[1].cells[0]!!.monthlyAverage, 1e-9)
    }

    @Test
    fun currentYearIsAveragedOverMonthsSoFar() {
        val records =
            listOf(summary("P", 100, 2025), summary("P", 24, 2026, to = 3), click("P", "2026-03-10T10:00:00Z"))

        val cell = YearlyOverview.of(listOf("P"), records, LocalDate(2026, 4, 15)).rows[1].cells[0]!!

        assertEquals(25, cell.total)
        assertEquals(3.5, cell.months, 1e-9)
    }

    @Test
    fun minusClicksAndCorrectionsCount() {
        val records =
            listOf(
                click("P", "2026-01-01T10:00:00Z"),
                click("P", "2026-01-02T10:00:00Z", -1),
                CounterRecord.Correction("P", 5, DateTime.parse("2026-01-03T10:00:00Z")),
            )

        val cell = YearlyOverview.of(listOf("P"), records, LocalDate(2026, 1, 31)).rows.single().cells[0]!!

        assertEquals(5, cell.total)
        assertEquals(1.0, cell.months, 1e-9)
        assertFalse(cell.hasSummary)
    }

    @Test
    fun clickCountsInTheLocalYearItWasMadeIn() {
        val records = listOf(click("P", "2026-01-01T00:30:00+01:00"))

        assertEquals(2026, YearlyOverview.of(listOf("P"), records, LocalDate(2026, 1, 1)).rows.single().year)
    }

    @Test
    fun yearsBeforeACounterExistedAreEmptyAndQuietYearsAreZero() {
        val records = listOf(summary("P", 12, 2023), summary("R", 12, 2025))

        val rows = YearlyOverview.of(listOf("P", "R", "Unused"), records, LocalDate(2025, 12, 31)).rows

        assertNull(rows[0].cells[1])
        assertNull(rows[0].ratioToFirst(1))
        assertEquals(0L, rows[1].cells[0]!!.total)
        assertEquals(0.0, rows[2].ratioToFirst(1)!!, 1e-9)
        assertNull(rows[2].cells[2])
    }

    @Test
    fun ratioToZeroIsUndefined() {
        val records = listOf(summary("P", 12, 2025), summary("R", 12, 2024))

        assertNull(YearlyOverview.of(listOf("P", "R"), records, LocalDate(2025, 12, 31)).rows[1].ratioToFirst(1))
    }

    @Test
    fun noRecordsMeansNoRows() {
        assertTrue(YearlyOverview.of(listOf("P"), emptyList(), LocalDate(2025, 1, 1)).rows.isEmpty())
    }

    @Test
    fun onlyTheGivenCountersMatter() {
        val records = listOf(summary("Other", 5, 2020), summary("P", 12, 2025))

        val rows = YearlyOverview.of(listOf("P"), records, LocalDate(2025, 12, 31)).rows

        assertEquals(listOf(2025), rows.map { it.year })
    }

    @Test
    fun sumsCountersAndYears() {
        val records = listOf(summary("P", 24, 2024), summary("P", 12, 2025), summary("R", 6, 2025, from = 7))

        val overview = YearlyOverview.of(listOf("P", "R"), records, LocalDate(2025, 12, 31))

        assertEquals(YearlyOverview.Cell(24, 12.0, true), overview.rows[0].sum)
        assertEquals(YearlyOverview.Cell(18, 12.0, true), overview.rows[1].sum)
        assertEquals(
            listOf(YearlyOverview.Cell(36, 24.0, true), YearlyOverview.Cell(6, 6.0, true)),
            overview.total.cells,
        )
        assertEquals(YearlyOverview.Cell(42, 24.0, true), overview.total.sum)
        assertEquals(6.0, overview.total.ratioToFirst(1)!!, 1e-9)
    }
}

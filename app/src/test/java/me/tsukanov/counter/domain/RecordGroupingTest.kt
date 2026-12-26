package me.tsukanov.counter.domain

import me.tsukanov.counter.domain.RecordGrouping.Row
import me.tsukanov.counter.domain.RecordOrder.Column
import org.joda.time.DateTime
import org.joda.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordGroupingTest {
    private val newestFirst = RecordOrder(Column.COUNTED, descending = true)
    private val records =
        listOf(
            CounterRecord.Summary("P", 40, YearMonth(2026, 1), YearMonth(2026, 11), 1),
            CounterRecord.Summary("P", 7, YearMonth(2026, 12), YearMonth(2026, 12), 2),
            CounterRecord.Click("P", 1, DateTime.parse("2026-12-26T10:00:00Z"), 3),
            // Already the next day in UTC
            CounterRecord.Click("P", 1, DateTime.parse("2026-12-26T23:30:00-05:00"), 4),
            CounterRecord.Click("R", -1, DateTime.parse("2026-12-15T10:00:00Z"), 5),
            CounterRecord.Correction("P", 5, DateTime.parse("2025-03-01T10:00:00Z"), 6),
        )

    /** Groups as "key total-of-P total-of-R", with a + if they are closed, and records as their IDs. */
    private fun rows(grouping: RecordGrouping, vararg toggled: String, order: RecordOrder = newestFirst) =
        grouping.rows(records, order, toggled.toSet()).map {
            when (it) {
                is Row.Entry -> it.record.id.toString()

                is Row.Group ->
                    "${if (it.expanded) "" else "+"}${it.key} ${it.totals["P"] ?: 0} ${it.totals["R"] ?: 0}"
            }
        }

    @Test
    fun ungroupedRecordsAreOnlySorted() {
        assertEquals(newestFirst.sort(records).map { it.id.toString() }, rows(RecordGrouping.NONE))
    }

    @Test
    fun yearsAreClosedAtFirst() {
        assertEquals(listOf("+2026 49 -1", "+2025 5 0"), rows(RecordGrouping.YEAR))
        assertEquals(listOf("+2026 49 -1", "2025 5 0", "6"), rows(RecordGrouping.YEAR, "2025"))
    }

    @Test
    fun monthsAddUpToTheYearTogetherWithUndatedRecords() {
        assertEquals(
            listOf("2026 49 -1", "+2026-12 9 -1", "+2026? 40 0", "2025 5 0", "+2025-03 5 0"),
            rows(RecordGrouping.MONTH),
        )
        assertEquals(
            listOf("2026 49 -1", "+2026-12 9 -1", "2026? 40 0", "1", "+2025 5 0"),
            rows(RecordGrouping.MONTH, "2026?", "2025"),
        )
    }

    @Test
    fun daysAreLocalAndNestedInMonths() {
        assertEquals(
            listOf(
                "2026 49 -1",
                "2026-12 9 -1",
                "2026-12-26 2 0",
                "4",
                "3",
                "+2026-12-15 0 -1",
                "+2026-12? 7 0",
                "+2026? 40 0",
                "2025 5 0",
                "2025-03 5 0",
                "+2025-03-01 5 0",
            ),
            rows(RecordGrouping.DAY, "2026-12-26"),
        )
    }

    @Test
    fun groupsTurnAroundWithTheTimeOnly() {
        val years = rows(RecordGrouping.YEAR)

        assertEquals(years.reversed(), rows(RecordGrouping.YEAR, order = RecordOrder(Column.COUNTED, false)))
        assertEquals(years, rows(RecordGrouping.YEAR, order = RecordOrder(Column.VALUE, false)))
    }
}

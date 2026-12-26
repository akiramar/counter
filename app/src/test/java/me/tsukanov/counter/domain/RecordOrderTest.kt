package me.tsukanov.counter.domain

import android.app.Application
import me.tsukanov.counter.domain.RecordOrder.Column
import org.joda.time.DateTime
import org.joda.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class) // Names are compared by the alphabet of Android
@Config(sdk = [34], application = Application::class)
class RecordOrderTest {
    private fun time(text: String) = DateTime.parse(text)

    private val records =
        listOf(
            CounterRecord.Summary("R", 70, YearMonth(2026, 1), YearMonth(2026, 12), 1, null),
            CounterRecord.Click("P", 1, time("2026-12-26T15:00:00Z"), 2, time("2026-12-26T15:00:00Z")),
            CounterRecord.Click("p2", -1, time("2026-09-13T15:00:00Z"), 3, time("2026-12-27T10:00:00Z")),
            CounterRecord.Correction("P", 5, time("2026-10-05T15:00:00Z"), 4, null),
        )

    private fun ids(column: Column, descending: Boolean) = RecordOrder(column, descending).sort(records).map { it.id }

    @Test
    fun sortsByEveryColumnInBothDirections() {
        assertEquals(listOf(2L, 4L, 3L, 1L), ids(Column.COUNTED, true))
        assertEquals(listOf(1L, 3L, 4L, 2L), ids(Column.COUNTED, false))
        assertEquals(listOf(3L, 2L, 4L, 1L), ids(Column.VALUE, false))
        assertEquals(listOf(1L, 4L, 2L, 3L), ids(Column.VALUE, true))
        assertEquals(listOf(2L, 4L, 3L, 1L), ids(Column.COUNTER, false))
        assertEquals(listOf(1L, 3L, 2L, 4L), ids(Column.COUNTER, true))
    }

    @Test
    fun unknownAddedTimesAreAlwaysLast() {
        assertEquals(listOf(3L, 2L, 4L, 1L), ids(Column.ADDED, true))
        assertEquals(listOf(2L, 3L, 4L, 1L), ids(Column.ADDED, false))
    }

    @Test
    fun tappingAHeaderTurnsTheSameColumnAround() {
        val initial = RecordOrder(Column.COUNTED, true)

        assertEquals(RecordOrder(Column.COUNTED, false), initial.after(Column.COUNTED))
        assertEquals(RecordOrder(Column.COUNTER, false), initial.after(Column.COUNTER))
        assertEquals(RecordOrder(Column.ADDED, true), initial.after(Column.ADDED))
    }
}

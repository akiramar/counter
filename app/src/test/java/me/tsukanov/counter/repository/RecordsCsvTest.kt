package me.tsukanov.counter.repository

import me.tsukanov.counter.domain.CounterRecord
import org.joda.time.DateTime
import org.joda.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordsCsvTest {
    @Test
    fun writesARowForEveryRecord() {
        val records =
            listOf(
                CounterRecord.Summary("P", 70, YearMonth(2023, 6), YearMonth(2023, 12)),
                CounterRecord.Click("P", 1, DateTime.parse("2026-12-26T00:03:05.123+01:00")),
                CounterRecord.Click(
                    "R, č",
                    -1,
                    DateTime.parse("2026-12-26T14:03:06+01:00"),
                    1,
                    DateTime.parse("2026-12-27T09:00:00+01:00"),
                    "Row 5, left",
                ),
                CounterRecord.Correction("P", -5, DateTime.parse("2026-12-27T08:00:00+01:00")),
            )

        val output = StringBuilder()
        RecordsCsv.write(records, output)

        assertEquals(
            Char(0xFEFF) +
                listOf(
                    "Counter,Date,Time,Value,Type,From,To,Added,Note",
                    "P,,,70,summary without times,2023-06,2023-12,,",
                    "P,2026-12-26,00:03:05,1,click,,,,",
                    "\"R, č\",2026-12-26,14:03:06,-1,click,,,2026-12-27 09:00:00,\"Row 5, left\"",
                    "P,2026-12-27,08:00:00,-5,correction,,,,",
                    "",
                ).joinToString("\r\n"),
            output.toString(),
        )
    }
}

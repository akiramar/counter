package me.tsukanov.counter.repository

import me.tsukanov.counter.domain.CounterRecord
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVPrinter
import org.joda.time.DateTime

/** Exports the full history with a row for every click. */
object RecordsCsv {
    fun write(records: List<CounterRecord>, output: Appendable) {
        // Lets spreadsheet apps recognize UTF-8
        output.append(Char(0xFEFF))
        val printer = CSVPrinter(output, CSVFormat.DEFAULT)
        printer.printRecord("Counter", "Date", "Time", "Value", "Type", "From", "To", "Added", "Note")
        for (r in records) {
            when (r) {
                is CounterRecord.Click -> printer.printTimed(r, r.at, "click")

                is CounterRecord.Correction -> printer.printTimed(r, r.at, "correction")

                is CounterRecord.Summary ->
                    printer.printRecord(
                        r.counterName,
                        "",
                        "",
                        r.value,
                        "summary without times",
                        r.from,
                        r.to,
                        added(r),
                        r.note,
                    )
            }
        }
        printer.flush()
    }

    private fun added(record: CounterRecord): String = record.added?.toString("yyyy-MM-dd HH:mm:ss") ?: ""

    private fun CSVPrinter.printTimed(record: CounterRecord, at: DateTime, type: String) {
        printRecord(
            record.counterName,
            at.toString("yyyy-MM-dd"),
            at.toString("HH:mm:ss"),
            record.value,
            type,
            "",
            "",
            added(record),
            record.note,
        )
    }
}

package me.tsukanov.counter.domain

/** Sums up some records. [first] and [last] are times, or months for records without one, and null without records. */
data class HistoryStats(
    val total: Long,
    val count: Int,
    val first: String?,
    val last: String?,
) {
    companion object {
        private const val TIME_FORMAT = "yyyy-MM-dd HH:mm"

        /** [records] have to be in the order in which they count, from the oldest. */
        fun of(records: List<CounterRecord>): HistoryStats = HistoryStats(
            records.sumOf { it.value.toLong() },
            records.size,
            records.firstOrNull()?.let(::start),
            // A total without detailed times doesn't say when the last change was if there is anything better
            (records.lastOrNull { it !is CounterRecord.Summary } ?: records.lastOrNull())?.let(::end),
        )

        private fun start(record: CounterRecord): String = when (record) {
            is CounterRecord.Click -> record.at.toString(TIME_FORMAT)
            is CounterRecord.Correction -> record.at.toString(TIME_FORMAT)
            is CounterRecord.Summary -> record.from.toString()
        }

        private fun end(record: CounterRecord): String =
            if (record is CounterRecord.Summary) record.to.toString() else start(record)
    }
}

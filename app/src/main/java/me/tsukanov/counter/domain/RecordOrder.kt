package me.tsukanov.counter.domain

/** How a table of records is sorted. */
data class RecordOrder(
    val column: Column,
    val descending: Boolean,
) {
    enum class Column { COUNTER, VALUE, COUNTED, ADDED }

    /** The order after tapping the header of [tapped]: the same column turns around, times start from the newest. */
    fun after(tapped: Column): RecordOrder = if (tapped == column) {
        copy(descending = !descending)
    } else {
        RecordOrder(tapped, tapped == Column.COUNTED || tapped == Column.ADDED)
    }

    /** Equal records go from the newest. Records that were added at an unknown time are always last. */
    fun sort(records: List<CounterRecord>): List<CounterRecord> {
        val newestFirst = records.sortedWith(
            compareByDescending<CounterRecord> {
                countedAt(it)
            }.thenByDescending { it.id },
        )
        return when (column) {
            Column.COUNTER -> newestFirst.sortedWith(
                directed(
                    compareBy(String.CASE_INSENSITIVE_ORDER) {
                        it.counterName
                    },
                ),
            )

            Column.VALUE -> newestFirst.sortedWith(directed(compareBy { it.value }))

            Column.COUNTED -> if (descending) newestFirst else newestFirst.reversed()

            Column.ADDED -> {
                val (known, unknown) = newestFirst.partition { it.added != null }
                known.sortedWith(directed(compareBy { it.added!!.millis })) + unknown
            }
        }
    }

    private fun directed(comparator: Comparator<CounterRecord>): Comparator<CounterRecord> =
        if (descending) comparator.reversed() else comparator

    private fun countedAt(record: CounterRecord): Long = when (record) {
        is CounterRecord.Click -> record.at.millis
        is CounterRecord.Correction -> record.at.millis
        is CounterRecord.Summary -> record.from.toLocalDate(1).toDateTimeAtStartOfDay().millis
    }
}

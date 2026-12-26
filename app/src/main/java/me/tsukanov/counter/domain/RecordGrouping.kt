package me.tsukanov.counter.domain

/**
 * How a table of records is grouped by the time they count at. Groups are nested: days are in months, and months in
 * years.
 */
enum class RecordGrouping(private vararg val keyLengths: Int) {
    NONE,
    DAY(4, 7, 10),
    MONTH(4, 7),
    YEAR(4),
    ;

    /**
     * Rows to show, from the newest group unless [order] starts from the oldest records. The innermost groups are
     * closed and the others open, except for the ones in [toggled], which are the other way around.
     */
    fun rows(records: List<CounterRecord>, order: RecordOrder, toggled: Set<String>): List<Row> =
        buildList { addRows(records, "", 0, order, toggled) }

    private fun MutableList<Row>.addRows(
        records: List<CounterRecord>,
        parentKey: String,
        level: Int,
        order: RecordOrder,
        toggled: Set<String>,
    ) {
        if (level == keyLengths.size) {
            order.sort(records).mapTo(this) { Row.Entry(it) }
            return
        }
        val length = keyLengths[level]
        val (dated, undated) = records.partition { dateOf(it).length >= length }
        val oldestFirst = order.column == RecordOrder.Column.COUNTED && !order.descending
        val groups = dated.groupBy { dateOf(it).take(length) }.toSortedMap()
        for (key in if (oldestFirst) groups.keys.toList() else groups.keys.reversed()) {
            val own = groups.getValue(key)
            val expanded = (level < keyLengths.size - 1) != (key in toggled)
            add(Row.Group(key, level, isUndated = false, totals(own), expanded))
            if (expanded) {
                addRows(own, key, level + 1, order, toggled)
            }
        }
        if (undated.isNotEmpty()) {
            val key = "$parentKey?"
            val expanded = key in toggled
            add(Row.Group(key, level, isUndated = true, totals(undated), expanded))
            if (expanded) {
                order.sort(undated).mapTo(this) { Row.Entry(it) }
            }
        }
    }

    private fun totals(records: List<CounterRecord>): Map<String, Long> =
        records.groupBy { it.counterName }.mapValues { (_, own) -> own.sumOf { it.value.toLong() } }

    /** As much of the ISO date as is known. A yearly summary has no days, and usually no single month. */
    private fun dateOf(record: CounterRecord): String = when (record) {
        is CounterRecord.Click -> record.at.toLocalDate().toString()

        is CounterRecord.Correction -> record.at.toLocalDate().toString()

        is CounterRecord.Summary -> if (record.from ==
            record.to
        ) {
            record.from.toString()
        } else {
            record.from.toString("yyyy")
        }
    }

    sealed interface Row {
        /**
         * The heading of a group. [key] is its year, month or day in the ISO format. If [isUndated], the group holds
         * records without a time that is exact enough. [totals] are by counter name.
         */
        data class Group(
            val key: String,
            val level: Int,
            val isUndated: Boolean,
            val totals: Map<String, Long>,
            val expanded: Boolean,
        ) : Row

        data class Entry(val record: CounterRecord) : Row
    }

    companion object {
        fun of(name: String?): RecordGrouping = entries.firstOrNull { it.name == name } ?: NONE
    }
}

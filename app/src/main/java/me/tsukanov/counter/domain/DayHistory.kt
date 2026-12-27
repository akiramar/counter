package me.tsukanov.counter.domain

import org.joda.time.LocalDate
import java.math.BigDecimal

/**
 * What a counter or a group counted day by day, for a calendar. With a [target] a day is reached once its total is as
 * high as that, otherwise once anything was counted on it.
 *
 * @property totals totals of all days that have records
 * @property hidesSummaries whether there are totals of whole months or years, which are on none of the days
 * @property target the daily goal of a counter, or the number of counters if a group's totals say how many were reached
 */
class DayHistory private constructor(
    val totals: Map<LocalDate, BigDecimal>,
    val hidesSummaries: Boolean,
    val target: Int?,
    private val counted: Set<LocalDate>,
) {
    private val reached: Set<LocalDate> =
        if (target == null) counted else totals.filterValues { it >= BigDecimal(target) }.keys

    /** How many days in a row were reached until [today]. Today can still be reached, so it doesn't end the row. */
    fun currentStreak(today: LocalDate): Int {
        val last = if (today in reached) today else today.minusDays(1)
        return generateSequence(last) { it.minusDays(1) }.takeWhile { it in reached }.count()
    }

    fun longestStreak(): Int {
        var longest = 0
        var length = 0
        var previous: LocalDate? = null
        for (day in reached.sorted()) {
            length = if (previous?.plusDays(1) == day) length + 1 else 1
            longest = maxOf(longest, length)
            previous = day
        }
        return longest
    }

    fun isReached(day: LocalDate): Boolean = day in reached

    /** From the first to the last day with records, and always with [today]. */
    fun range(today: LocalDate): ClosedRange<LocalDate> =
        minOf(totals.keys.minOrNull() ?: today, today)..maxOf(totals.keys.maxOrNull() ?: today, today)

    fun month(day: LocalDate): Month {
        val days = (1..day.dayOfMonth().maximumValue).map { day.withDayOfMonth(it) }
        val shown = days.mapNotNull { totals[it] }
        return Month(
            days,
            shown.fold(BigDecimal.ZERO, BigDecimal::add),
            days.count(::isReached),
            (shown.maxOrNull() ?: BigDecimal.ZERO).max(BigDecimal.ZERO),
        )
    }

    data class Month(
        val days: List<LocalDate>,
        val total: BigDecimal,
        val reached: Int,
        val highest: BigDecimal,
    )

    companion object {
        /** [records] are those of one counter. */
        fun of(records: List<CounterRecord>, goal: Goal?): DayHistory {
            val dated = records.mapNotNull { record -> dayOf(record)?.let { it to record } }
            // A reset or an edited value isn't counting, and neither is a click that was taken back
            val counted = sums(dated.filter { it.second is CounterRecord.Click }).filterValues { it != 0L }.keys
            return DayHistory(
                sums(dated).mapValues { BigDecimal(it.value) },
                hidesSummaries = dated.size < records.size,
                target = goal?.takeIf { it.period == CountPeriod.DAY }?.amount,
                counted,
            )
        }

        /** Adds up the counters of [group] every day. [members] are their histories, by name. */
        fun sumOf(group: CounterGroup, members: Map<String, DayHistory>): DayHistory = DayHistory(
            daysOf(members).associateWith { day ->
                group.sumOf(members.mapValues { (_, member) -> member.totals[day]?.toLong() ?: 0 })
            },
            members.values.any { it.hidesSummaries },
            target = null,
            members.values.flatMap { it.counted }.toSet(),
        )

        /** Counts how many of the [members] were reached every day. A day is reached if all of them were. */
        fun shareOf(members: Map<String, DayHistory>): DayHistory = DayHistory(
            daysOf(members).associateWith { day -> BigDecimal(members.values.count { it.isReached(day) }) },
            members.values.any { it.hidesSummaries },
            target = members.size,
            members.values.flatMap { it.counted }.toSet(),
        )

        private fun daysOf(members: Map<String, DayHistory>): Set<LocalDate> =
            members.values.flatMap { it.totals.keys }.toSet()

        private fun sums(dated: List<Pair<LocalDate, CounterRecord>>): Map<LocalDate, Long> =
            dated.groupBy({ it.first }, { it.second.value.toLong() }).mapValues { it.value.sum() }

        private fun dayOf(record: CounterRecord): LocalDate? = when (record) {
            is CounterRecord.Click -> record.at.toLocalDate()
            is CounterRecord.Correction -> record.at.toLocalDate()
            is CounterRecord.Summary -> null
        }
    }
}

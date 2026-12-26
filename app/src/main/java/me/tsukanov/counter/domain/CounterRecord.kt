package me.tsukanov.counter.domain

import org.joda.time.DateTime
import org.joda.time.YearMonth

/** One entry in a counter's history. A counter's value is the sum of its records. */
sealed interface CounterRecord {
    val counterName: String
    val value: Int

    /** The year this record counts towards. */
    val year: Int

    /** A single +1 or -1. */
    data class Click(
        override val counterName: String,
        override val value: Int,
        val at: DateTime,
    ) : CounterRecord {
        override val year: Int get() = at.year
    }

    /** The difference made by a reset, an edited value, a starting value or an imported one. */
    data class Correction(
        override val counterName: String,
        override val value: Int,
        val at: DateTime,
    ) : CounterRecord {
        override val year: Int get() = at.year
    }

    /** A total for (a part of) one year from before the app kept records, without detailed times. */
    data class Summary(
        override val counterName: String,
        override val value: Int,
        val from: YearMonth,
        val to: YearMonth,
    ) : CounterRecord {
        override val year: Int get() = from.year
    }
}

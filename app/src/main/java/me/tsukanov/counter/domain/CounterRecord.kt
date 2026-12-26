package me.tsukanov.counter.domain

import org.joda.time.DateTime
import org.joda.time.YearMonth

/** One entry in a counter's history. A counter's value is the sum of its records. */
sealed interface CounterRecord {
    val counterName: String
    val value: Int

    /** Identifies a stored record. */
    val id: Long?

    /** When the record was really made, or null if that isn't known. */
    val added: DateTime?

    /** What the user wrote about the record, or empty. */
    val note: String

    /** The year this record counts towards. */
    val year: Int

    /** An amount added or, if it is negative, subtracted at once. Usually +1. */
    data class Click(
        override val counterName: String,
        override val value: Int,
        val at: DateTime,
        override val id: Long? = null,
        override val added: DateTime? = null,
        override val note: String = "",
    ) : CounterRecord {
        override val year: Int get() = at.year
    }

    /** The difference made by a reset, an edited value, a starting value or an imported one. */
    data class Correction(
        override val counterName: String,
        override val value: Int,
        val at: DateTime,
        override val id: Long? = null,
        override val added: DateTime? = null,
        override val note: String = "",
    ) : CounterRecord {
        override val year: Int get() = at.year
    }

    /** A total for (a part of) one year from before the app kept records, without detailed times. */
    data class Summary(
        override val counterName: String,
        override val value: Int,
        val from: YearMonth,
        val to: YearMonth,
        override val id: Long? = null,
        override val added: DateTime? = null,
        override val note: String = "",
    ) : CounterRecord {
        override val year: Int get() = from.year
    }
}

package me.tsukanov.counter.domain

import org.joda.time.LocalDate

/** The part of a counter's history that the main screen adds up. */
enum class CountPeriod(private val datePattern: String?) {
    TOTAL(null),
    YEAR("yyyy"),
    MONTH("yyyy-MM"),
    DAY("yyyy-MM-dd"),
    ;

    /** What ISO dates in the period around [day] start with. */
    fun datePrefix(day: LocalDate): String = datePattern?.let { day.toString(it) }.orEmpty()

    companion object {
        fun of(name: String?): CountPeriod = entries.firstOrNull { it.name == name } ?: TOTAL
    }
}

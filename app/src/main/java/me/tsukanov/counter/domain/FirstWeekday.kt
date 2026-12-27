package me.tsukanov.counter.domain

import org.joda.time.DateTimeConstants

/** The day with which weeks start in the calendar. [day] is in Joda-Time's numbering, or null for that of the device. */
enum class FirstWeekday(val day: Int?) {
    SYSTEM(null),
    MONDAY(DateTimeConstants.MONDAY),
    SATURDAY(DateTimeConstants.SATURDAY),
    SUNDAY(DateTimeConstants.SUNDAY),
    ;

    companion object {
        fun of(name: String?): FirstWeekday = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

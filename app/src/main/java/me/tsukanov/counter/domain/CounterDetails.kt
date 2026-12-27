package me.tsukanov.counter.domain

import org.joda.time.DateTime

/**
 * What is known about a counter besides its records. [created] is null for counters from before the app kept it.
 * [step] is how much one press counts. [goal] and [color] are null if the user has set none.
 */
data class CounterDetails(
    val note: String,
    val created: DateTime?,
    val step: Int = 1,
    val goal: Goal? = null,
    val color: CounterColor? = null,
) {
    /** The [name] of the counter, followed by its step unless that is 1. */
    fun title(name: String): String = if (step == 1) name else "$name ($step)"
}

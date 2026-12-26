package me.tsukanov.counter.domain

import org.joda.time.DateTime

/** What is known about a counter besides its records. [created] is null for counters from before the app kept it. */
data class CounterDetails(
    val note: String,
    val created: DateTime?,
)

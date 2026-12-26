package me.tsukanov.counter.domain

import org.joda.time.DateTime

/**
 * Counters the user wants to see together in the overview. A new group has no [id] until it is saved. [created] is set
 * when it is saved for the first time, and is null for groups from before the app kept it.
 */
data class CounterGroup(
    val id: Long?,
    val name: String,
    val counterNames: List<String>,
    val showSum: Boolean,
    val showRatio: Boolean,
    val note: String = "",
    val created: DateTime? = null,
)

package me.tsukanov.counter.domain

/** Counters the user wants to see together in the overview. A new group has no [id] until it is saved. */
data class CounterGroup(
    val id: Long?,
    val name: String,
    val counterNames: List<String>,
    val showSum: Boolean,
    val showRatio: Boolean,
)

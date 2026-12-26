package me.tsukanov.counter.domain

/** An amount the user wants a counter to reach, every day, month or year, or in total. */
data class Goal(
    val amount: Int,
    val period: CountPeriod,
) {
    init {
        require(amount > 0) { "A goal has to be above zero" }
    }

    /** How much of the goal [counted] is, from 0 to 100. */
    fun percent(counted: Int): Int = (counted * 100L / amount).coerceIn(0, 100).toInt()
}

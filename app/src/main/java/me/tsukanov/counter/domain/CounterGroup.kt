package me.tsukanov.counter.domain

import org.joda.time.DateTime
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Counters the user wants to see together. A new group has no [id] until it is saved. [created] is set when it is saved
 * for the first time, and is null for groups from before the app kept it.
 *
 * In the sum, each counter is multiplied by its factor, so that some can be subtracted or weigh more. [factors] has only
 * those that aren't 1. [sumStart] is what there was before anything was counted.
 */
data class CounterGroup(
    val id: Long?,
    val name: String,
    val counterNames: List<String>,
    val showSum: Boolean,
    val showRatio: Boolean,
    val note: String = "",
    val created: DateTime? = null,
    val factors: Map<String, BigDecimal> = emptyMap(),
    val sumName: String = "",
    val sumStart: BigDecimal = BigDecimal.ZERO,
) {
    /** Whether the counters are only added up, without factors. */
    val isPlainSum: Boolean get() = factors.isEmpty()

    /** Whether there is a sum to show. That of a single counter would only repeat it, unless something changes it. */
    val hasSum: Boolean
        get() = showSum && (counterNames.size > 1 || !isPlainSum || sumName.isNotEmpty() || sumStart.signum() != 0)

    fun factorOf(counterName: String): BigDecimal = factors[counterName] ?: BigDecimal.ONE

    /** Adds up [totals] by counter, without [sumStart]. Counters that are missing count as 0. */
    fun sumOf(totals: Map<String, Long>): BigDecimal = tidy(
        counterNames.fold(BigDecimal.ZERO) { sum, name -> sum + factorOf(name) * BigDecimal(totals[name] ?: 0) },
    )

    /** What there is now, if [totals] are those of all time. */
    fun balanceOf(totals: Map<String, Long>): BigDecimal = tidy(sumStart + sumOf(totals))

    companion object {
        const val DECIMALS: Int = 4
        private val LIMIT = BigDecimal(1_000_000_000)

        /** Reads a number with a decimal point or comma. Returns null if it isn't one, or is too long or too large. */
        fun parseNumber(text: String): BigDecimal? {
            val number = text.trim().replace(',', '.').replace('\u2212', '-').toBigDecimalOrNull() ?: return null
            return tidy(number).takeIf { it.scale() <= DECIMALS && it.abs() <= LIMIT }
        }

        /** Writes equal numbers in the same way: 1.50 as 1.5, and 100 without an exponent. */
        private fun tidy(number: BigDecimal): BigDecimal {
            if (number.signum() == 0) {
                return BigDecimal.ZERO
            }
            val stripped = number.stripTrailingZeros()
            return if (stripped.scale() < 0) stripped.setScale(0, RoundingMode.UNNECESSARY) else stripped
        }
    }
}

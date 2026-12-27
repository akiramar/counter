package me.tsukanov.counter.view

import android.content.Context
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CounterGroup
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.text.NumberFormat

/** How sums of groups and their factors are written. */
object GroupNumbers {
    fun format(number: BigDecimal): String =
        NumberFormat.getNumberInstance().apply { maximumFractionDigits = CounterGroup.DECIMALS }.format(number)

    /** Without separators of thousands, for a field in which the number can be changed. */
    fun toEdit(number: BigDecimal): String =
        number.toPlainString().replace('.', DecimalFormatSymbols.getInstance().decimalSeparator)

    fun sumName(context: Context, group: CounterGroup): String =
        group.sumName.ifEmpty { context.getString(R.string.overview_sum) }

    /** The counters of a group, with the factors that aren't 1. */
    fun describe(group: CounterGroup): String = group.counterNames.joinToString { describe(group, it) }

    fun describe(group: CounterGroup, counterName: String): String =
        group.factors[counterName]?.let { "$counterName × ${format(it)}" } ?: counterName
}

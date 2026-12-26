package me.tsukanov.counter.view

import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.button.MaterialButtonToggleGroup
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CountPeriod
import me.tsukanov.counter.domain.Goal

/** The fields for the goal of a counter. The period can be chosen once there is an amount. */
class GoalInput(
    view: View,
    goal: Goal?,
) {
    private val input: EditText = view.findViewById(R.id.edit_goal)
    private val toggle: MaterialButtonToggleGroup = view.findViewById(R.id.periodToggle)

    private val amount: Int get() = input.text.toString().toIntOrNull() ?: 0

    /** The goal as entered, or null if there is none. */
    val goal: Goal?
        get() = amount.takeIf { it > 0 }?.let { amount ->
            Goal(amount, CountingFragment.PERIOD_BUTTONS.entries.first { it.value == toggle.checkedButtonId }.key)
        }

    init {
        // A goal is for every day, not only for today
        view.findViewById<TextView>(R.id.periodDay).setText(R.string.grouping_day)
        toggle.check(CountingFragment.PERIOD_BUTTONS.getValue(goal?.period ?: CountPeriod.DAY))
        input.doAfterTextChanged { showPeriods() }
        input.setText(goal?.amount?.toString().orEmpty())
        showPeriods()
    }

    private fun showPeriods() {
        toggle.visibility = if (amount > 0) View.VISIBLE else View.GONE
    }
}

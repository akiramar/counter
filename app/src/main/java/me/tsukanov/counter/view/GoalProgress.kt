package me.tsukanov.counter.view

import android.view.View
import android.widget.TextView
import com.google.android.material.progressindicator.LinearProgressIndicator
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CountPeriod
import me.tsukanov.counter.domain.Goal
import org.joda.time.LocalDate
import java.text.NumberFormat

/**
 * Shows how close a counter is to its [goal], in the period of the goal. Without a goal it takes no space. The bar can
 * have the [shades] of the counter.
 */
class GoalProgress(
    view: View,
    private val goal: Goal?,
    shades: CounterShades? = null,
) {
    private val text: TextView = view.findViewById(R.id.goalText)
    private val bar: LinearProgressIndicator = view.findViewById(R.id.goalBar)

    init {
        view.findViewById<View>(R.id.goalView).visibility = if (goal == null) View.GONE else View.VISIBLE
        if (shades != null) {
            bar.setIndicatorColor(shades.accent(view.context))
            bar.trackColor = shades.track(view.context)
        }
    }

    fun update(counterName: String, today: LocalDate) {
        if (goal == null) {
            return
        }
        val counted = CounterApplication.component!!.localStorage()!!.sum(counterName, goal.period, today)
        val format = NumberFormat.getIntegerInstance()
        val progress =
            text.context.getString(LABELS.getValue(goal.period), format.format(counted), format.format(goal.amount))
        text.text = if (counted >= goal.amount) "$progress ✓" else progress
        bar.setProgressCompat(goal.percent(counted), false)
    }

    private companion object {
        val LABELS =
            mapOf(
                CountPeriod.TOTAL to R.string.goal_progress_total,
                CountPeriod.YEAR to R.string.goal_progress_year,
                CountPeriod.MONTH to R.string.goal_progress_month,
                CountPeriod.DAY to R.string.goal_progress_day,
            )
    }
}

package me.tsukanov.counter.view.dialogs

import android.app.Dialog
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CountPeriod
import me.tsukanov.counter.domain.HistoryStats
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import me.tsukanov.counter.view.GroupNumbers
import org.joda.time.DateTime
import java.text.NumberFormat

/** Shows what is known about a counter or a group of counters, with its note. */
class InfoDialog : DialogFragment() {
    private val storage get() = CounterApplication.component!!.localStorage()!!

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val counterName = requireArguments().getString(ARGUMENT_COUNTER_NAME)
        val rows = if (counterName != null) counterRows(counterName) else groupRows()

        val view = layoutInflater.inflate(R.layout.dialog_info, null)
        val list = view.findViewById<LinearLayout>(R.id.info_rows)
        rows.forEach { (labelId, value) -> list.addView(row(list, labelId, value)) }
        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (counterName != null) R.string.counter_info else R.string.group_info)
            .setView(view)
            .setPositiveButton(android.R.string.ok, null)
            .create()
    }

    private fun row(parent: ViewGroup, labelId: Int, value: String): View {
        val view = layoutInflater.inflate(R.layout.info_row, parent, false)
        view.findViewById<TextView>(R.id.info_label).setText(labelId)
        view.findViewById<TextView>(R.id.info_value).text = value
        return view
    }

    private fun counterRows(name: String): List<Pair<Int, String>> {
        val details =
            try {
                storage.readDetails(name)
            } catch (e: MissingCounterException) {
                return emptyList()
            }
        val stats = statsOf(listOf(name))
        return listOf(R.string.dialog_edit_name to name, R.string.overview_total to format(stats.total)) +
            (R.string.counter_step to format(details.step.toLong())) +
            listOfNotNull(
                details.goal?.let {
                    R.string.goal to "${format(it.amount.toLong())} · ${getString(GOAL_PERIODS.getValue(it.period))}"
                },
            ) +
            history(details.created, stats) + (R.string.note to details.note.ifEmpty { NOTHING })
    }

    private fun groupRows(): List<Pair<Int, String>> {
        val id = requireArguments().getLong(ARGUMENT_GROUP_ID)
        val group = storage.readGroups().find { it.id == id } ?: return emptyList()
        val records = storage.readRecords(group.counterNames)
        val stats = HistoryStats.of(records)
        val totals = records.groupBy { it.counterName }.mapValues { (_, own) -> own.sumOf { it.value.toLong() } }
        return listOfNotNull(
            R.string.dialog_edit_name to group.name,
            R.string.group_counters to GroupNumbers.describe(group),
            (R.string.group_sum_start to GroupNumbers.format(group.sumStart))
                .takeIf { group.hasSum && group.sumStart.signum() != 0 },
            (R.string.overview_sum to listOf(group.sumName, GroupNumbers.format(group.balanceOf(totals))))
                .takeIf { group.hasSum }
                ?.let { (label, sum) -> label to sum.filter { it.isNotEmpty() }.joinToString(": ") },
        ) + history(group.created, stats) + (R.string.note to group.note.ifEmpty { NOTHING })
    }

    private fun statsOf(names: List<String>): HistoryStats = HistoryStats.of(storage.readRecords(names))

    private fun history(created: DateTime?, stats: HistoryStats): List<Pair<Int, String>> = listOf(
        R.string.info_created to
            (created?.toString("yyyy-MM-dd HH:mm") ?: getString(R.string.record_added_unknown)),
        R.string.info_first_record to (stats.first ?: NOTHING),
        R.string.info_last_changed to (stats.last ?: NOTHING),
        R.string.info_records to format(stats.count.toLong()),
    )

    private fun format(number: Long): String = NumberFormat.getIntegerInstance().format(number)

    companion object {
        const val TAG: String = "InfoDialog"
        private const val ARGUMENT_COUNTER_NAME = "counterName"
        private const val ARGUMENT_GROUP_ID = "groupId"
        private const val NOTHING = "–"
        private val GOAL_PERIODS =
            mapOf(
                CountPeriod.TOTAL to R.string.period_total,
                CountPeriod.YEAR to R.string.period_year,
                CountPeriod.MONTH to R.string.period_month,
                CountPeriod.DAY to R.string.grouping_day,
            )

        fun forCounter(name: String): InfoDialog = InfoDialog().apply {
            arguments = Bundle().apply { putString(ARGUMENT_COUNTER_NAME, name) }
        }

        fun forGroup(id: Long): InfoDialog = InfoDialog().apply {
            arguments = Bundle().apply { putLong(ARGUMENT_GROUP_ID, id) }
        }
    }
}

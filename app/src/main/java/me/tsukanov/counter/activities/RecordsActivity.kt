package me.tsukanov.counter.activities

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButtonToggleGroup
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.CountChart
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.RecordGrouping
import me.tsukanov.counter.domain.RecordGrouping.Row
import me.tsukanov.counter.domain.RecordOrder
import me.tsukanov.counter.domain.RecordOrder.Column
import me.tsukanov.counter.view.GroupNumbers
import me.tsukanov.counter.view.Themes
import me.tsukanov.counter.view.dialogs.RecordDialog
import org.joda.time.DateTime
import org.joda.time.LocalDate
import java.text.SimpleDateFormat
import java.util.Locale

/** Shows the records behind one row of the overview in a sortable table, and lets the user correct them. */
class RecordsActivity : MenuActivity() {
    private lateinit var adapter: RecordsAdapter
    private var order = RecordOrder(Column.COUNTED, descending = true)
    private var grouping = RecordGrouping.NONE

    /** Keys of the groups that the user opened or closed. */
    private val toggledGroups = mutableSetOf<String>()

    private val year: Int? get() = intent.getIntExtra(EXTRA_YEAR, 0).takeIf { it != 0 }
    private val hour: Int? get() = intent.getIntExtra(EXTRA_HOUR, -1).takeIf { it >= 0 }

    /** The year, month or day of the shown records in the ISO format, or empty for all of them. */
    private val period: String get() = intent.getStringExtra(EXTRA_PERIOD) ?: year?.toString().orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.initCurrentTheme(PreferenceManager.getDefaultSharedPreferences(this))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_records)
        val toolbar = findViewById<MaterialToolbar>(R.id.recordsToolbar)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        if (savedInstanceState != null) {
            order =
                RecordOrder(
                    Column.valueOf(savedInstanceState.getString(STATE_COLUMN)!!),
                    savedInstanceState.getBoolean(STATE_DESCENDING),
                )
            toggledGroups.addAll(savedInstanceState.getStringArrayList(STATE_TOGGLED_GROUPS).orEmpty())
        }
        for ((column, header) in HEADERS) {
            findViewById<View>(header.viewId).setOnClickListener {
                order = order.after(column)
                showRecords()
            }
        }

        setUpGrouping()

        adapter = RecordsAdapter()
        val list = findViewById<ListView>(R.id.recordsList)
        list.adapter = adapter
        list.emptyView = findViewById(R.id.recordsEmpty)

        supportFragmentManager.setFragmentResultListener(RecordDialog.RESULT_CHANGED, this) { _, _ -> showRecords() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_COLUMN, order.column.name)
        outState.putBoolean(STATE_DESCENDING, order.descending)
        outState.putStringArrayList(STATE_TOGGLED_GROUPS, ArrayList(toggledGroups))
    }

    private fun setUpGrouping() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val toggle = findViewById<MaterialButtonToggleGroup>(R.id.recordsGrouping)
        grouping = RecordGrouping.of(prefs.getString(SharedPrefKeys.RECORD_GROUPING.key, null))
        // There is only one year, month or day to see
        val needless =
            when (period.length) {
                0 -> emptySet()
                4 -> setOf(RecordGrouping.YEAR)
                7 -> setOf(RecordGrouping.YEAR, RecordGrouping.MONTH)
                else -> RecordGrouping.entries.toSet()
            }
        needless.forEach { findViewById<View>(GROUPING_BUTTONS.getValue(it)).visibility = View.GONE }
        if (grouping in needless) {
            grouping = RecordGrouping.NONE
        }
        toggle.check(GROUPING_BUTTONS.getValue(grouping))
        toggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            val checked = GROUPING_BUTTONS.entries.first { it.value == checkedId }.key
            if (isChecked && checked != grouping) {
                grouping = checked
                toggledGroups.clear()
                prefs.edit { putString(SharedPrefKeys.RECORD_GROUPING.key, grouping.name) }
                showRecords()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        showRecords()
    }

    private fun showRecords() {
        val storage = CounterApplication.component!!.localStorage()!!
        val counterName = intent.getStringExtra(EXTRA_COUNTER_NAME)
        val (title, names, sumOf) =
            if (counterName != null) {
                if (storage.readAll(false).none { it!!.name == counterName }) {
                    finish()
                    return
                }
                Triple(counterName, listOf(counterName), null)
            } else {
                val group = storage.readGroups().find { it.id == intent.getLongExtra(EXTRA_GROUP_ID, -1) }
                if (group == null) {
                    finish()
                    return
                }
                Triple(group.name, group.counterNames, group.takeIf { it.hasSum })
            }
        val shownPeriod =
            hour?.let { getString(R.string.chart_hour, it) }
                ?: period.ifEmpty { getString(R.string.overview_all_years) }
        supportActionBar!!.title = getString(R.string.records_title, title, shownPeriod)

        for ((column, header) in HEADERS) {
            val arrow = if (order.descending) " ▼" else " ▲"
            findViewById<TextView>(header.viewId).text =
                getString(header.labelId) + if (order.column == column) arrow else ""
        }

        val records =
            storage.readRecords(names).filter(::isShown)
        adapter.counterNames = names
        adapter.sumOf = sumOf
        adapter.clear()
        adapter.addAll(grouping.rows(records, order, toggledGroups))
    }

    /** Tells records by the same rules as the chart, so that they add up to its bars. */
    private fun isShown(record: CounterRecord): Boolean {
        val (unit, key) =
            when {
                hour != null -> CountChart.Unit.HOUR to hour.toString()
                period.length == 4 -> CountChart.Unit.YEAR to period
                period.length == 7 -> CountChart.Unit.MONTH to period
                period.isNotEmpty() -> CountChart.Unit.DAY to period
                else -> return true
            }
        return CountChart.keyOf(record, unit) == key
    }

    private inner class RecordsAdapter : ArrayAdapter<Row>(this, 0) {
        var counterNames = emptyList<String>()

        /** The group whose sum is shown, if there is one. */
        var sumOf: CounterGroup? = null

        override fun getViewTypeCount(): Int = 2

        override fun getItemViewType(position: Int): Int = if (getItem(position) is Row.Group) 1 else 0

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
            when (val row = getItem(position)!!) {
                is Row.Group -> groupView(row, convertView, parent)
                is Row.Entry -> recordView(row.record, convertView, parent)
            }

        private fun groupView(group: Row.Group, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.record_group_row, parent, false)
            val indent = (16 + 16 * group.level) * resources.displayMetrics.density
            view.setPaddingRelative(indent.toInt(), view.paddingTop, view.paddingEnd, view.paddingBottom)
            view.findViewById<TextView>(R.id.groupArrow).text = if (group.expanded) "▾" else "▸"
            view.findViewById<TextView>(R.id.groupPeriod).text = periodName(group)

            val totals = counterNames.map { it to (group.totals[it] ?: 0).toString() }
            val sum =
                sumOf?.let {
                    val byCounter = group.totals.mapValues { (_, total) -> total.toLong() }
                    GroupNumbers.sumName(context, it) to GroupNumbers.format(it.sumOf(byCounter))
                }
            view.findViewById<TextView>(R.id.groupTotal).text =
                if (totals.size == 1 && sum == null) {
                    totals[0].second
                } else {
                    (totals + listOfNotNull(sum)).joinToString(" · ") { (name, total) -> "$name $total" }
                }

            ViewCompat.setStateDescription(
                view,
                getString(if (group.expanded) R.string.grouping_open else R.string.grouping_closed),
            )
            view.setOnClickListener {
                if (!toggledGroups.remove(group.key)) {
                    toggledGroups.add(group.key)
                }
                showRecords()
            }
            return view
        }

        private fun periodName(group: Row.Group): String = when {
            group.isUndated -> getString(R.string.grouping_undated)

            group.level == 0 -> group.key

            // The name of a month on its own, which differs from the one in a date in some languages
            group.level == 1 -> format("LLLL", LocalDate.parse(group.key)).replaceFirstChar { it.titlecase() }

            else -> "${group.key}, ${format("EEE", LocalDate.parse(group.key))}"
        }

        private fun format(pattern: String, date: LocalDate): String =
            SimpleDateFormat(pattern, Locale.getDefault()).format(date.toDate())

        private fun recordView(record: CounterRecord, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.record_row, parent, false)

            view.findViewById<TextView>(R.id.recordCounter).text = record.counterName
            val kind = view.findViewById<TextView>(R.id.recordKind)
            kind.visibility = if (record is CounterRecord.Click) View.GONE else View.VISIBLE
            kind.setText(
                if (record is CounterRecord.Summary) R.string.record_kind_summary else R.string.record_kind_correction,
            )
            view.findViewById<TextView>(R.id.recordValue).text =
                if (record.value > 0) "+${record.value}" else record.value.toString()
            view.findViewById<TextView>(R.id.recordCounted).text =
                when (record) {
                    is CounterRecord.Click -> format(record.at)
                    is CounterRecord.Correction -> format(record.at)
                    is CounterRecord.Summary -> "${record.from} –\n${record.to}"
                }
            view.findViewById<TextView>(R.id.recordAdded).text =
                record.added?.let(::format) ?: getString(R.string.record_added_unknown)

            view.findViewById<TextView>(R.id.recordNote).apply {
                text = record.note
                visibility = if (record.note.isEmpty()) View.GONE else View.VISIBLE
            }

            view.findViewById<View>(R.id.recordEdit).setOnClickListener {
                RecordDialog.newInstance(record.id!!).show(supportFragmentManager, RecordDialog.TAG)
            }
            view.findViewById<View>(R.id.recordDelete).setOnClickListener {
                RecordDialog.confirmDelete(this@RecordsActivity, record.id!!) { showRecords() }
            }
            return view
        }

        private fun format(time: DateTime): String = time.toString("yyyy-MM-dd\nHH:mm:ss")
    }

    private class Header(
        val viewId: Int,
        val labelId: Int,
    )

    companion object {
        /** Either a counter or a group has to be given. */
        const val EXTRA_COUNTER_NAME: String = "counterName"
        const val EXTRA_GROUP_ID: String = "groupId"

        /** Records of all years are shown without it. */
        const val EXTRA_YEAR: String = "year"

        /** Shows only records from a month or a day, in the ISO format. */
        const val EXTRA_PERIOD: String = "period"

        /** Shows only records made at an hour of the day, on any day. */
        const val EXTRA_HOUR: String = "hour"

        private const val STATE_COLUMN = "column"
        private const val STATE_DESCENDING = "descending"
        private const val STATE_TOGGLED_GROUPS = "toggledGroups"
        private val GROUPING_BUTTONS =
            mapOf(
                RecordGrouping.NONE to R.id.groupingNone,
                RecordGrouping.DAY to R.id.groupingDay,
                RecordGrouping.MONTH to R.id.groupingMonth,
                RecordGrouping.YEAR to R.id.groupingYear,
            )
        private val HEADERS =
            mapOf(
                Column.COUNTER to Header(R.id.headerCounter, R.string.summary_counter),
                Column.VALUE to Header(R.id.headerValue, R.string.record_header_value),
                Column.COUNTED to Header(R.id.headerCounted, R.string.record_header_counted),
                Column.ADDED to Header(R.id.headerAdded, R.string.record_header_added),
            )
    }
}

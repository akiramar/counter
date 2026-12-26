package me.tsukanov.counter.activities

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.RecordOrder
import me.tsukanov.counter.domain.RecordOrder.Column
import me.tsukanov.counter.view.Themes
import me.tsukanov.counter.view.dialogs.RecordDialog
import org.joda.time.DateTime

/** Shows the records behind one row of the overview in a sortable table, and lets the user correct them. */
class RecordsActivity : AppCompatActivity() {
    private lateinit var adapter: RecordsAdapter
    private var order = RecordOrder(Column.COUNTED, descending = true)

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.initCurrentTheme(PreferenceManager.getDefaultSharedPreferences(this))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_records)
        findViewById<MaterialToolbar>(R.id.recordsToolbar).setNavigationOnClickListener { finish() }

        if (savedInstanceState != null) {
            order =
                RecordOrder(
                    Column.valueOf(savedInstanceState.getString(STATE_COLUMN)!!),
                    savedInstanceState.getBoolean(STATE_DESCENDING),
                )
        }
        for ((column, header) in HEADERS) {
            findViewById<View>(header.viewId).setOnClickListener {
                order = order.after(column)
                showRecords()
            }
        }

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
    }

    override fun onResume() {
        super.onResume()
        showRecords()
    }

    private fun showRecords() {
        val storage = CounterApplication.component!!.localStorage()!!
        val counterName = intent.getStringExtra(EXTRA_COUNTER_NAME)
        val (title, names) =
            if (counterName != null) {
                counterName to listOf(counterName)
            } else {
                val group = storage.readGroups().find { it.id == intent.getLongExtra(EXTRA_GROUP_ID, -1) }
                if (group == null) {
                    finish()
                    return
                }
                group.name to group.counterNames
            }
        val year = intent.getIntExtra(EXTRA_YEAR, 0).takeIf { it != 0 }
        val yearName = year?.toString() ?: getString(R.string.overview_all_years)
        findViewById<MaterialToolbar>(R.id.recordsToolbar).title = getString(R.string.records_title, title, yearName)

        for ((column, header) in HEADERS) {
            val arrow = if (order.descending) " ▼" else " ▲"
            findViewById<TextView>(header.viewId).text =
                getString(header.labelId) + if (order.column == column) arrow else ""
        }

        val records =
            storage.readRecords().filter { it.counterName in names && (year == null || it.year == year) }
        adapter.clear()
        adapter.addAll(order.sort(records))
    }

    private inner class RecordsAdapter : ArrayAdapter<CounterRecord>(this, 0) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.record_row, parent, false)
            val record = getItem(position)!!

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

        private const val STATE_COLUMN = "column"
        private const val STATE_DESCENDING = "descending"
        private val HEADERS =
            mapOf(
                Column.COUNTER to Header(R.id.headerCounter, R.string.summary_counter),
                Column.VALUE to Header(R.id.headerValue, R.string.record_header_value),
                Column.COUNTED to Header(R.id.headerCounted, R.string.record_header_counted),
                Column.ADDED to Header(R.id.headerAdded, R.string.record_header_added),
            )
    }
}

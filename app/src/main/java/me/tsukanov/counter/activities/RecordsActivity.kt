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
import me.tsukanov.counter.view.Themes
import me.tsukanov.counter.view.dialogs.RecordDialog

/** Lists the records behind one row of the overview, from the newest, and lets the user correct them. */
class RecordsActivity : AppCompatActivity() {
    private lateinit var adapter: RecordsAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.initCurrentTheme(PreferenceManager.getDefaultSharedPreferences(this))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_records)
        findViewById<MaterialToolbar>(R.id.recordsToolbar).setNavigationOnClickListener { finish() }

        adapter = RecordsAdapter()
        val list = findViewById<ListView>(R.id.recordsList)
        list.adapter = adapter
        list.emptyView = findViewById(R.id.recordsEmpty)

        supportFragmentManager.setFragmentResultListener(RecordDialog.RESULT_CHANGED, this) { _, _ -> showRecords() }
    }

    override fun onResume() {
        super.onResume()
        showRecords()
    }

    private fun showRecords() {
        val storage = CounterApplication.component!!.localStorage()!!
        val group = storage.readGroups().find { it.id == intent.getLongExtra(EXTRA_GROUP_ID, -1) }
        if (group == null) {
            finish()
            return
        }
        val year = intent.getIntExtra(EXTRA_YEAR, 0).takeIf { it != 0 }
        val yearName = year?.toString() ?: getString(R.string.overview_all_years)
        findViewById<MaterialToolbar>(R.id.recordsToolbar).title =
            getString(R.string.records_title, group.name, yearName)

        adapter.clear()
        adapter.addAll(
            storage.readRecords()
                .filter { it.counterName in group.counterNames && (year == null || it.year == year) }
                .reversed(),
        )
    }

    private inner class RecordsAdapter : ArrayAdapter<CounterRecord>(this, 0) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.record_row, parent, false)
            val record = getItem(position)!!
            val value = if (record.value > 0) "+${record.value}" else record.value.toString()
            view.findViewById<TextView>(R.id.recordTitle).text =
                getString(R.string.record_name_and_value, record.counterName, value)
            view.findViewById<TextView>(R.id.recordTime).text =
                when (record) {
                    is CounterRecord.Click -> getString(R.string.record_counted, record.at.toString(TIME_FORMAT))

                    is CounterRecord.Correction ->
                        getString(R.string.record_correction, record.at.toString(TIME_FORMAT))

                    is CounterRecord.Summary ->
                        getString(R.string.record_summary, record.from.toString(), record.to.toString())
                }
            view.findViewById<TextView>(R.id.recordAdded).text =
                getString(
                    R.string.record_added,
                    record.added?.toString(TIME_FORMAT) ?: getString(R.string.record_added_unknown),
                )
            view.findViewById<View>(R.id.recordEdit).setOnClickListener {
                RecordDialog.newInstance(record.id!!).show(supportFragmentManager, RecordDialog.TAG)
            }
            return view
        }
    }

    companion object {
        const val EXTRA_GROUP_ID: String = "groupId"

        /** Records of all years are shown without it. */
        const val EXTRA_YEAR: String = "year"
        private const val TIME_FORMAT = "yyyy-MM-dd HH:mm:ss"
    }
}

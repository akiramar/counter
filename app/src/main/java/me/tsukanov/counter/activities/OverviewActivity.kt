package me.tsukanov.counter.activities

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.color.MaterialColors
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.YearlyOverview
import me.tsukanov.counter.view.Themes
import me.tsukanov.counter.view.dialogs.SummaryDialog
import org.joda.time.LocalDate
import java.text.NumberFormat

/** Shows a table by year for every group of counters the user has put together. */
class OverviewActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.initCurrentTheme(PreferenceManager.getDefaultSharedPreferences(this))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_overview)

        val toolbar = findViewById<MaterialToolbar>(R.id.overviewToolbar)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        findViewById<View>(R.id.overviewAddGroup).setOnClickListener { editGroup(null) }
        supportFragmentManager.setFragmentResultListener(SummaryDialog.RESULT_SAVED, this) { _, _ -> showOverview() }
    }

    override fun onResume() {
        super.onResume()
        showOverview()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.overview_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.menu_add_summary) {
            SummaryDialog().show(supportFragmentManager, SummaryDialog.TAG)
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun editGroup(id: Long?) {
        val intent = Intent(this, GroupActivity::class.java)
        if (id != null) {
            intent.putExtra(GroupActivity.EXTRA_GROUP_ID, id)
        }
        startActivity(intent)
    }

    private fun showRecords(group: CounterGroup, year: Int?) {
        val intent = Intent(this, RecordsActivity::class.java).putExtra(RecordsActivity.EXTRA_GROUP_ID, group.id)
        if (year != null) {
            intent.putExtra(RecordsActivity.EXTRA_YEAR, year)
        }
        startActivity(intent)
    }

    private fun showOverview() {
        val storage = CounterApplication.component!!.localStorage()!!
        val groups = storage.readGroups()
        val records = storage.readRecords()

        val container = findViewById<LinearLayout>(R.id.overviewGroups)
        container.removeAllViews()
        groups.forEach { addGroup(container, it, records) }

        findViewById<View>(R.id.overviewEmpty).visibility = if (groups.isEmpty()) View.VISIBLE else View.GONE
        findViewById<View>(R.id.overviewLegend).visibility = if (groups.isEmpty()) View.GONE else View.VISIBLE

        val grouped = groups.flatMap { it.counterNames }.toSet()
        val ungrouped = storage.readAll(false).map { it!!.name }.filter { it !in grouped }
        findViewById<TextView>(R.id.overviewUngrouped).apply {
            text = getString(R.string.overview_ungrouped, ungrouped.joinToString())
            visibility = if (groups.isEmpty() || ungrouped.isEmpty()) View.GONE else View.VISIBLE
        }
    }

    private fun addGroup(container: LinearLayout, group: CounterGroup, records: List<CounterRecord>) {
        val view = layoutInflater.inflate(R.layout.overview_group, container, false)
        view.findViewById<TextView>(R.id.groupName).text = group.name
        view.findViewById<View>(R.id.groupEdit).apply {
            contentDescription = getString(R.string.group_edit_named, group.name)
            setOnClickListener { editGroup(group.id) }
        }

        val overview = YearlyOverview.of(group.counterNames, records, LocalDate.now())
        view.findViewById<View>(R.id.groupEmpty).visibility = if (overview.rows.isEmpty()) View.VISIBLE else View.GONE
        if (overview.rows.isNotEmpty()) {
            val table = view.findViewById<TableLayout>(R.id.groupTable)
            val severalCounters = group.counterNames.size > 1
            val showSum = group.showSum && severalCounters
            val showRatio = group.showRatio && severalCounters
            addHeader(table, group.counterNames, showSum, showRatio)
            overview.rows.forEach { addRow(table, group, it, showSum, showRatio) }
            if (overview.rows.size > 1) {
                addRow(table, group, overview.total, showSum, showRatio)
            }
        }
        container.addView(view)
    }

    private fun addHeader(table: TableLayout, names: List<String>, showSum: Boolean, showRatio: Boolean) {
        val row = TableRow(this)
        row.addView(text(getString(R.string.overview_year), secondary = true, gravity = Gravity.START))
        names.forEach { row.addView(text(it, bold = true)) }
        if (showSum) {
            row.addView(text(getString(R.string.overview_sum), bold = true))
        }
        if (showRatio) {
            names.drop(1).forEach { row.addView(text("${names[0]} : $it", bold = true)) }
        }
        table.addView(row)
    }

    private fun addRow(
        table: TableLayout,
        group: CounterGroup,
        row: YearlyOverview.Row,
        showSum: Boolean,
        showRatio: Boolean,
    ) {
        val view = TableRow(this)
        val background = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, background, true)
        view.setBackgroundResource(background.resourceId)
        view.setOnClickListener { showRecords(group, row.year) }
        view.addView(
            text(row.year?.toString() ?: getString(R.string.overview_all_years), bold = true, gravity = Gravity.START),
        )
        row.cells.forEach { view.addView(number(it)) }
        if (showSum) {
            view.addView(number(row.sum))
        }
        if (showRatio) {
            for (index in 1 until row.cells.size) {
                view.addView(text(row.ratioToFirst(index)?.let(decimals(2)::format) ?: NOTHING))
            }
        }
        table.addView(view)
    }

    /** A total with the monthly average below it. */
    private fun number(cell: YearlyOverview.Cell?): View {
        if (cell == null) {
            return text(NOTHING)
        }
        val total = NumberFormat.getIntegerInstance().format(cell.total) + if (cell.hasSummary) SUMMARY_MARK else ""
        val average = getString(R.string.overview_per_month, decimals(1).format(cell.monthlyAverage))
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(total).apply { setPadding(paddingLeft, paddingTop, paddingRight, 0) })
            addView(text(average, secondary = true).apply { setPadding(paddingLeft, 0, paddingRight, paddingBottom) })
        }
    }

    private fun decimals(digits: Int): NumberFormat = NumberFormat.getNumberInstance().apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }

    private fun text(
        text: String,
        bold: Boolean = false,
        secondary: Boolean = false,
        gravity: Int = Gravity.END,
    ): TextView = TextView(this).apply {
        this.text = text
        this.gravity = gravity
        val padding = (8 * resources.displayMetrics.density).toInt()
        setPadding(padding, padding, padding, padding)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (secondary) 12f else 16f)
        setTextColor(
            MaterialColors.getColor(
                this@OverviewActivity,
                if (secondary) {
                    com.google.android.material.R.attr.colorOnSurfaceVariant
                } else {
                    com.google.android.material.R.attr.colorOnSurface
                },
                0,
            ),
        )
        if (bold) {
            setTypeface(typeface, Typeface.BOLD)
        }
    }

    private companion object {
        const val NOTHING = "–"
        const val SUMMARY_MARK = "*"
    }
}

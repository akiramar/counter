package me.tsukanov.counter.activities

import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.color.MaterialColors
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.YearlyOverview
import me.tsukanov.counter.view.Themes
import me.tsukanov.counter.view.dialogs.SummaryDialog
import org.joda.time.LocalDate
import java.text.NumberFormat

/** Shows totals, monthly averages and ratios of all counters by year. */
class OverviewActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.initCurrentTheme(PreferenceManager.getDefaultSharedPreferences(this))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_overview)

        val toolbar = findViewById<MaterialToolbar>(R.id.overviewToolbar)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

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

    private fun showOverview() {
        val storage = CounterApplication.component!!.localStorage()!!
        val overview =
            YearlyOverview.of(
                storage.readAll(false).map { it!!.name },
                storage.readRecords(),
                LocalDate.now(),
            )

        val table = findViewById<TableLayout>(R.id.overviewTable)
        table.removeAllViews()
        if (overview.rows.isNotEmpty()) {
            addHeader(table, overview.counterNames)
            overview.rows.forEach { addRow(table, it) }
        }

        findViewById<View>(R.id.overviewEmpty).visibility = if (overview.rows.isEmpty()) View.VISIBLE else View.GONE
        findViewById<View>(R.id.overviewLegend).visibility =
            if (overview.rows.any { row -> row.cells.any { it?.hasSummary == true } }) View.VISIBLE else View.GONE
    }

    private fun addHeader(table: TableLayout, names: List<String>) {
        val nameRow = TableRow(this)
        val labelRow = TableRow(this)
        nameRow.addView(cell("", bold = true))
        labelRow.addView(cell(getString(R.string.overview_year), secondary = true, gravity = Gravity.START))
        for (name in names) {
            nameRow.addView(cell(name, bold = true), TableRow.LayoutParams().apply { span = 2 })
            labelRow.addView(cell(getString(R.string.overview_total), secondary = true))
            labelRow.addView(cell(getString(R.string.overview_monthly), secondary = true))
        }
        for (name in names.drop(1)) {
            nameRow.addView(cell("${names[0]} : $name", bold = true))
            labelRow.addView(cell(getString(R.string.overview_ratio), secondary = true))
        }
        table.addView(nameRow)
        table.addView(labelRow)
    }

    private fun addRow(table: TableLayout, row: YearlyOverview.Row) {
        val whole = NumberFormat.getIntegerInstance()
        val average = decimals(1)
        val ratio = decimals(2)

        val view = TableRow(this)
        view.addView(cell(row.year.toString(), bold = true, gravity = Gravity.START))
        for (cell in row.cells) {
            val mark = if (cell?.hasSummary == true) SUMMARY_MARK else ""
            view.addView(cell(cell?.let { whole.format(it.total) + mark } ?: NOTHING))
            view.addView(cell(cell?.let { average.format(it.monthlyAverage) } ?: NOTHING))
        }
        for (index in 1 until row.cells.size) {
            view.addView(cell(row.ratioToFirst(index)?.let(ratio::format) ?: NOTHING))
        }
        table.addView(view)
    }

    private fun decimals(digits: Int): NumberFormat = NumberFormat.getNumberInstance().apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }

    private fun cell(
        text: String,
        bold: Boolean = false,
        secondary: Boolean = false,
        gravity: Int = Gravity.END,
    ): TextView = TextView(this).apply {
        this.text = text
        this.gravity = gravity
        val density = resources.displayMetrics.density
        setPadding((8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt())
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
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
    }

    private companion object {
        const val NOTHING = "–"
        const val SUMMARY_MARK = "*"
    }
}

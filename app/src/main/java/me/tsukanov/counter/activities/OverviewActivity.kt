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
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.MaterialColors
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.WholeRatio
import me.tsukanov.counter.domain.YearlyOverview
import me.tsukanov.counter.view.GroupNumbers
import me.tsukanov.counter.view.Themes
import me.tsukanov.counter.view.dialogs.InfoDialog
import me.tsukanov.counter.view.dialogs.SummaryDialog
import org.joda.time.LocalDate
import java.text.NumberFormat

/** Shows a table by year for every group of counters the user has put together. */
class OverviewActivity : MenuActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.initCurrentTheme(PreferenceManager.getDefaultSharedPreferences(this))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_overview)

        val toolbar = findViewById<MaterialToolbar>(R.id.overviewToolbar)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        findViewById<View>(R.id.overviewAddGroup).setOnClickListener { editGroup(null) }

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val toggle = findViewById<MaterialButtonToggleGroup>(R.id.overviewToggle)
        toggle.check(
            if (prefs.getBoolean(SharedPrefKeys.OVERVIEW_BY_COUNTER.key, false)) {
                R.id.overviewByCounter
            } else {
                R.id.overviewByGroup
            },
        )
        toggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                prefs.edit { putBoolean(SharedPrefKeys.OVERVIEW_BY_COUNTER.key, checkedId == R.id.overviewByCounter) }
                showOverview()
                invalidateOptionsMenu()
            }
        }
        supportFragmentManager.setFragmentResultListener(SummaryDialog.RESULT_SAVED, this) { _, _ -> showOverview() }
    }

    override fun onResume() {
        super.onResume()
        showOverview()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        super.onCreateOptionsMenu(menu)
        menuInflater.inflate(R.menu.overview_menu, menu)
        // Yearly totals belong to a counter, not to a group
        menu.findItem(R.id.menu_add_summary).isVisible = isByCounter()
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.menu_add_summary) {
            SummaryDialog().show(supportFragmentManager, SummaryDialog.TAG)
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun showsGroups(): Boolean = !isByCounter()

    private fun isByCounter(): Boolean =
        findViewById<MaterialButtonToggleGroup>(R.id.overviewToggle).checkedButtonId == R.id.overviewByCounter

    private fun editGroup(id: Long?) {
        val intent = Intent(this, GroupActivity::class.java)
        if (id != null) {
            intent.putExtra(GroupActivity.EXTRA_GROUP_ID, id)
        }
        startActivity(intent)
    }

    private fun showRecords(target: Intent, year: Int?) {
        val intent = Intent(target)
        if (year != null) {
            intent.putExtra(RecordsActivity.EXTRA_YEAR, year)
        }
        startActivity(intent)
    }

    private fun showOverview() {
        val storage = CounterApplication.component!!.localStorage()!!
        val records = storage.readRecords()
        val names = storage.readAll(false).map { it!!.name }
        val byCounter = isByCounter()
        val groups = if (byCounter) emptyList() else storage.readGroups()

        val container = findViewById<LinearLayout>(R.id.overviewGroups)
        container.removeAllViews()
        if (byCounter) {
            names.forEach { addCounter(container, it, records) }
        } else {
            groups.forEach { addGroup(container, it, records) }
        }

        val ungrouped = names - groups.flatMap { it.counterNames }.toSet()
        findViewById<TextView>(R.id.overviewUngrouped).text =
            getString(R.string.overview_ungrouped, ungrouped.joinToString())
        show(R.id.overviewUngrouped, groups.isNotEmpty() && ungrouped.isNotEmpty())
        show(R.id.overviewEmpty, !byCounter && groups.isEmpty())
        show(R.id.overviewAddGroup, !byCounter)
        val showsWholeRatio =
            groups.any { it.showRatio && it.counterNames.size > if (isRatioWhole()) 1 else 2 }
        show(R.id.overviewRatioLegend, showsWholeRatio)
        show(R.id.overviewLegend, container.childCount > 0)
    }

    private fun show(id: Int, visible: Boolean) {
        findViewById<View>(id).visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun addCounter(container: LinearLayout, name: String, records: List<CounterRecord>) {
        val target = Intent(this, RecordsActivity::class.java).putExtra(RecordsActivity.EXTRA_COUNTER_NAME, name)
        val overview = YearlyOverview.of(listOf(name), records, LocalDate.now())
        // The title already names the counter
        val view = addTable(container, name, overview, target, headers = listOf(getString(R.string.overview_total)))
        view.findViewById<View>(R.id.groupInfo).apply {
            contentDescription = "${getString(R.string.counter_info)}: $name"
            setOnClickListener { InfoDialog.forCounter(name).show(supportFragmentManager, InfoDialog.TAG) }
        }
        view.findViewById<View>(R.id.groupEdit).visibility = View.GONE
    }

    private fun addGroup(container: LinearLayout, group: CounterGroup, records: List<CounterRecord>) {
        val target = Intent(this, RecordsActivity::class.java).putExtra(RecordsActivity.EXTRA_GROUP_ID, group.id)
        val severalCounters = group.counterNames.size > 1
        val view =
            addTable(
                container,
                group.name,
                YearlyOverview.of(group.counterNames, records, LocalDate.now()),
                target,
                sumOf = group.takeIf { it.hasSum },
                showRatio = group.showRatio && severalCounters,
            )
        view.findViewById<View>(R.id.groupInfo).apply {
            contentDescription = getString(R.string.group_info_named, group.name)
            setOnClickListener { InfoDialog.forGroup(group.id!!).show(supportFragmentManager, InfoDialog.TAG) }
        }
        view.findViewById<View>(R.id.groupEdit).apply {
            contentDescription = getString(R.string.group_edit_named, group.name)
            setOnClickListener { editGroup(group.id) }
        }
    }

    /** Adds a table whose rows open the records that [target] shows. */
    private fun addTable(
        container: LinearLayout,
        title: String,
        overview: YearlyOverview,
        target: Intent,
        headers: List<String> = overview.counterNames,
        sumOf: CounterGroup? = null,
        showRatio: Boolean = false,
    ): View {
        val view = layoutInflater.inflate(R.layout.overview_group, container, false)
        view.findViewById<TextView>(R.id.groupName).text = title
        view.findViewById<View>(R.id.groupEmpty).visibility = if (overview.rows.isEmpty()) View.VISIBLE else View.GONE
        view.findViewById<View>(R.id.groupChart).apply {
            visibility = if (overview.rows.isEmpty()) View.GONE else View.VISIBLE
            contentDescription = getString(R.string.chart_named, title)
            setOnClickListener {
                startActivity(Intent(this@OverviewActivity, ChartActivity::class.java).putExtras(target))
            }
        }
        view.findViewById<View>(R.id.groupCalendar).apply {
            visibility = if (overview.rows.isEmpty()) View.GONE else View.VISIBLE
            contentDescription = getString(R.string.calendar_named, title)
            setOnClickListener {
                startActivity(Intent(this@OverviewActivity, CalendarActivity::class.java).putExtras(target))
            }
        }
        if (overview.rows.isNotEmpty()) {
            val table = view.findViewById<TableLayout>(R.id.groupTable)
            addHeader(table, headers, sumOf, showRatio)
            overview.rows.forEach { addRow(table, target, it, sumOf, showRatio) }
            // The amount at the start is only in the row for all years
            if (overview.rows.size > 1 || (sumOf != null && sumOf.sumStart.signum() != 0)) {
                addRow(table, target, overview.total, sumOf, showRatio)
            }
        }
        container.addView(view)
        return view
    }

    private fun addHeader(table: TableLayout, names: List<String>, sumOf: CounterGroup?, showRatio: Boolean) {
        val row = TableRow(this)
        row.addView(text(getString(R.string.overview_year), secondary = true, gravity = Gravity.START))
        names.forEach { row.addView(text(it, bold = true)) }
        if (sumOf != null) {
            row.addView(text(GroupNumbers.sumName(this, sumOf), bold = true))
        }
        if (showRatio) {
            row.addView(text(names.joinToString(" : "), bold = true))
        }
        table.addView(row)
    }

    private fun addRow(
        table: TableLayout,
        records: Intent,
        row: YearlyOverview.Row,
        sumOf: CounterGroup?,
        showRatio: Boolean,
    ) {
        val view = TableRow(this)
        val background = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, background, true)
        view.setBackgroundResource(background.resourceId)
        view.setOnClickListener { showRecords(records, row.year) }
        view.addView(
            text(row.year?.toString() ?: getString(R.string.overview_all_years), bold = true, gravity = Gravity.START),
        )
        row.cells.forEach { view.addView(number(it)) }
        if (sumOf != null) {
            view.addView(sum(sumOf, row))
        }
        if (showRatio) {
            view.addView(text(formatRatio(row)))
        }
        table.addView(view)
    }

    /** A total with the monthly average below it. */
    private fun number(cell: YearlyOverview.Cell?): View {
        if (cell == null) {
            return text(NOTHING)
        }
        return number(NumberFormat.getIntegerInstance().format(cell.total), cell.monthlyAverage, cell.hasSummary)
    }

    /** The sum of a group in one row. The amount at the start is in all years together, but not in the average. */
    private fun sum(group: CounterGroup, row: YearlyOverview.Row): View {
        val together = row.sum ?: return text(NOTHING)
        val totals = group.counterNames.zip(row.cells).associate { (name, cell) -> name to (cell?.total ?: 0) }
        val counted = group.sumOf(totals)
        return number(
            GroupNumbers.format(if (row.year == null) group.balanceOf(totals) else counted),
            counted.toDouble() / together.months,
            together.hasSummary,
        )
    }

    private fun number(formatted: String, monthlyAverage: Double, hasSummary: Boolean): View {
        val total = formatted + if (hasSummary) SUMMARY_MARK else ""
        val average = getString(R.string.overview_per_month, decimals(1).format(monthlyAverage))
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(total).apply { setPadding(paddingLeft, paddingTop, paddingRight, 0) })
            addView(text(average, secondary = true).apply { setPadding(paddingLeft, 0, paddingRight, paddingBottom) })
        }
    }

    private fun isRatioWhole(): Boolean =
        PreferenceManager.getDefaultSharedPreferences(this).getBoolean(SharedPrefKeys.WHOLE_RATIOS.key, false)

    /** A decimal number can compare only two counters, so more of them are always shown in whole numbers. */
    private fun formatRatio(row: YearlyOverview.Row): String {
        val whole = WholeRatio.of(row.cells.map { it?.total })
        if (row.cells.size > 2) {
            return whole?.toString() ?: NOTHING
        }
        val ratio = row.ratioToFirst(1) ?: return NOTHING
        return whole?.takeIf { isRatioWhole() }?.toString() ?: decimals(2).format(ratio)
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

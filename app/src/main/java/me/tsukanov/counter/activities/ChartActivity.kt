package me.tsukanov.counter.activities

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.MaterialColors
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.CountChart
import me.tsukanov.counter.domain.CountPeriod
import me.tsukanov.counter.domain.CounterColor
import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.SeriesColors
import me.tsukanov.counter.view.BarChartView
import me.tsukanov.counter.view.GroupNumbers
import me.tsukanov.counter.view.Themes
import me.tsukanov.counter.view.shades
import org.joda.time.LocalDate
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Shows how much was counted by hour, day, month or year. It takes the same counter or group as [RecordsActivity].
 * Counters of a group are in one chart if the group adds them up. Otherwise they can be of different kinds, so each has
 * its own chart and scale.
 */
class ChartActivity : MenuActivity() {
    private var unit = CountChart.Unit.DAY
    private var day = LocalDate()
    private var selected: Int? = null

    private var names = emptyList<String>()
    private var addsUp = false
    private var sumName = ""
    private var records = emptyList<CounterRecord>()
    private var range: ClosedRange<LocalDate> = LocalDate()..LocalDate()
    private var bars = emptyList<CountChart.Bar>()

    /** By counter. */
    private var colors = emptyList<Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.initCurrentTheme(PreferenceManager.getDefaultSharedPreferences(this))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_chart)
        val toolbar = findViewById<MaterialToolbar>(R.id.chartToolbar)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        unit = CountChart.Unit.of(prefs.getString(SharedPrefKeys.CHART_UNIT.key, null))
        if (savedInstanceState != null) {
            day = LocalDate.parse(savedInstanceState.getString(STATE_DAY))
            selected = savedInstanceState.getInt(STATE_SELECTED).takeIf { it >= 0 }
        }

        val toggle = findViewById<MaterialButtonToggleGroup>(R.id.chartUnit)
        toggle.check(UNIT_BUTTONS.getValue(unit))
        toggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            val checked = UNIT_BUTTONS.entries.first { it.value == checkedId }.key
            if (isChecked && checked != unit) {
                // From a selected year to its months, and from a month to its days
                selectedDay()?.let { day = it }
                selected = null
                unit = checked
                prefs.edit { putString(SharedPrefKeys.CHART_UNIT.key, unit.name) }
                showCharts()
            }
        }
        findViewById<View>(R.id.chartPrevious).setOnClickListener { turn(-1) }
        findViewById<View>(R.id.chartNext).setOnClickListener { turn(1) }
        findViewById<View>(R.id.chartRecords).setOnClickListener { showRecords() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_DAY, day.toString())
        outState.putInt(STATE_SELECTED, selected ?: -1)
    }

    override fun onResume() {
        super.onResume()
        val storage = CounterApplication.component!!.localStorage()!!
        val counterName = intent.getStringExtra(RecordsActivity.EXTRA_COUNTER_NAME)
        if (counterName != null) {
            names = listOf(counterName).filter { name -> storage.readAll(false).any { it!!.name == name } }
            supportActionBar!!.title = counterName
        } else {
            val group =
                storage.readGroups().find { it.id == intent.getLongExtra(RecordsActivity.EXTRA_GROUP_ID, -1) }
            names = group?.counterNames.orEmpty()
            // Bars on top of each other wouldn't be as high as a sum in which counters are multiplied or subtracted
            addsUp = group != null && group.showSum && group.isPlainSum && names.size in 2..SERIES_COLORS.size
            sumName = group?.let { GroupNumbers.sumName(this, it) }.orEmpty()
            supportActionBar!!.title = group?.name
        }
        if (names.isEmpty()) {
            finish()
            return
        }
        colors = readColors(storage.readColors())
        records = storage.readRecords(names)
        range = CountChart.range(records, LocalDate())
        showCharts()
    }

    private fun turn(pages: Int) {
        day = unit.turn(day, pages) ?: return
        selected = null
        showCharts()
    }

    /** The first day of the selected bar, if it is a period. */
    private fun selectedDay(): LocalDate? =
        selected?.takeIf { unit != CountChart.Unit.HOUR }?.let { LocalDate.parse(bars[it].key) }

    private fun showCharts() {
        day = day.coerceIn(range)
        val chart = CountChart.of(names, records, unit, day, range)
        bars = chart.bars
        selected = selected?.takeIf { it in bars.indices }

        val hasPages = unit.turn(day, 0) != null
        findViewById<View>(R.id.chartPages).visibility = if (hasPages) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.chartPage).text = pageName()
        findViewById<View>(R.id.chartPrevious).isEnabled = hasPages && firstOfPage(day) > firstOfPage(range.start)
        findViewById<View>(R.id.chartNext).isEnabled =
            hasPages && firstOfPage(day) < firstOfPage(range.endInclusive)

        val notes =
            listOfNotNull(
                getString(R.string.chart_hour_note).takeIf { unit == CountChart.Unit.HOUR },
                getString(R.string.chart_summaries_hidden).takeIf { chart.hidesSummaries },
            )
        findViewById<TextView>(R.id.chartNotes).text = notes.joinToString("\n")

        val list = findViewById<LinearLayout>(R.id.chartList)
        list.removeAllViews()
        if (addsUp) {
            addPanel(list, names.indices.toList())
        } else {
            names.indices.forEach { addPanel(list, listOf(it)) }
        }
        showSelection()
    }

    private fun firstOfPage(day: LocalDate): LocalDate =
        if (unit == CountChart.Unit.DAY) day.withDayOfMonth(1) else day.withDayOfYear(1)

    /** Adds one chart with the counters at [indices], below their names and totals. */
    private fun addPanel(list: LinearLayout, indices: List<Int>) {
        val panel = layoutInflater.inflate(R.layout.chart_panel, list, false)
        val legend = panel.findViewById<LinearLayout>(R.id.chartLegend)
        // The title already names a single counter
        val isOnly = names.size == 1
        indices.forEach { index ->
            addLegendRow(legend, if (isOnly) getString(R.string.overview_total) else names[index], colors[index])
        }
        if (indices.size > 1) {
            addLegendRow(legend, sumName, null)
        }
        panel.tag = indices

        val goal = goalOf(indices)
        panel.findViewById<BarChartView>(R.id.chartBars).apply {
            data =
                BarChartView.Data(
                    bars.map { shortName(it.key) },
                    if (unit == CountChart.Unit.DAY) DAYS_BEFORE_ROUND_LABEL else 0,
                    bars.map { bar -> indices.map { bar.totals[it] } },
                    indices.map { colors[it] },
                    goal,
                    if (goal == null) "" else getString(R.string.chart_goal, format(goal.toLong())),
                )
            contentDescription =
                bars.filter { bar -> indices.any { bar.totals[it] != 0L } }
                    .joinToString { bar -> "${fullName(bar.key)}: ${format(indices.sumOf { bar.totals[it] })}" }
                    .ifEmpty { getString(R.string.records_empty) }
            onSelect = ::toggle
        }
        list.addView(panel)
    }

    /** Selects the bar at [index], or nothing if it is selected already. */
    private fun toggle(index: Int) {
        selected = if (selected == index) null else index
        showSelection()
    }

    private fun addLegendRow(legend: LinearLayout, name: String, color: Int?) {
        val row = layoutInflater.inflate(R.layout.chart_legend_row, legend, false)
        row.findViewById<View>(R.id.legendColor).apply {
            if (color == null) visibility = View.INVISIBLE else setBackgroundColor(color)
            // There is only one color to tell apart
            if (names.size == 1) visibility = View.GONE
        }
        row.findViewById<TextView>(R.id.legendName).text = name
        legend.addView(row)
    }

    /** Counters have their own colors if the user gave them any, and in one chart no two have the same. */
    private fun readColors(chosen: Map<String, CounterColor>): List<Int> {
        val own = names.map { chosen[it]?.shades?.accent(this) }
        val series = SERIES_COLORS.map { ContextCompat.getColor(this, it) }
        if (addsUp) {
            return SeriesColors.of(own, series)
        }
        val primary = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, 0)
        return own.mapIndexed { index, color ->
            color ?: series.getOrNull(index).takeIf { names.size > 1 } ?: primary
        }
    }

    /** The goal that one bar can reach, if the counter has one for just this unit. */
    private fun goalOf(indices: List<Int>): Int? {
        val period = GOAL_PERIODS[unit]
        val name = names[indices.singleOrNull() ?: return null]
        val goal = CounterApplication.component!!.localStorage()!!.readDetails(name).goal
        return goal?.takeIf { it.period == period }?.amount
    }

    /** Shows the totals of the selected bar, or of all together. */
    private fun showSelection() {
        val shown = selected?.let { listOf(bars[it]) } ?: bars
        findViewById<TextView>(R.id.chartSelection).text =
            selected?.let { fullName(bars[it].key) } ?: getString(R.string.chart_hint)
        val list = findViewById<LinearLayout>(R.id.chartList)
        for (position in 0 until list.childCount) {
            val panel = list.getChildAt(position)

            @Suppress("UNCHECKED_CAST")
            val indices = panel.tag as List<Int>
            val totals = indices.map { index -> shown.sumOf { it.totals[index] } }
            val legend = panel.findViewById<ViewGroup>(R.id.chartLegend)
            (if (totals.size > 1) totals + totals.sum() else totals).forEachIndexed { row, total ->
                legend.getChildAt(row).findViewById<TextView>(R.id.legendValue).text = format(total)
            }
            panel.findViewById<BarChartView>(R.id.chartBars).selected = selected
        }
    }

    private fun showRecords() {
        val key = selected?.let { bars[it].key }
        val target = Intent(this, RecordsActivity::class.java).putExtras(intent)
        when {
            unit == CountChart.Unit.HOUR -> key?.let { target.putExtra(RecordsActivity.EXTRA_HOUR, it.toInt()) }
            unit == CountChart.Unit.YEAR -> key?.let { target.putExtra(RecordsActivity.EXTRA_YEAR, it.toInt()) }
            unit == CountChart.Unit.MONTH && key == null -> target.putExtra(RecordsActivity.EXTRA_YEAR, day.year)
            else -> target.putExtra(RecordsActivity.EXTRA_PERIOD, key ?: day.toString("yyyy-MM"))
        }
        startActivity(target)
    }

    private fun pageName(): String = when (unit) {
        CountChart.Unit.DAY -> format(MONTH_PATTERN, day)
        CountChart.Unit.MONTH -> day.year.toString()
        else -> getString(R.string.overview_all_years)
    }

    private fun shortName(key: String): String = when (unit) {
        CountChart.Unit.DAY -> LocalDate.parse(key).dayOfMonth.toString()
        CountChart.Unit.MONTH -> format("LLL", LocalDate.parse(key)).trimEnd('.')
        else -> key
    }

    private fun fullName(key: String): String = when (unit) {
        CountChart.Unit.HOUR -> getString(R.string.chart_hour, key.toInt())
        CountChart.Unit.DAY -> "$key, ${format("EEE", LocalDate.parse(key))}"
        CountChart.Unit.MONTH -> format(MONTH_PATTERN, LocalDate.parse(key))
        CountChart.Unit.YEAR -> key
    }

    private fun format(pattern: String, date: LocalDate): String =
        SimpleDateFormat(pattern, Locale.getDefault()).format(date.toDate()).replaceFirstChar { it.titlecase() }

    private fun format(number: Long): String = NumberFormat.getIntegerInstance().format(number)

    private companion object {
        const val STATE_DAY = "day"
        const val STATE_SELECTED = "selected"
        const val MONTH_PATTERN = "LLLL yyyy"

        /** So that days are labeled 5, 10, 15 and not 1, 6, 11. */
        const val DAYS_BEFORE_ROUND_LABEL = 29

        val UNIT_BUTTONS =
            mapOf(
                CountChart.Unit.HOUR to R.id.chartHour,
                CountChart.Unit.DAY to R.id.chartDay,
                CountChart.Unit.MONTH to R.id.chartMonth,
                CountChart.Unit.YEAR to R.id.chartYear,
            )
        val GOAL_PERIODS =
            mapOf(
                CountChart.Unit.DAY to CountPeriod.DAY,
                CountChart.Unit.MONTH to CountPeriod.MONTH,
                CountChart.Unit.YEAR to CountPeriod.YEAR,
            )

        /** In an order in which neighbors differ also for the color-blind. */
        val SERIES_COLORS =
            listOf(
                R.color.series_1,
                R.color.series_2,
                R.color.series_3,
                R.color.series_4,
                R.color.series_5,
                R.color.series_6,
                R.color.series_7,
                R.color.series_8,
            )
    }
}

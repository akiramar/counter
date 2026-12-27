package me.tsukanov.counter.activities

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.icu.util.Calendar
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.color.MaterialColors
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.DayHistory
import me.tsukanov.counter.domain.FirstWeekday
import me.tsukanov.counter.view.CounterShades
import me.tsukanov.counter.view.GroupNumbers
import me.tsukanov.counter.view.Themes
import me.tsukanov.counter.view.mixColors
import me.tsukanov.counter.view.readableTextOn
import me.tsukanov.counter.view.shades
import org.joda.time.DateTimeConstants
import org.joda.time.LocalDate
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Shows what was counted on every day of a month, and how many days in a row. It takes the same counter or group as
 * [RecordsActivity]. Days are full or pale if there is something to reach, and otherwise shaded by their totals.
 */
class CalendarActivity : MenuActivity() {
    private var day = LocalDate()
    private var selected: LocalDate? = null

    private var history = DayHistory.of(emptyList(), null)
    private var shades: CounterShades? = null
    private var content = Content.COUNTER

    /** The shown group, and the counters by name. */
    private var group: CounterGroup? = null
    private var members = emptyMap<String, DayHistory>()
    private var memberShades = emptyMap<String, CounterShades?>()

    /** What the totals of the days are. */
    private enum class Content {
        COUNTER,
        SUM,

        /** How many counters of a group were reached. They aren't added up, so they can be of different kinds. */
        SHARE,
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.initCurrentTheme(PreferenceManager.getDefaultSharedPreferences(this))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_calendar)
        val toolbar = findViewById<MaterialToolbar>(R.id.calendarToolbar)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        if (savedInstanceState != null) {
            day = LocalDate.parse(savedInstanceState.getString(STATE_DAY))
            selected = savedInstanceState.getString(STATE_SELECTED)?.let(LocalDate::parse)
        }
        findViewById<View>(R.id.calendarPrevious).setOnClickListener { turn(-1) }
        findViewById<View>(R.id.calendarNext).setOnClickListener { turn(1) }
        findViewById<View>(R.id.calendarRecords).setOnClickListener { showRecords() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_DAY, day.toString())
        outState.putString(STATE_SELECTED, selected?.toString())
    }

    override fun onResume() {
        super.onResume()
        val storage = CounterApplication.component!!.localStorage()!!
        val counterName = intent.getStringExtra(RecordsActivity.EXTRA_COUNTER_NAME)
        val names: List<String>
        if (counterName != null) {
            names = storage.readAll(false).map { it!!.name }.filter { it == counterName }
            supportActionBar!!.title = counterName
        } else {
            group = storage.readGroups().find { it.id == intent.getLongExtra(RecordsActivity.EXTRA_GROUP_ID, -1) }
            names = group?.counterNames.orEmpty()
            supportActionBar!!.title = group?.name
        }
        if (names.isEmpty()) {
            finish()
            return
        }
        val details = names.associateWith { storage.readDetails(it) }
        val records = storage.readRecords(names).groupBy { it.counterName }
        members = names.associateWith { DayHistory.of(records[it].orEmpty(), details.getValue(it).goal) }
        memberShades = details.mapValues { it.value.color?.shades }
        content =
            when {
                group?.hasSum == true -> Content.SUM
                names.size > 1 -> Content.SHARE
                else -> Content.COUNTER
            }
        history =
            when (content) {
                Content.SUM -> DayHistory.sumOf(group!!, members)
                Content.SHARE -> DayHistory.shareOf(members)
                Content.COUNTER -> members.values.single()
            }
        // A group has no color of its own
        shades = memberShades.values.first().takeIf { content == Content.COUNTER }
        showMonth()
    }

    private fun turn(months: Int) {
        day = day.plusMonths(months)
        selected = null
        showMonth()
    }

    private fun showMonth() {
        val today = LocalDate()
        val range = history.range(today)
        day = day.coerceIn(range)
        val month = history.month(day)

        showStreaks(today, month)
        findViewById<TextView>(R.id.calendarMonth).text = format("LLLL yyyy", day).replaceFirstChar { it.titlecase() }
        findViewById<View>(R.id.calendarPrevious).isEnabled = month.days.first() > range.start
        findViewById<View>(R.id.calendarNext).isEnabled = month.days.last() < range.endInclusive
        showDays(today, month)
        showSelection(month)

        findViewById<TextView>(R.id.calendarNotes).text =
            listOfNotNull(
                legend(),
                getString(R.string.calendar_summaries_hidden).takeIf { history.hidesSummaries },
            ).joinToString("\n")
    }

    private fun legend(): String {
        val target = history.target
        return when {
            content == Content.SHARE -> getString(R.string.calendar_legend_share)
            content == Content.SUM -> getString(R.string.calendar_legend_sum)
            target != null -> getString(R.string.calendar_legend_goal, GroupNumbers.format(BigDecimal(target)))
            else -> getString(R.string.calendar_legend_counted)
        }
    }

    private fun showStreaks(today: LocalDate, month: DayHistory.Month) {
        findViewById<View>(R.id.calendarStreaks).background =
            GradientDrawable().apply {
                cornerRadius = dp(CARD_CORNER)
                setColor(shades?.card(this@CalendarActivity) ?: mix(attr(COLOR_PRIMARY), PLAIN_CARD))
            }
        val current = history.currentStreak(today)
        findViewById<TextView>(R.id.currentStreak).text = current.toString()
        findViewById<TextView>(R.id.currentStreakLabel).text =
            resources.getQuantityString(R.plurals.calendar_streak, current)
        findViewById<TextView>(R.id.longestStreak).text = history.longestStreak().toString()
        findViewById<TextView>(R.id.reachedDays).text = month.reached.toString()
        findViewById<TextView>(R.id.reachedDaysLabel).text =
            resources.getQuantityString(
                when {
                    content == Content.SHARE -> R.plurals.calendar_days_all
                    history.target == null -> R.plurals.calendar_days_counted
                    else -> R.plurals.calendar_days_goal
                },
                month.reached,
            )
    }

    private fun showDays(today: LocalDate, month: DayHistory.Month) {
        val firstWeekday = firstDayOfWeek()
        val weekdays = findViewById<LinearLayout>(R.id.calendarWeekdays)
        weekdays.removeAllViews()
        val firstDate = LocalDate().withDayOfWeek(firstWeekday)
        repeat(DateTimeConstants.DAYS_PER_WEEK) { weekdays.addView(weekday(firstDate.plusDays(it))) }

        val weeks = findViewById<LinearLayout>(R.id.calendarWeeks)
        weeks.removeAllViews()
        val before = Math.floorMod(month.days.first().dayOfWeek - firstWeekday, DateTimeConstants.DAYS_PER_WEEK)
        for (week in (List(before) { null } + month.days).chunked(DateTimeConstants.DAYS_PER_WEEK)) {
            val row = LinearLayout(this)
            row.isBaselineAligned = false
            repeat(DateTimeConstants.DAYS_PER_WEEK) { row.addView(dayView(row, week.getOrNull(it), today, month)) }
            weeks.addView(row)
        }
    }

    private fun weekday(date: LocalDate): View = TextView(this).apply {
        text = format("ccccc", date).uppercase(Locale.getDefault())
        contentDescription = format("cccc", date)
        gravity = Gravity.CENTER
        textSize = WEEKDAY_TEXT
        setTextColor(attr(com.google.android.material.R.attr.colorOnSurfaceVariant))
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    /** An invisible view keeps the place of a day from another month. */
    private fun dayView(row: LinearLayout, date: LocalDate?, today: LocalDate, month: DayHistory.Month): View {
        val view = layoutInflater.inflate(R.layout.calendar_day, row, false)
        if (date == null) {
            view.visibility = View.INVISIBLE
            return view
        }
        val total = history.totals[date]
        val dateView = view.findViewById<TextView>(R.id.dayDate)
        dateView.text = date.dayOfMonth.toString()
        val fill = total?.let { mix(accent(), strength(date, it, month)) }
        if (fill != null) {
            val text = readableTextOn(fill)
            dateView.setTextColor(text)
            view.findViewById<TextView>(R.id.dayTotal).apply {
                // Without grouping, so that big numbers fit
                this.text =
                    if (content == Content.SHARE) "$total/${history.target}" else GroupNumbers.toEdit(total)
                setTextColor(text)
            }
        }
        view.background = background(fill, isToday = date == today, isSelected = date == selected)
        view.isSelected = date == selected
        view.contentDescription =
            listOfNotNull(
                fullName(date),
                getString(R.string.calendar_today).takeIf { date == today },
                total?.let { describe(history, date) } ?: getString(R.string.records_empty),
                getString(R.string.calendar_goal_reached).takeIf { content == Content.COUNTER && isFull(date) },
            ).joinToString()
        view.setOnClickListener {
            selected = if (selected == date) null else date
            showMonth()
        }
        return view
    }

    private fun isFull(date: LocalDate): Boolean = history.target != null && history.isReached(date)

    /** The total of [day], and what it has to reach. */
    private fun describe(history: DayHistory, day: LocalDate): String {
        val target = history.target?.let { " / ${GroupNumbers.format(BigDecimal(it))}" }.orEmpty()
        return GroupNumbers.format(history.totals[day] ?: BigDecimal.ZERO) + target
    }

    /** How much of the counter's color a day gets, from 0 to 1. */
    private fun strength(date: LocalDate, total: BigDecimal, month: DayHistory.Month): Float = when {
        isFull(date) -> 1f

        history.target != null || month.highest.signum() == 0 -> PALE

        else -> {
            val share = total.max(BigDecimal.ZERO).toFloat() / month.highest.toFloat()
            // Squared, so that high days stand out also when most of them are alike
            PALEST + (1 - PALEST) * share * share
        }
    }

    /** A ring marks today and the selected day. A gap separates it from the fill, which can have the same color. */
    private fun background(
        @ColorInt fill: Int?,
        isToday: Boolean,
        isSelected: Boolean,
    ): Drawable {
        val corner = dp(DAY_CORNER)
        val filled =
            GradientDrawable().apply {
                cornerRadius = corner
                setColor(fill ?: Color.TRANSPARENT)
            }
        val content =
            if (isToday || isSelected) {
                val ring =
                    GradientDrawable().apply {
                        cornerRadius = corner
                        setStroke(
                            dp(if (isSelected) SELECTED_RING else TODAY_RING).toInt(),
                            attr(if (isSelected) COLOR_PRIMARY else com.google.android.material.R.attr.colorOnSurface),
                        )
                    }
                filled.cornerRadius = corner - dp(RING_GAP)
                val gap = dp(RING_GAP).toInt()
                LayerDrawable(arrayOf(filled, ring)).apply { setLayerInset(0, gap, gap, gap, gap) }
            } else {
                filled
            }
        val mask =
            GradientDrawable().apply {
                cornerRadius = corner
                setColor(Color.WHITE)
            }
        val ripple = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorControlHighlight, Color.GRAY)
        return RippleDrawable(ColorStateList.valueOf(ripple), content, mask)
    }

    private fun showSelection(month: DayHistory.Month) {
        val date = selected
        findViewById<TextView>(R.id.calendarSelection).text =
            if (date == null) {
                getString(R.string.calendar_hint)
            } else {
                "${fullName(date)}: ${describe(history, date)}${if (isFull(date)) MARK else ""}"
            }
        showMembers(date)
        findViewById<TextView>(R.id.calendarTotal).apply {
            // Days on which some of the counters were reached don't add up to anything
            visibility = if (content == Content.SHARE) View.GONE else View.VISIBLE
            val name = group?.let { GroupNumbers.sumName(context, it) } ?: getString(R.string.overview_total)
            text = getString(R.string.calendar_total, name, format("LLLL yyyy", day), GroupNumbers.format(month.total))
        }
    }

    /** Lists the counters of a group with their totals of [date]. */
    private fun showMembers(date: LocalDate?) {
        val list = findViewById<LinearLayout>(R.id.calendarMembers)
        list.removeAllViews()
        if (date == null || content == Content.COUNTER) {
            return
        }
        for ((name, member) in members) {
            val row = layoutInflater.inflate(R.layout.chart_legend_row, list, false)
            row.findViewById<View>(R.id.legendColor).apply {
                val color = memberShades[name]?.accent(context)
                if (color == null) visibility = View.INVISIBLE else setBackgroundColor(color)
                if (memberShades.values.all { it == null }) visibility = View.GONE
            }
            row.findViewById<TextView>(R.id.legendName).text = GroupNumbers.describe(group!!, name)
            // In a sum it doesn't matter whether anything was counted, but a goal always does
            val showsMark = member.isReached(date) && (content == Content.SHARE || member.target != null)
            row.findViewById<TextView>(R.id.legendValue).text =
                describe(member, date) + if (showsMark) MARK else ""
            list.addView(row)
        }
    }

    /** Opens the records of the selected day, or of the whole month. */
    private fun showRecords() {
        startActivity(
            Intent(this, RecordsActivity::class.java)
                .putExtras(intent)
                .putExtra(RecordsActivity.EXTRA_PERIOD, selected?.toString() ?: day.toString("yyyy-MM")),
        )
    }

    /** In Joda-Time's numbering, from the user's choice or region. */
    private fun firstDayOfWeek(): Int {
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        FirstWeekday.of(prefs.getString(SharedPrefKeys.FIRST_WEEKDAY.key, null)).day?.let { return it }
        val first = Calendar.getInstance().firstDayOfWeek
        return if (first == Calendar.SUNDAY) DateTimeConstants.SUNDAY else first - 1
    }

    @ColorInt
    private fun accent(): Int = shades?.accent(this) ?: attr(COLOR_PRIMARY)

    @ColorInt
    private fun attr(id: Int): Int = MaterialColors.getColor(this, id, Color.GRAY)

    /** [color] on the background of the screen, see-through except for [strength]. */
    @ColorInt
    private fun mix(
        @ColorInt color: Int,
        strength: Float,
    ): Int = mixColors(attr(com.google.android.material.R.attr.colorSurface), color, strength)

    private fun fullName(date: LocalDate): String = "$date, ${format("EEE", date)}"

    private fun format(pattern: String, date: LocalDate): String =
        SimpleDateFormat(pattern, Locale.getDefault()).format(date.toDate())

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    private companion object {
        const val STATE_DAY = "day"
        const val STATE_SELECTED = "selected"
        const val MARK = " ✓"

        const val PALE = 0.18f
        const val PALEST = 0.12f
        const val PLAIN_CARD = 0.1f

        const val CARD_CORNER = 14f
        const val DAY_CORNER = 9f
        const val TODAY_RING = 1.5f
        const val SELECTED_RING = 2.5f
        const val RING_GAP = 4f
        const val WEEKDAY_TEXT = 12f

        val COLOR_PRIMARY = androidx.appcompat.R.attr.colorPrimary
    }
}

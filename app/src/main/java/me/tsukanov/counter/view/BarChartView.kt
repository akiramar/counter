package me.tsukanov.counter.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import com.google.android.material.color.MaterialColors
import me.tsukanov.counter.domain.ChartScale
import java.text.NumberFormat

/** Draws bars from zero, with the counters of a bar on top of each other. A tap selects a bar. */
class BarChartView(
    context: Context,
    attributes: AttributeSet?,
) : View(context, attributes) {
    /**
     * [labels] are below the bars. When there is no room for all, only every second, fifth and so on is shown, starting
     * from the one at [firstLabel]. [values] are by bar and then by counter, and [colors] by counter.
     */
    class Data(
        val labels: List<String>,
        val firstLabel: Int,
        val values: List<List<Long>>,
        val colors: List<Int>,
        val goal: Int?,
        val goalLabel: String,
    )

    var data: Data? = null
        set(value) {
            field = value
            ticks = value?.let(::ticksOf).orEmpty()
            invalidate()
        }

    var selected: Int? = null
        set(value) {
            field = value
            invalidate()
        }

    /** Gets the tapped bar. */
    var onSelect: (Int) -> Unit = {}

    private var ticks = emptyList<Long>()
    private var tappedX = 0f

    private val density = resources.displayMetrics.density
    private val text =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MaterialColors.getColor(this@BarChartView, com.google.android.material.R.attr.colorOnSurfaceVariant)
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)
        }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint().apply { strokeWidth = density }
    private val goalLine =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = text.color
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
            pathEffect = DashPathEffect(floatArrayOf(6 * density, 4 * density), 0f)
        }
    private val gridColor =
        MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceVariant)
    private val zeroColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline)
    private val selectionColor =
        MaterialColors.getColor(this, com.google.android.material.R.attr.colorSecondaryContainer)
    private val path = Path()

    private fun ticksOf(data: Data): List<Long> = ChartScale.ticks(
        data.values.minOfOrNull { bar -> bar.filter { it < 0 }.sum() } ?: 0,
        maxOf(data.values.maxOfOrNull { bar -> bar.filter { it > 0 }.sum() } ?: 0, (data.goal ?: 0).toLong()),
    )

    private fun format(number: Long): String = NumberFormat.getIntegerInstance().format(number)

    private val plotLeft: Float get() = (ticks.maxOfOrNull { text.measureText(format(it)) } ?: 0f) + 8 * density
    private val plotTop: Float get() = text.textSize + 4 * density
    private val plotBottom: Float get() = height - text.textSize - 8 * density
    private val slot: Float get() = (width - plotLeft) / data!!.values.size

    private fun y(value: Long): Float {
        val share = (value - ticks.first()).toFloat() / (ticks.last() - ticks.first())
        return plotBottom - share * (plotBottom - plotTop)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = data ?: return
        val left = plotLeft
        val slot = slot

        selected?.let {
            fill.color = selectionColor
            canvas.drawRect(left + it * slot, plotTop, left + (it + 1) * slot, plotBottom, fill)
        }
        text.textAlign = Paint.Align.RIGHT
        for (tick in ticks) {
            line.color = if (tick == 0L) zeroColor else gridColor
            canvas.drawLine(left, y(tick), width.toFloat(), y(tick), line)
            canvas.drawText(format(tick), left - 6 * density, y(tick) + text.textSize / 3, text)
        }
        val barWidth = minOf(MAX_BAR_WIDTH * density, slot - 2 * density).coerceAtLeast(1f)
        data.values.forEachIndexed { index, values ->
            // The others fade, because a full bar hides the background that marks it
            val alpha = if (selected == null || selected == index) OPAQUE else FADED
            drawBar(canvas, left + (index + 0.5f) * slot - barWidth / 2, barWidth, values, data.colors, alpha)
        }
        drawLabels(canvas, data, left, slot)
        data.goal?.let { drawGoal(canvas, it.toLong(), data.goalLabel, left) }
    }

    private fun drawBar(
        canvas: Canvas,
        x: Float,
        barWidth: Float,
        values: List<Long>,
        colors: List<Int>,
        alpha: Int,
    ) {
        for (sign in intArrayOf(1, -1)) {
            val parts = values.indices.filter { values[it] * sign > 0 }
            var from = 0L
            for (part in parts) {
                val to = from + values[part]
                // Parts are kept apart by a gap, and only the end of the whole bar is round
                val gap = if (from == 0L) 0f else minOf(GAP * density, kotlin.math.abs(y(to) - y(from)) / 2)
                val radius = if (part == parts.last()) minOf(RADIUS * density, barWidth / 2) else 0f
                fill.color = colors[part]
                fill.alpha = alpha
                path.rewind()
                if (sign > 0) {
                    val corners = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
                    path.addRoundRect(x, y(to), x + barWidth, y(from) - gap, corners, Path.Direction.CW)
                } else {
                    val corners = floatArrayOf(0f, 0f, 0f, 0f, radius, radius, radius, radius)
                    path.addRoundRect(x, y(from) + gap, x + barWidth, y(to), corners, Path.Direction.CW)
                }
                canvas.drawPath(path, fill)
                from = to
            }
        }
    }

    private fun drawLabels(canvas: Canvas, data: Data, left: Float, slot: Float) {
        val room = data.labels.maxOf { text.measureText(it) } + 6 * density
        val stride = LABEL_STRIDES.firstOrNull { it * slot >= room } ?: LABEL_STRIDES.last()
        text.textAlign = Paint.Align.CENTER
        data.labels.forEachIndexed { index, label ->
            if ((index - data.firstLabel) % stride == 0) {
                val half = text.measureText(label) / 2
                val x = (left + (index + 0.5f) * slot).coerceAtMost(width - half)
                canvas.drawText(label, x, height - 4 * density, text)
            }
        }
    }

    private fun drawGoal(canvas: Canvas, goal: Long, label: String, left: Float) {
        path.rewind()
        path.moveTo(left, y(goal))
        path.lineTo(width.toFloat(), y(goal))
        canvas.drawPath(path, goalLine)
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText(label, width.toFloat(), y(goal) - 4 * density, text)
    }

    @SuppressLint("ClickableViewAccessibility") // performClick is called, by way of the click listener below
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Where the finger was. The rest, such as giving way to scrolling, is the same as for any click
        tappedX = event.x
        return super.onTouchEvent(event)
    }

    init {
        setOnClickListener {
            val count = data?.values?.size ?: 0
            if (count > 0 && tappedX >= plotLeft) {
                onSelect(((tappedX - plotLeft) / slot).toInt().coerceIn(0, count - 1))
            }
        }
    }

    private companion object {
        const val MAX_BAR_WIDTH = 24
        const val RADIUS = 4
        const val GAP = 2
        const val OPAQUE = 255
        const val FADED = 110
        val LABEL_STRIDES = intArrayOf(1, 2, 3, 5, 6, 10, 20, 50, 100)
    }
}

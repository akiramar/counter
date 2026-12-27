package me.tsukanov.counter.view

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.core.content.ContextCompat
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CounterColor
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.IntegerCounter

/**
 * Lists groups, which have an icon and may have a sum, and counters with their values, which are [totals], and [colors].
 */
internal class CountersListAdapter(
    context: Context,
    private val totals: Map<String, Long>,
    private val colors: Map<String, CounterColor>,
) : ArrayAdapter<Any>(context, 0) {
    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        var convertView = convertView
        if (convertView == null) {
            convertView = LayoutInflater.from(context).inflate(R.layout.menu_row, null)
        }
        val titleView = convertView!!.findViewById<TextView>(R.id.row_title)
        val countView = convertView.findViewById<TextView>(R.id.row_count)

        val item = getItem(position)
        val group = item as? CounterGroup
        val counter = item as? IntegerCounter
        titleView.text = group?.name ?: counter?.name
        titleView.contentDescription = group?.let { context.getString(R.string.group_named, it.name) }
        titleView.setCompoundDrawablesRelativeWithIntrinsicBounds(
            if (group != null) ContextCompat.getDrawable(context, R.drawable.ic_several) else dot(counter),
            null,
            null,
            null,
        )
        countView.text =
            counter?.value?.toString()
                ?: group?.takeIf { it.hasSum }?.let { GroupNumbers.format(it.balanceOf(totals)) }

        return convertView
    }

    /** A dot in the color of the counter, or space for it if only other counters have a color. */
    private fun dot(counter: IntegerCounter?): Drawable? {
        if (colors.isEmpty()) {
            return null
        }
        return ContextCompat.getDrawable(context, R.drawable.ic_dot)!!.mutate().apply {
            setTint(colors[counter?.name]?.shades?.accent(context) ?: Color.TRANSPARENT)
        }
    }
}

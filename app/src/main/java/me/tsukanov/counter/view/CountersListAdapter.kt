package me.tsukanov.counter.view

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.IntegerCounter

/** Lists groups, which have an icon and may have a sum, and counters with their values, which are [totals]. */
internal class CountersListAdapter(
    context: Context,
    private val totals: Map<String, Long>,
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
            if (group != null) R.drawable.ic_several else 0,
            0,
            0,
            0,
        )
        countView.text =
            counter?.value?.toString()
                ?: group?.takeIf { it.hasSum }?.let { GroupNumbers.format(it.balanceOf(totals)) }

        return convertView
    }
}

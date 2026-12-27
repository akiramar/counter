package me.tsukanov.counter.view

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.activities.CalendarActivity
import me.tsukanov.counter.activities.GroupActivity
import me.tsukanov.counter.activities.RecordsActivity
import me.tsukanov.counter.domain.CountPeriod
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.infrastructure.BroadcastHelper
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import org.joda.time.LocalDate

/** Counts with all counters of a group on one screen, each with its own amount to add. */
class SeveralCountersFragment : CountingFragment() {
    private val storage get() = CounterApplication.component!!.localStorage()!!
    private val groupId get() = requireArguments().getLong(ARGUMENT_GROUP_ID)
    private var group: CounterGroup? = null
    private var sumView: TextView? = null
    private var rows = emptyList<Row>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.several_menu, menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val intent =
            when (item.itemId) {
                R.id.menu_edit_group ->
                    Intent(requireContext(), GroupActivity::class.java).putExtra(GroupActivity.EXTRA_GROUP_ID, groupId)

                R.id.menu_calendar ->
                    Intent(requireContext(), CalendarActivity::class.java)
                        .putExtra(RecordsActivity.EXTRA_GROUP_ID, groupId)

                else -> return super.onOptionsItemSelected(item)
            }
        startActivity(intent)
        return true
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.several_counters, container, false)
        setUpTimeAndPeriod(view)

        // It is missing if it was deleted in the meantime
        group = storage.readGroups().find { it.id == groupId }
        view.findViewById<View>(R.id.severalSum).visibility = if (group?.hasSum == true) View.VISIBLE else View.GONE
        view.findViewById<TextView>(R.id.severalSumName).text =
            group?.let { GroupNumbers.sumName(requireContext(), it) }
        sumView = view.findViewById(R.id.severalSumValue)

        val list = view.findViewById<LinearLayout>(R.id.severalRows)
        rows =
            group?.counterNames.orEmpty().map { name ->
                val rowView = inflater.inflate(R.layout.several_counters_row, list, false)
                list.addView(rowView)
                Row(rowView, storage.read(name)!!)
            }
        updateInterface()
        return view
    }

    override fun updateInterface() {
        shownDay = LocalDate()
        val totals = rows.associate { it.name to it.update().toLong() }
        // What there was at the start belongs only to all time
        sumView?.text =
            group?.let {
                GroupNumbers.format(if (period == CountPeriod.TOTAL) it.balanceOf(totals) else it.sumOf(totals))
            }
    }

    private inner class Row(
        view: View,
        private var counter: IntegerCounter,
    ) {
        val name: String get() = counter.name
        private val total: TextView = view.findViewById(R.id.severalTotal)
        private val amount: AmountInput
        private val goalProgress: GoalProgress

        init {
            val details = storage.readDetails(counter.name)
            view.findViewById<TextView>(R.id.severalName).text = details.title(counter.name)
            view.findViewById<View>(R.id.severalHeader).setOnClickListener {
                BroadcastHelper(requireContext()).sendSelectCounterBroadcast(counter.name)
            }
            val showNotes = sharedPrefs.getBoolean(SharedPrefKeys.SHOW_NOTES.key, true)
            view.findViewById<TextView>(R.id.severalNote).apply {
                text = details.note
                visibility = if (showNotes && details.note.isNotEmpty()) View.VISIBLE else View.GONE
            }
            view.findViewById<View>(R.id.addButton).contentDescription =
                getString(R.string.add_to_counter, counter.name)
            val shades = details.color?.shades
            (view as MaterialCardView).setCardBackgroundColor(shades?.card(view.context) ?: plainCard(view))
            if (shades != null) {
                shades.tintFilled(view.findViewById(R.id.addButton))
                shades.tintOutlined(view.findViewById(R.id.decreaseAmountButton))
                shades.tintOutlined(view.findViewById(R.id.increaseAmountButton))
            }
            goalProgress = GoalProgress(view, details.goal, shades)
            amount = AmountInput(view, details.step, { canAdd(counter, it) }, ::add)
        }

        /** A little darker or lighter than the screen, for a counter without a color. */
        private fun plainCard(view: View): Int = MaterialColors.layer(
            view,
            com.google.android.material.R.attr.colorSurface,
            com.google.android.material.R.attr.colorSurfaceVariant,
            PLAIN_CARD_OPACITY,
        )

        /** Returns the shown total. */
        fun update(): Int {
            val shown = storage.sum(counter.name, period, shownDay!!)
            total.text = shown.toString()
            goalProgress.update(counter.name, shownDay!!)
            amount.update()
            return shown
        }

        private fun add(added: Int) {
            try {
                counter = storage.click(counter.name, added, takeClickTime())!!
                signal(added)
            } catch (e: MissingCounterException) {
                Log.e(TAG, "Unable to record a click", e)
            }
            updateInterface()
        }
    }

    companion object {
        private val TAG: String = SeveralCountersFragment::class.java.simpleName
        private const val ARGUMENT_GROUP_ID = "groupId"
        private const val PLAIN_CARD_OPACITY = 0.5f

        fun forGroup(id: Long): SeveralCountersFragment = SeveralCountersFragment().apply {
            arguments = Bundle().apply { putLong(ARGUMENT_GROUP_ID, id) }
        }
    }
}

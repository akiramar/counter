package me.tsukanov.counter.view

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.infrastructure.BroadcastHelper
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import org.joda.time.LocalDate

/** Counts with several counters on one screen, each with its own amount to add. */
class SeveralCountersFragment : CountingFragment() {
    private val storage get() = CounterApplication.component!!.localStorage()!!
    private var rows = emptyList<Row>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.several_counters, container, false)
        setUpTimeAndPeriod(view)

        val list = view.findViewById<LinearLayout>(R.id.severalRows)
        rows =
            storage.readShown().map { name ->
                val rowView = inflater.inflate(R.layout.several_counters_row, list, false)
                list.addView(rowView)
                Row(rowView, storage.read(name)!!)
            }
        updateInterface()
        return view
    }

    override fun updateInterface() {
        shownDay = LocalDate()
        rows.forEach(Row::update)
    }

    private inner class Row(
        view: View,
        private var counter: IntegerCounter,
    ) {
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
            goalProgress = GoalProgress(view, details.goal)
            amount = AmountInput(view, details.step, { canAdd(counter, it) }, ::add)
        }

        fun update() {
            total.text = storage.sum(counter.name, period, shownDay!!).toString()
            goalProgress.update(counter.name, shownDay!!)
            amount.update()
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

    private companion object {
        val TAG: String = SeveralCountersFragment::class.java.simpleName
    }
}

package me.tsukanov.counter.view

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.Dialog
import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.activities.CalendarActivity
import me.tsukanov.counter.activities.RecordsActivity
import me.tsukanov.counter.domain.CounterColor
import me.tsukanov.counter.domain.Goal
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import me.tsukanov.counter.view.dialogs.DeleteDialog
import me.tsukanov.counter.view.dialogs.EditDialog
import me.tsukanov.counter.view.dialogs.InfoDialog
import org.joda.time.LocalDate
import org.joda.time.format.DateTimeFormat
import java.util.Locale

/** Counts with one counter. */
class CounterFragment : CountingFragment() {
    /** Name is used as a key to look up and modify counter value in storage.  */
    private var name: String? = null

    private var counterLabel: TextView? = null
    private var updateTimestampLabel: TextView? = null
    private var amount: AmountInput? = null
    private var noteInput: EditText? = null

    private var counter: IntegerCounter? = null

    /** How much one press counts, and the amount that is offered. */
    private var step = 1
    private var goal: Goal? = null
    private var color: CounterColor? = null
    private var goalProgress: GoalProgress? = null

    private fun restoreSavedState(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) {
            return
        }

        this.name = savedInstanceState.getString(STATE_SELECTED_COUNTER_NAME)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restoreSavedState(savedInstanceState)

        initCounter()
        val details = CounterApplication.component!!.localStorage()!!.readDetails(counter!!.name)
        step = details.step
        goal = details.goal
        color = details.color

        setHasOptionsMenu(true)
    }

    private fun initCounter() {
        val storage = CounterApplication.component!!.localStorage()
        try {
            val requestedCounter = requireArguments().getString(COUNTER_NAME_ATTRIBUTE)
            if (requestedCounter == null) {
                this.counter = storage!!.readAll(true)[0]
                return
            }
            this.counter = storage!!.read(requestedCounter)
        } catch (e: MissingCounterException) {
            Log.w(TAG, "Unable to find provided counter. Retrieving a different one.", e)
            this.counter = storage!!.readAll(true)[0]
        }
    }

    override fun onSaveInstanceState(savedInstanceState: Bundle) {
        savedInstanceState.putString(STATE_SELECTED_COUNTER_NAME, this.name)
        super.onSaveInstanceState(savedInstanceState)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val view = inflater.inflate(R.layout.counter, container, false)

        counterLabel = view.findViewById(R.id.counterLabel)
        color?.shades?.let {
            counterLabel!!.setTextColor(it.accent(view.context))
            it.tintFilled(view.findViewById(R.id.addButton))
        }

        noteInput = view.findViewById(R.id.noteInput)
        amount =
            AmountInput(view, step, { canAdd(counter!!, it) }) {
                noteInput!!.clearFocus()
                count(it)
            }

        goalProgress = GoalProgress(view, goal)

        setUpTimeAndPeriod(view)

        updateTimestampLabel = view.findViewById(R.id.updateTimestampLabel)

        if (sharedPrefs.getBoolean(SharedPrefKeys.HIDE_LAST_UPDATE.key, false)) {
            updateTimestampLabel!!.visibility = View.GONE
        }

        updateInterface()

        return view
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.counter_menu, menu)
    }

    fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        // Holding a volume key repeats it; count only the first press, like a mechanical counter
        if (event.repeatCount > 0) {
            return isCountingKey(keyCode)
        }
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (sharedPrefs.getBoolean(SharedPrefKeys.HARDWARE_BTN_CONTROL_ON.key, true)) {
                    count(step)
                    return true
                }
                return false
            }

            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (sharedPrefs.getBoolean(SharedPrefKeys.HARDWARE_BTN_CONTROL_ON.key, true)) {
                    count(-step)
                    return true
                }
                return false
            }

            else -> return false
        }
    }

    private fun isCountingKey(keyCode: Int): Boolean =
        (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            sharedPrefs.getBoolean(SharedPrefKeys.HARDWARE_BTN_CONTROL_ON.key, true)

    @SuppressLint("NonConstantResourceId")
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_reset -> {
                showResetConfirmationDialog()
                return true
            }

            R.id.menu_edit -> {
                showEditDialog()
                return true
            }

            R.id.menu_calendar -> {
                startActivity(
                    Intent(requireContext(), CalendarActivity::class.java)
                        .putExtra(RecordsActivity.EXTRA_COUNTER_NAME, counter!!.name),
                )
                return true
            }

            R.id.menu_info -> {
                InfoDialog.forCounter(counter!!.name).show(parentFragmentManager, InfoDialog.TAG)
                return true
            }

            R.id.menu_delete -> {
                showDeleteDialog()
                return true
            }

            else -> return super.onOptionsItemSelected(item)
        }
    }

    private fun showResetConfirmationDialog() {
        val dialog: Dialog =
            AlertDialog.Builder(activity)
                .setMessage(resources.getText(R.string.dialog_reset_title))
                .setCancelable(false)
                .setPositiveButton(
                    resources.getText(R.string.dialog_button_reset),
                ) { d: DialogInterface?, id: Int -> reset() }
                .setNegativeButton(resources.getText(R.string.dialog_button_cancel), null)
                .create()
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        dialog.show()
    }

    private fun showEditDialog() {
        val dialog = EditDialog.newInstance(counter!!.name, counter!!.value)
        dialog.show(parentFragmentManager, EditDialog.TAG)
    }

    private fun showDeleteDialog() {
        val dialog = DeleteDialog.newInstance(counter!!.name)
        dialog.show(parentFragmentManager, DeleteDialog.TAG)
    }

    /** Adds [amount], which can be negative, to the counter. */
    private fun count(amount: Int) {
        click(amount)
        signal(amount)
        updateInterface()
    }

    private fun click(delta: Int) {
        try {
            counter =
                CounterApplication.component!!.localStorage()!!
                    .click(counter!!.name, delta, takeClickTime(), noteInput!!.text.toString())
        } catch (e: MissingCounterException) {
            Log.e(TAG, "Unable to record a click", e)
        }
        // So that a forgotten note can't end up on later clicks
        noteInput!!.setText("")
    }

    private fun reset() {
        try {
            counter!!.reset()
        } catch (e: Exception) {
            Log.getStackTraceString(e)
            throw RuntimeException(e)
        }

        saveValue()
        updateInterface()
    }

    /** Updates UI elements of the fragment based on current value of the counter.  */
    @SuppressLint("SetTextI18n")
    override fun updateInterface() {
        val today = LocalDate()
        shownDay = today
        counterLabel!!.text =
            CounterApplication.component!!.localStorage()!!.sum(counter!!.name, period, today).toString()

        goalProgress!!.update(counter!!.name, today)

        amount!!.update()

        if (counter!!.lastUpdatedDate != null) {
            try {
                val formattedTimestamp =
                    counter!!.lastUpdatedDate!!.toString(
                        DateTimeFormat.forPattern("yyyy-MM-dd HH:mm:ss")
                            .withLocale(Locale.getDefault()),
                    )
                updateTimestampLabel!!.text =
                    getString(R.string.last_update_timestamp).replace("{timestamp}", formattedTimestamp)
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Failed to change last updated date", e)
            }
        }
    }

    private fun saveValue() {
        val storage = CounterApplication.component!!.localStorage()
        storage!!.write(counter)
    }

    companion object {
        private val TAG: String = CounterFragment::class.java.simpleName

        const val COUNTER_NAME_ATTRIBUTE: String = "COUNTER_NAME"

        const val DEFAULT_VALUE: Int = 0
        private const val STATE_SELECTED_COUNTER_NAME = "SELECTED_COUNTER_NAME"
    }
}

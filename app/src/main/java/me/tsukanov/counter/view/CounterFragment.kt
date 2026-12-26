package me.tsukanov.counter.view

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Bundle
import android.os.Vibrator
import android.util.Log
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceManager
import com.google.android.material.button.MaterialButtonToggleGroup
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.CountPeriod
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import me.tsukanov.counter.view.dialogs.DeleteDialog
import me.tsukanov.counter.view.dialogs.EditDialog
import me.tsukanov.counter.view.dialogs.InfoDialog
import org.apache.commons.text.StringSubstitutor
import org.joda.time.DateTime
import org.joda.time.LocalDate
import org.joda.time.format.DateTimeFormat
import java.util.Locale
import java.util.Map

class CounterFragment : Fragment() {
    /** Name is used as a key to look up and modify counter value in storage.  */
    private var name: String? = null

    private var sharedPrefs: SharedPreferences? = null
    private var vibrator: Vibrator? = null

    private var counterLabel: TextView? = null
    private var updateTimestampLabel: TextView? = null
    private var clickTimeButton: Button? = null
    private var amountInput: EditText? = null
    private var addButton: Button? = null

    private var counter: IntegerCounter? = null

    private var period = CountPeriod.TOTAL

    /** The day for which the value is shown. */
    private var shownDay: LocalDate? = null

    /** When the next click was made, or null for the moment it is made. */
    private var clickTime: DateTime? = null
    private val clickTimeRefresh =
        object : Runnable {
            override fun run() {
                updateClickTime()
                if (shownDay != LocalDate()) {
                    updateInterface()
                }
                clickTimeButton?.postDelayed(this, CLICK_TIME_REFRESH_INTERVAL)
            }
        }

    private var soundPool: SoundPool? = null
    private var incrementSound = 0
    private var decrementSound = 0

    private fun restoreSavedState(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) {
            return
        }

        this.name = savedInstanceState.getString(STATE_SELECTED_COUNTER_NAME)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restoreSavedState(savedInstanceState)

        vibrator = requireActivity().getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        sharedPrefs = PreferenceManager.getDefaultSharedPreferences(requireActivity())

        initCounter()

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

    override fun onResume() {
        super.onResume()
        clickTimeRefresh.run()

        // SoundPool can play the same short sound again before the previous one has finished
        val attributes =
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        soundPool =
            SoundPool.Builder().setMaxStreams(MAX_SOUND_STREAMS).setAudioAttributes(attributes).build().also {
                incrementSound = it.load(context, R.raw.increment_sound, 1)
                decrementSound = it.load(context, R.raw.decrement_sound, 1)
            }
    }

    override fun onPause() {
        super.onPause()
        clickTimeButton?.removeCallbacks(clickTimeRefresh)

        soundPool?.release()
        soundPool = null
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val view = inflater.inflate(R.layout.counter, container, false)

        counterLabel = view.findViewById(R.id.counterLabel)

        setUpAmount(view)

        clickTimeButton = view.findViewById(R.id.clickTimeButton)
        clickTimeButton!!.setOnClickListener { v: View? ->
            ClickTimePicker(requireContext()) {
                clickTime = it
                updateClickTime()
            }.show(clickTime ?: DateTime())
        }

        setUpPeriodToggle(view.findViewById(R.id.periodToggle))

        updateTimestampLabel = view.findViewById(R.id.updateTimestampLabel)

        if (sharedPrefs!!.getBoolean(SharedPrefKeys.HIDE_LAST_UPDATE.key, false)) {
            updateTimestampLabel!!.visibility = View.GONE
        }

        updateInterface()

        return view
    }

    private fun setUpPeriodToggle(toggle: MaterialButtonToggleGroup) {
        period = CountPeriod.of(sharedPrefs!!.getString(SharedPrefKeys.COUNT_PERIOD.key, null))
        toggle.check(PERIOD_BUTTONS.getValue(period))
        toggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                period = PERIOD_BUTTONS.entries.first { it.value == checkedId }.key
                sharedPrefs!!.edit { putString(SharedPrefKeys.COUNT_PERIOD.key, period.name) }
                updateInterface()
            }
        }
    }

    private fun setUpAmount(view: View) {
        amountInput = view.findViewById(R.id.amountInput)
        amountInput!!.doAfterTextChanged { updateAddButton() }
        view.findViewById<View>(R.id.decreaseAmountButton).setOnClickListener { changeAmount(-1) }
        view.findViewById<View>(R.id.increaseAmountButton).setOnClickListener { changeAmount(1) }

        addButton = view.findViewById(R.id.addButton)
        addButton!!.setOnClickListener {
            val amount = amount ?: return@setOnClickListener
            // So that a forgotten amount can't be added again
            setAmount(1)
            amountInput!!.clearFocus()
            ViewCompat.getWindowInsetsController(it)?.hide(WindowInsetsCompat.Type.ime())
            count(amount)
        }
    }

    private val amount: Int? get() = amountInput!!.text.toString().toIntOrNull()

    private fun setAmount(amount: Int) {
        amountInput!!.setText(amount.toString())
        amountInput!!.setSelection(amountInput!!.length())
    }

    private fun changeAmount(delta: Int) {
        val changed = (amount ?: 0).toLong() + delta
        setAmount(changed.coerceIn(-MAX_AMOUNT, MAX_AMOUNT).toInt())
    }

    private fun updateAddButton() {
        val amount = amount ?: 0
        addButton!!.isEnabled =
            amount != 0 &&
            counter!!.value.toLong() + amount in IntegerCounter.MIN_VALUE.toLong()..IntegerCounter.MAX_VALUE.toLong()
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
                if (sharedPrefs!!.getBoolean(SharedPrefKeys.HARDWARE_BTN_CONTROL_ON.key, true)) {
                    count(1)
                    return true
                }
                return false
            }

            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (sharedPrefs!!.getBoolean(SharedPrefKeys.HARDWARE_BTN_CONTROL_ON.key, true)) {
                    count(-1)
                    return true
                }
                return false
            }

            else -> return false
        }
    }

    private fun isCountingKey(keyCode: Int): Boolean =
        (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            sharedPrefs!!.getBoolean(SharedPrefKeys.HARDWARE_BTN_CONTROL_ON.key, true)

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
        vibrate(if (amount > 0) DEFAULT_VIBRATION_DURATION else DEFAULT_VIBRATION_DURATION + 20)
        playSound(if (amount > 0) incrementSound else decrementSound)

        updateInterface()
    }

    private fun updateClickTime() {
        val time = (clickTime ?: DateTime()).toString("yyyy-MM-dd HH:mm")
        clickTimeButton?.text = if (clickTime == null) time else getString(R.string.click_time_picked, time)
    }

    private fun click(delta: Int) {
        try {
            counter =
                CounterApplication.component!!.localStorage()!!.click(counter!!.name, delta, clickTime ?: DateTime())
        } catch (e: MissingCounterException) {
            Log.e(TAG, "Unable to record a click", e)
        }
        // So that a forgotten earlier time can't end up on later clicks
        clickTime = null
        updateClickTime()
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
    private fun updateInterface() {
        val today = LocalDate()
        shownDay = today
        counterLabel!!.text =
            CounterApplication.component!!.localStorage()!!.sum(counter!!.name, period, today).toString()

        updateAddButton()

        if (counter!!.lastUpdatedDate != null) {
            try {
                val formattedTimestamp =
                    counter!!.lastUpdatedDate!!.toString(
                        DateTimeFormat.forPattern("yyyy-MM-dd HH:mm:ss")
                            .withLocale(Locale.getDefault()),
                    )
                updateTimestampLabel!!.text = StringSubstitutor.replace(
                    resources.getText(R.string.last_update_timestamp),
                    Map.of("timestamp", formattedTimestamp),
                    "{",
                    "}",
                )
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Failed to change last updated date", e)
            }
        }
    }

    private fun saveValue() {
        val storage = CounterApplication.component!!.localStorage()
        storage!!.write(counter)
    }

    /** Triggers vibration for a specified duration, if vibration is turned on.  */
    private fun vibrate(duration: Long) {
        if (sharedPrefs!!.getBoolean(SharedPrefKeys.VIBRATION_ON.key, true)) {
            try {
                vibrator!!.vibrate(duration)
            } catch (e: Exception) {
                Log.e(TAG, "Unable to vibrate", e)
            }
        }
    }

    /** Plays sound if sounds are turned on.  */
    private fun playSound(sound: Int) {
        if (sharedPrefs!!.getBoolean(SharedPrefKeys.SOUNDS_ON.key, false)) {
            soundPool?.play(sound, 1f, 1f, 1, 0, 1f)
        }
    }

    companion object {
        private val TAG: String = CounterFragment::class.java.simpleName

        const val COUNTER_NAME_ATTRIBUTE: String = "COUNTER_NAME"

        const val DEFAULT_VALUE: Int = 0
        private const val DEFAULT_VIBRATION_DURATION: Long = 30 // Milliseconds
        private const val CLICK_TIME_REFRESH_INTERVAL: Long = 1_000 // Milliseconds
        private const val MAX_SOUND_STREAMS = 4
        private const val MAX_AMOUNT = 999_999_999L

        private val PERIOD_BUTTONS =
            mapOf(
                CountPeriod.TOTAL to R.id.periodTotal,
                CountPeriod.YEAR to R.id.periodYear,
                CountPeriod.MONTH to R.id.periodMonth,
                CountPeriod.DAY to R.id.periodDay,
            )

        private const val STATE_SELECTED_COUNTER_NAME = "SELECTED_COUNTER_NAME"
    }
}

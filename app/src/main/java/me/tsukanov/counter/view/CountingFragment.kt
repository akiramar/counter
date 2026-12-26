package me.tsukanov.counter.view

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Bundle
import android.os.Vibrator
import android.util.Log
import android.view.View
import android.widget.Button
import androidx.core.content.edit
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceManager
import com.google.android.material.button.MaterialButtonToggleGroup
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.CountPeriod
import me.tsukanov.counter.domain.IntegerCounter
import org.joda.time.DateTime
import org.joda.time.LocalDate

/** What the screens for counting have in common: the time of the next click, the shown period, sounds and vibration. */
abstract class CountingFragment : Fragment() {
    protected lateinit var sharedPrefs: SharedPreferences
        private set
    private var vibrator: Vibrator? = null

    protected var period: CountPeriod = CountPeriod.TOTAL
        private set

    /** The day for which the values are shown. */
    protected var shownDay: LocalDate? = null

    private var clickTimeButton: Button? = null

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

    /** Shows the current values. */
    protected abstract fun updateInterface()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vibrator = requireActivity().getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        sharedPrefs = PreferenceManager.getDefaultSharedPreferences(requireActivity())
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

    protected fun setUpTimeAndPeriod(view: View) {
        clickTimeButton = view.findViewById(R.id.clickTimeButton)
        clickTimeButton!!.setOnClickListener {
            ClickTimePicker(requireContext()) {
                clickTime = it
                updateClickTime()
            }.show(clickTime ?: DateTime())
        }

        val toggle = view.findViewById<MaterialButtonToggleGroup>(R.id.periodToggle)
        period = CountPeriod.of(sharedPrefs.getString(SharedPrefKeys.COUNT_PERIOD.key, null))
        toggle.check(PERIOD_BUTTONS.getValue(period))
        toggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                period = PERIOD_BUTTONS.entries.first { it.value == checkedId }.key
                sharedPrefs.edit { putString(SharedPrefKeys.COUNT_PERIOD.key, period.name) }
                updateInterface()
            }
        }
    }

    /** Returns the time for a click, and forgets it so that it can't end up on later clicks. */
    protected fun takeClickTime(): DateTime {
        val time = clickTime ?: DateTime()
        clickTime = null
        updateClickTime()
        return time
    }

    private fun updateClickTime() {
        val time = (clickTime ?: DateTime()).toString("yyyy-MM-dd HH:mm")
        clickTimeButton?.text = if (clickTime == null) time else getString(R.string.click_time_picked, time)
    }

    protected fun canAdd(counter: IntegerCounter, amount: Int): Boolean =
        counter.value.toLong() + amount in IntegerCounter.MIN_VALUE.toLong()..IntegerCounter.MAX_VALUE.toLong()

    /** Vibrates and plays a sound for an added or subtracted amount, if they are turned on. */
    protected fun signal(amount: Int) {
        if (sharedPrefs.getBoolean(SharedPrefKeys.VIBRATION_ON.key, true)) {
            try {
                vibrator!!.vibrate(
                    if (amount > 0) DEFAULT_VIBRATION_DURATION else DEFAULT_VIBRATION_DURATION + 20,
                )
            } catch (e: Exception) {
                Log.e(TAG, "Unable to vibrate", e)
            }
        }
        if (sharedPrefs.getBoolean(SharedPrefKeys.SOUNDS_ON.key, false)) {
            soundPool?.play(if (amount > 0) incrementSound else decrementSound, 1f, 1f, 1, 0, 1f)
        }
    }

    companion object {
        private val TAG: String = CountingFragment::class.java.simpleName

        private const val DEFAULT_VIBRATION_DURATION: Long = 30 // Milliseconds
        private const val CLICK_TIME_REFRESH_INTERVAL: Long = 1_000 // Milliseconds
        private const val MAX_SOUND_STREAMS = 4

        /** The buttons in the layout period_toggle. */
        val PERIOD_BUTTONS =
            mapOf(
                CountPeriod.TOTAL to R.id.periodTotal,
                CountPeriod.YEAR to R.id.periodYear,
                CountPeriod.MONTH to R.id.periodMonth,
                CountPeriod.DAY to R.id.periodDay,
            )
    }
}

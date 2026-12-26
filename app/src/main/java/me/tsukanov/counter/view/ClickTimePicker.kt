package me.tsukanov.counter.view

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.DialogInterface
import android.text.format.DateFormat
import android.widget.Toast
import me.tsukanov.counter.R
import org.joda.time.DateTime
import java.util.Calendar

/** Asks for the date and then the time of a click made earlier. */
class ClickTimePicker(
    private val context: Context,
    private val onPicked: (DateTime?) -> Unit,
) {
    /** Calls back with the picked time, or with null for the current one. Cancelling changes nothing. */
    fun show(initial: DateTime) {
        val dialog =
            DatePickerDialog(
                context,
                { _, year, month, day -> showTime(initial, year, month, day) },
                initial.year,
                initial.monthOfYear - 1,
                initial.dayOfMonth,
            )
        dialog.datePicker.maxDate = System.currentTimeMillis()
        dialog.setButton(DialogInterface.BUTTON_NEUTRAL, context.getString(R.string.click_time_now)) { _, _ ->
            onPicked(null)
        }
        dialog.show()
    }

    private fun showTime(initial: DateTime, year: Int, month: Int, day: Int) {
        TimePickerDialog(
            context,
            { _, hour, minute ->
                // A calendar copes with times skipped by daylight saving
                val calendar = Calendar.getInstance()
                calendar.clear()
                calendar.set(year, month, day, hour, minute)
                val picked = DateTime(calendar.timeInMillis)
                if (picked.isAfterNow) {
                    Toast.makeText(context, R.string.toast_future_time, Toast.LENGTH_LONG).show()
                } else {
                    onPicked(picked)
                }
            },
            initial.hourOfDay,
            initial.minuteOfHour,
            DateFormat.is24HourFormat(context),
        ).show()
    }
}

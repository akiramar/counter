package me.tsukanov.counter.view.dialogs

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.view.ClickTimePicker
import org.joda.time.DateTime

/** Corrects or deletes one record. */
class RecordDialog : DialogFragment() {
    private val storage get() = CounterApplication.component!!.localStorage()!!

    /** The time picked here, or null if it wasn't changed. */
    private var pickedTime: DateTime? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val id = requireArguments().getLong(ARGUMENT_ID)
        val record = storage.readRecords().find { it.id == id }
        val builder = MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.record_edit)
        if (record == null) {
            // Deleted elsewhere in the meantime
            return builder.setMessage(R.string.record_missing).setPositiveButton(android.R.string.ok, null).create()
        }
        pickedTime = savedInstanceState?.getString(STATE_TIME)?.let(DateTime::parse)

        val view = layoutInflater.inflate(R.layout.dialog_record, null)
        setUp(view, record)
        val dialog =
            builder
                .setView(view)
                .setPositiveButton(R.string.dialog_button_save, null)
                .setNegativeButton(R.string.dialog_button_cancel, null)
                .setNeutralButton(R.string.dialog_button_delete, null)
                .create()
        dialog.setOnShowListener {
            // Set here so that the dialog stays open if something needs fixing or confirming
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val changed = read(view, record)
                if (changed != null) {
                    storage.updateRecord(changed)
                    finish()
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                confirmDelete(requireContext(), id) { finish() }
            }
        }
        return dialog
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TIME, pickedTime?.toString())
    }

    private fun setUp(view: View, record: CounterRecord) {
        val counters = view.findViewById<Spinner>(R.id.record_counter)
        val names =
            if (record is CounterRecord.Summary) {
                listOf(record.counterName)
            } else {
                storage.readAll(false).map { it!!.name }
            }
        counters.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, names)
        counters.setSelection(names.indexOf(record.counterName))
        counters.isEnabled = names.size > 1

        val clickValue = view.findViewById<Spinner>(R.id.record_click_value)
        clickValue.adapter =
            ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, listOf("+1", "-1"))
        clickValue.setSelection(if (record.value > 0) 0 else 1)
        clickValue.visibility = if (record is CounterRecord.Click) View.VISIBLE else View.GONE

        view.findViewById<View>(R.id.record_value_layout).visibility =
            if (record is CounterRecord.Click) View.GONE else View.VISIBLE
        view.findViewById<EditText>(R.id.record_value).setText(record.value.toString())

        val monthLayout = view.findViewById<View>(R.id.record_month_layout)
        if (record is CounterRecord.Summary) {
            view.findViewById<EditText>(R.id.record_month).setText(record.from.monthOfYear.toString())
        } else {
            monthLayout.visibility = View.GONE
        }

        val timeButton = view.findViewById<Button>(R.id.record_time)
        val time = timeOf(record)
        if (time == null) {
            timeButton.visibility = View.GONE
            return
        }
        timeButton.text = (pickedTime ?: time).toString(TIME_FORMAT)
        timeButton.setOnClickListener {
            ClickTimePicker(requireContext()) { picked ->
                pickedTime = picked ?: DateTime()
                timeButton.text = pickedTime!!.toString(TIME_FORMAT)
            }.show(pickedTime ?: time)
        }
    }

    private fun timeOf(record: CounterRecord): DateTime? = when (record) {
        is CounterRecord.Click -> record.at
        is CounterRecord.Correction -> record.at
        is CounterRecord.Summary -> null
    }

    /** Returns the record as changed in the dialog, or null after pointing out what is wrong. */
    private fun read(view: View, record: CounterRecord): CounterRecord? {
        val name = view.findViewById<Spinner>(R.id.record_counter).selectedItem as String
        return when (record) {
            is CounterRecord.Click -> {
                val value = if (view.findViewById<Spinner>(R.id.record_click_value).selectedItemPosition == 0) 1 else -1
                record.copy(counterName = name, value = value, at = pickedTime ?: record.at)
            }

            is CounterRecord.Correction -> {
                val value = readValue(view) ?: return null
                record.copy(counterName = name, value = value, at = pickedTime ?: record.at)
            }

            is CounterRecord.Summary -> {
                val value = readValue(view) ?: return null
                val months = 1..record.to.monthOfYear
                val month = number(view, R.id.record_month_layout, R.id.record_month, months) ?: return null
                record.copy(value = value, from = record.from.withMonthOfYear(month))
            }
        }
    }

    private fun readValue(view: View): Int? =
        number(view, R.id.record_value_layout, R.id.record_value, -MAX_VALUE..MAX_VALUE)

    private fun number(view: View, layoutId: Int, inputId: Int, range: IntRange): Int? {
        val value = view.findViewById<EditText>(inputId).text.toString().toIntOrNull()?.takeIf { it in range }
        view.findViewById<TextInputLayout>(layoutId).error =
            if (value == null) getString(R.string.summary_range, range.first, range.last) else null
        return value
    }

    private fun finish() {
        parentFragmentManager.setFragmentResult(RESULT_CHANGED, Bundle.EMPTY)
        dismiss()
    }

    companion object {
        const val TAG: String = "RecordDialog"
        const val RESULT_CHANGED: String = "recordChanged"
        private const val ARGUMENT_ID = "id"
        private const val STATE_TIME = "time"
        private const val MAX_VALUE = 999_999_999
        private const val TIME_FORMAT = "yyyy-MM-dd HH:mm:ss"

        /** Deletes a record if the user agrees. */
        fun confirmDelete(context: Context, id: Long, onDeleted: () -> Unit) {
            MaterialAlertDialogBuilder(context)
                .setMessage(R.string.record_delete_confirmation)
                .setPositiveButton(R.string.dialog_button_delete) { _, _ ->
                    CounterApplication.component!!.localStorage()!!.deleteRecord(id)
                    onDeleted()
                }.setNegativeButton(R.string.dialog_button_cancel, null)
                .show()
        }

        fun newInstance(id: Long): RecordDialog = RecordDialog().apply {
            arguments = Bundle().apply { putLong(ARGUMENT_ID, id) }
        }
    }
}

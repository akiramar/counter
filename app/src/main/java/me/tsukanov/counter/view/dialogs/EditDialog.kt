package me.tsukanov.counter.view.dialogs

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import android.text.InputFilter
import android.text.InputFilter.LengthFilter
import android.util.Log
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.activities.MainActivity
import me.tsukanov.counter.domain.CounterDetails
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.domain.IntegerCounter.Companion.valueCharLimit
import me.tsukanov.counter.infrastructure.BroadcastHelper
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import me.tsukanov.counter.view.ColorInput
import me.tsukanov.counter.view.CounterFragment
import me.tsukanov.counter.view.GoalInput
import me.tsukanov.counter.widget.WidgetCounters
import org.joda.time.DateTime

class EditDialog : DialogFragment() {
    private var colorInput: ColorInput? = null

    @SuppressLint("SetTextI18n")
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val oldName = requireArguments().getString(BUNDLE_ARGUMENT_NAME)
        val oldValue = requireArguments().getInt(BUNDLE_ARGUMENT_VALUE)

        val activity = activity as MainActivity?

        val dialogView = layoutInflater.inflate(R.layout.dialog_edit, null)

        val nameInput = dialogView.findViewById<EditText>(R.id.edit_name)
        nameInput.setText(oldName)

        val valueInput = dialogView.findViewById<EditText>(R.id.edit_value)
        valueInput.setText(oldValue.toString())

        val valueFilter = arrayOfNulls<InputFilter>(1)
        valueFilter[0] = LengthFilter(valueCharLimit)
        valueInput.filters = valueFilter

        val noteInput = dialogView.findViewById<EditText>(R.id.edit_note)
        val details = readDetails(oldName!!)
        noteInput.setText(details.note)

        val stepInput = dialogView.findViewById<EditText>(R.id.edit_step)
        stepInput.setText(details.step.toString())

        val goalInput = GoalInput(dialogView, details.goal)
        colorInput = ColorInput(dialogView, details.color, savedInstanceState)

        val dialog: Dialog =
            AlertDialog.Builder(getActivity())
                .setView(dialogView)
                .setTitle(getString(R.string.dialog_edit_title))
                .setPositiveButton(
                    resources.getText(R.string.dialog_button_apply),
                ) { d: DialogInterface?, which: Int ->
                    var newName: String? = nameInput.text.toString().trim { it <= ' ' }
                    if (newName!!.isEmpty()) {
                        newName = oldName
                    }

                    var newValue: Int
                    val valueInputContents = valueInput.text.toString()
                    if (valueInputContents != "") {
                        try {
                            newValue = valueInputContents.toInt()
                        } catch (e: NumberFormatException) {
                            Log.w(TAG, "Unable to parse new value", e)
                            Toast.makeText(
                                activity,
                                resources.getText(R.string.toast_unable_to_modify),
                                Toast.LENGTH_SHORT,
                            )
                                .show()
                            newValue = CounterFragment.DEFAULT_VALUE
                        }
                    } else {
                        newValue = CounterFragment.DEFAULT_VALUE
                    }

                    val storage = CounterApplication.component!!.localStorage()

                    // Overwriting another counter would lose its history
                    if (!storage!!.rename(oldName, newName!!)) {
                        Toast.makeText(activity, R.string.toast_name_taken, Toast.LENGTH_LONG).show()
                        return@setPositiveButton
                    }
                    WidgetCounters(requireContext()).rename(oldName, newName)
                    storage.write(IntegerCounter(newName, newValue, DateTime()))
                    storage.writeDetails(
                        newName,
                        noteInput.text.toString(),
                        stepInput.text.toString().toIntOrNull() ?: 1,
                        goalInput.goal,
                        colorInput!!.color,
                    )

                    BroadcastHelper(requireContext()).sendSelectCounterBroadcast(newName)
                }
                .setNegativeButton(resources.getText(R.string.dialog_button_cancel), null)
                .create()

        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )

        return dialog
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        colorInput?.saveState(outState)
    }

    private fun readDetails(counterName: String): CounterDetails = try {
        CounterApplication.component!!.localStorage()!!.readDetails(counterName)
    } catch (e: MissingCounterException) {
        Log.w(TAG, "The counter was deleted in the meantime", e)
        CounterDetails("", null)
    }

    companion object {
        val TAG: String = EditDialog::class.java.simpleName

        private const val BUNDLE_ARGUMENT_NAME = "name"
        private const val BUNDLE_ARGUMENT_VALUE = "value"

        fun newInstance(counterName: String, counterValue: Int): EditDialog {
            val dialog = EditDialog()

            val arguments = Bundle()
            arguments.putString(BUNDLE_ARGUMENT_NAME, counterName)
            arguments.putInt(BUNDLE_ARGUMENT_VALUE, counterValue)
            dialog.arguments = arguments

            return dialog
        }
    }
}

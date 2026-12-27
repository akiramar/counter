package me.tsukanov.counter.view.dialogs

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
import me.tsukanov.counter.domain.CounterColor
import me.tsukanov.counter.domain.Goal
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.domain.IntegerCounter.Companion.valueCharLimit
import me.tsukanov.counter.infrastructure.BroadcastHelper
import me.tsukanov.counter.view.ColorInput
import me.tsukanov.counter.view.CounterFragment
import me.tsukanov.counter.view.GoalInput

class AddDialog : DialogFragment() {
    private var colorInput: ColorInput? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val activity = activity as MainActivity?

        val dialogView = layoutInflater.inflate(R.layout.dialog_edit, null)

        val nameInput = dialogView.findViewById<EditText>(R.id.edit_name)

        val valueInput = dialogView.findViewById<EditText>(R.id.edit_value)
        val valueFilter = arrayOfNulls<InputFilter>(1)
        valueFilter[0] = LengthFilter(valueCharLimit)
        valueInput.filters = valueFilter

        val goalInput = GoalInput(dialogView, null)
        colorInput = ColorInput(dialogView, null, savedInstanceState)

        val dialog: Dialog =
            AlertDialog.Builder(getActivity())
                .setView(dialogView)
                .setTitle(getString(R.string.dialog_add_title))
                .setPositiveButton(
                    resources.getText(R.string.dialog_button_add),
                ) { d: DialogInterface?, which: Int ->
                    var name = nameInput.text.toString().trim { it <= ' ' }
                    if (name.isEmpty()) {
                        name = generateDefaultName()
                    }

                    var value: Int
                    val valueInputContents = valueInput.text.toString().trim { it <= ' ' }
                    if (!valueInputContents.isEmpty()) {
                        try {
                            value = valueInputContents.toInt()
                        } catch (e: NumberFormatException) {
                            Log.w(TAG, "Unable to parse new value", e)
                            Toast.makeText(
                                activity,
                                resources.getText(R.string.toast_unable_to_modify),
                                Toast.LENGTH_SHORT,
                            )
                                .show()
                            value = CounterFragment.DEFAULT_VALUE
                        }
                    } else {
                        value = CounterFragment.DEFAULT_VALUE
                    }
                    addCounter(
                        IntegerCounter(name, value),
                        dialogView.findViewById<EditText>(R.id.edit_note).text.toString(),
                        dialogView.findViewById<EditText>(R.id.edit_step).text.toString().toIntOrNull() ?: 1,
                        goalInput.goal,
                        colorInput!!.color,
                    )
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

    private fun addCounter(
        counter: IntegerCounter,
        note: String,
        step: Int,
        goal: Goal?,
        color: CounterColor?,
    ) {
        val storage = CounterApplication.component!!.localStorage()!!
        if (storage.readAll(false).any { it!!.name == counter.name }) {
            Toast.makeText(requireContext(), R.string.toast_name_taken, Toast.LENGTH_LONG).show()
            return
        }
        storage.write(counter)
        storage.writeDetails(counter.name, note, step, goal, color)
        BroadcastHelper(requireContext()).sendSelectCounterBroadcast(counter.name)
    }

    private fun generateDefaultName(): String {
        val existingNames: MutableSet<String> = HashSet()
        for (c in CounterApplication.component!!.localStorage()!!.readAll(false)) {
            existingNames.add(c!!.name)
        }

        val namePrefix = getString(R.string.app_name) + " "
        var nameSuffix = existingNames.size + 1
        while (existingNames.contains(namePrefix + nameSuffix)) {
            nameSuffix++
        }
        return namePrefix + nameSuffix
    }

    companion object {
        val TAG: String = AddDialog::class.java.simpleName
    }
}

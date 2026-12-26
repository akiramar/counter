package me.tsukanov.counter.view.dialogs

import android.app.Dialog
import android.os.Bundle
import androidx.fragment.app.DialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R

/** Lets the user choose the counters that are shown together. */
class SelectCountersDialog : DialogFragment() {
    private val selected = mutableSetOf<String>()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val storage = CounterApplication.component!!.localStorage()!!
        val names = storage.readAll(false).map { it!!.name }.toTypedArray()
        selected.clear()
        selected.addAll(savedInstanceState?.getStringArrayList(STATE_SELECTED) ?: storage.readShown())
        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.select_counters)
            .setMultiChoiceItems(names, names.map { it in selected }.toBooleanArray()) { _, index, isChecked ->
                if (isChecked) selected.add(names[index]) else selected.remove(names[index])
            }.setPositiveButton(R.string.dialog_button_save) { _, _ ->
                storage.writeShown(selected)
                parentFragmentManager.setFragmentResult(RESULT_SHOW, Bundle.EMPTY)
            }.setNegativeButton(R.string.dialog_button_cancel, null)
            .create()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(STATE_SELECTED, ArrayList(selected))
    }

    companion object {
        const val TAG: String = "SelectCountersDialog"

        /** Asks to open the screen with the selected counters. */
        const val RESULT_SHOW: String = "showSelectedCounters"
        private const val STATE_SELECTED = "selected"
    }
}

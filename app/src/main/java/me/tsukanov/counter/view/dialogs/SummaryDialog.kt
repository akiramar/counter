package me.tsukanov.counter.view.dialogs

import android.app.Dialog
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CounterRecord
import org.joda.time.YearMonth

/** Asks for a counter's total in a year from before the app kept records. */
class SummaryDialog : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val view = layoutInflater.inflate(R.layout.dialog_summary, null)
        val names = CounterApplication.component!!.localStorage()!!.readAll(true).map { it!!.name }
        view.findViewById<Spinner>(R.id.summary_counter).adapter =
            ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, names)

        val dialog =
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.summary_title)
                .setView(view)
                .setPositiveButton(R.string.dialog_button_save, null)
                .setNegativeButton(R.string.dialog_button_cancel, null)
                .create()
        dialog.setOnShowListener {
            // Set here so that the dialog stays open if something needs fixing
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (save(view)) {
                    parentFragmentManager.setFragmentResult(RESULT_SAVED, Bundle.EMPTY)
                    dismiss()
                }
            }
        }
        return dialog
    }

    private fun save(view: View): Boolean {
        val now = YearMonth.now()
        val year = number(view, R.id.summary_year_layout, R.id.summary_year, FIRST_YEAR..now.year) ?: return false
        val lastMonth = if (year == now.year) now.monthOfYear else 12
        val month = number(view, R.id.summary_month_layout, R.id.summary_month, 1..lastMonth) ?: return false
        val total = number(view, R.id.summary_total_layout, R.id.summary_total, 0..MAX_TOTAL) ?: return false
        val name = view.findViewById<Spinner>(R.id.summary_counter).selectedItem as String

        CounterApplication.component!!.localStorage()!!.writeSummary(
            CounterRecord.Summary(name, total, YearMonth(year, month), YearMonth(year, lastMonth)),
        )
        return true
    }

    private fun number(view: View, layoutId: Int, inputId: Int, range: IntRange): Int? {
        val value = view.findViewById<EditText>(inputId).text.toString().toIntOrNull()?.takeIf { it in range }
        view.findViewById<TextInputLayout>(layoutId).error =
            if (value == null) getString(R.string.summary_range, range.first, range.last) else null
        return value
    }

    companion object {
        const val TAG: String = "SummaryDialog"
        const val RESULT_SAVED: String = "summarySaved"
        private const val FIRST_YEAR = 1970
        private const val MAX_TOTAL = 9_999_999
    }
}

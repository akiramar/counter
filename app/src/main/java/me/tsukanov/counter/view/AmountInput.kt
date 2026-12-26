package me.tsukanov.counter.view

import android.view.View
import android.widget.EditText
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import me.tsukanov.counter.R

/**
 * The amount to add, with buttons that change it by [step]. After [onAdd] it returns to the step, so that a forgotten
 * amount can't be added again.
 */
class AmountInput(
    view: View,
    private val step: Int,
    private val canAdd: (Int) -> Boolean,
    private val onAdd: (Int) -> Unit,
) {
    private val input: EditText = view.findViewById(R.id.amountInput)
    private val addButton: View = view.findViewById(R.id.addButton)

    private val amount: Int? get() = input.text.toString().toIntOrNull()

    init {
        set(step)
        input.doAfterTextChanged { update() }
        view.findViewById<View>(R.id.decreaseAmountButton).setOnClickListener { change(-step) }
        view.findViewById<View>(R.id.increaseAmountButton).setOnClickListener { change(step) }
        addButton.setOnClickListener {
            val added = amount ?: return@setOnClickListener
            set(step)
            input.clearFocus()
            ViewCompat.getWindowInsetsController(it)?.hide(WindowInsetsCompat.Type.ime())
            onAdd(added)
        }
    }

    /** Lets the user add only an amount that the counter can take. */
    fun update() {
        val amount = amount ?: 0
        addButton.isEnabled = amount != 0 && canAdd(amount)
    }

    private fun set(amount: Int) {
        input.setText(amount.toString())
        input.setSelection(input.length())
    }

    private fun change(delta: Int) {
        val changed = (amount ?: 0).toLong() + delta
        set(changed.coerceIn(-MAX_AMOUNT, MAX_AMOUNT).toInt())
    }

    private companion object {
        const val MAX_AMOUNT = 999_999_999L
    }
}

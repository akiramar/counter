package me.tsukanov.counter.view

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.view.View
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CounterColor

/** The choice of a color for a counter, or of none. */
class ColorInput(
    view: View,
    color: CounterColor?,
    savedState: Bundle?,
) {
    private val label: TextView = view.findViewById(R.id.edit_color_label)
    private val buttons = mutableMapOf<CounterColor?, ImageButton>()

    var color: CounterColor? =
        if (savedState == null) color else CounterColor.of(savedState.getString(STATE_COLOR))
        private set

    init {
        val list = view.findViewById<GridLayout>(R.id.edit_colors)
        val size = (BUTTON_SIZE * view.resources.displayMetrics.density).toInt()
        for (choice in listOf(null) + CounterColor.entries) {
            val button = ImageButton(view.context)
            button.background = null
            button.contentDescription = name(choice)
            button.setOnClickListener {
                this.color = choice
                show()
            }
            list.addView(
                button,
                GridLayout.LayoutParams().apply {
                    width = size
                    height = size
                },
            )
            buttons[choice] = button
        }
        show()
    }

    fun saveState(state: Bundle) {
        state.putString(STATE_COLOR, color?.name)
    }

    private fun name(choice: CounterColor?): String =
        label.context.getString(choice?.shades?.label ?: R.string.color_none)

    private fun show() {
        label.text = label.context.getString(R.string.counter_color, name(color))
        for ((choice, button) in buttons) {
            button.isSelected = choice == color
            button.setImageDrawable(circle(choice))
        }
    }

    private fun circle(choice: CounterColor?): Drawable {
        val density = label.resources.displayMetrics.density
        val text = MaterialColors.getColor(label, com.google.android.material.R.attr.colorOnSurface)
        val outline = MaterialColors.getColor(label, com.google.android.material.R.attr.colorOutline)
        val size = (CIRCLE_SIZE * density).toInt()
        val isChosen = choice == color
        val circle =
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setSize(size, size)
                setColor(choice?.shades?.accent(label.context) ?: Color.TRANSPARENT)
                if (isChosen) {
                    setStroke((3 * density).toInt(), text)
                } else if (choice == null) {
                    setStroke((1.5f * density).toInt(), outline)
                }
            }
        if (!isChosen) {
            return circle
        }
        val check = ContextCompat.getDrawable(label.context, R.drawable.ic_check)!!.mutate()
        check.setTint(
            if (choice == null) {
                text
            } else {
                MaterialColors.getColor(label, com.google.android.material.R.attr.colorSurface)
            },
        )
        val inset = (CHECK_INSET * density).toInt()
        return LayerDrawable(arrayOf(circle, check)).apply { setLayerInset(1, inset, inset, inset, inset) }
    }

    private companion object {
        const val STATE_COLOR = "color"
        const val BUTTON_SIZE = 48
        const val CIRCLE_SIZE = 36
        const val CHECK_INSET = 7
    }
}

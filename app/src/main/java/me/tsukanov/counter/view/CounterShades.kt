package me.tsukanov.counter.view

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CounterColor

/**
 * How a [CounterColor] looks. [fill] is behind white text, [accent] is for text and lines, and [card] is behind a whole
 * counter.
 */
class CounterShades(
    @param:StringRes val label: Int,
    @param:ColorRes private val fill: Int,
    @param:ColorRes private val accent: Int,
    @param:ColorRes private val card: Int,
    @param:DrawableRes val widgetBackground: Int,
    @param:DrawableRes val widgetButton: Int,
) {
    @ColorInt
    fun accent(context: Context): Int = ContextCompat.getColor(context, accent)

    @ColorInt
    fun card(context: Context): Int = ContextCompat.getColor(context, card)

    /** For the rest of a progress bar on a [card]. It is opaque, because parts of the bar overlap. */
    @ColorInt
    fun track(context: Context): Int =
        ColorUtils.compositeColors(ColorUtils.setAlphaComponent(accent(context), TRACK), card(context))

    fun tintFilled(button: MaterialButton) {
        button.backgroundTintList = states(button, ContextCompat.getColor(button.context, fill), DISABLED_FILL)
        button.setTextColor(states(button, Color.WHITE, DISABLED_TEXT))
    }

    fun tintOutlined(button: MaterialButton) {
        val color = accent(button.context)
        button.setTextColor(states(button, color, DISABLED_TEXT))
        button.strokeColor = states(button, color, DISABLED_FILL)
        button.rippleColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(color, RIPPLE))
    }

    /** The same look when disabled as for buttons without a color. */
    private fun states(
        view: View,
        @ColorInt color: Int,
        disabledAlpha: Int,
    ): ColorStateList {
        val onSurface = MaterialColors.getColor(view, com.google.android.material.R.attr.colorOnSurface)
        return ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(ColorUtils.setAlphaComponent(onSurface, disabledAlpha), color),
        )
    }

    private companion object {
        const val DISABLED_FILL = 31
        const val DISABLED_TEXT = 97
        const val RIPPLE = 41
        const val TRACK = 71
    }
}

val CounterColor.shades: CounterShades get() = SHADES.getValue(this)

private val SHADES =
    mapOf(
        CounterColor.BLUE to
            CounterShades(
                R.string.color_blue,
                R.color.counter_blue,
                R.color.counter_blue_accent,
                R.color.counter_blue_card,
                R.drawable.widget_background_blue,
                R.drawable.widget_button_blue,
            ),
        CounterColor.TEAL to
            CounterShades(
                R.string.color_teal,
                R.color.counter_teal,
                R.color.counter_teal_accent,
                R.color.counter_teal_card,
                R.drawable.widget_background_teal,
                R.drawable.widget_button_teal,
            ),
        CounterColor.GREEN to
            CounterShades(
                R.string.color_green,
                R.color.counter_green,
                R.color.counter_green_accent,
                R.color.counter_green_card,
                R.drawable.widget_background_green,
                R.drawable.widget_button_green,
            ),
        CounterColor.PURPLE to
            CounterShades(
                R.string.color_purple,
                R.color.counter_purple,
                R.color.counter_purple_accent,
                R.color.counter_purple_card,
                R.drawable.widget_background_purple,
                R.drawable.widget_button_purple,
            ),
        CounterColor.PINK to
            CounterShades(
                R.string.color_pink,
                R.color.counter_pink,
                R.color.counter_pink_accent,
                R.color.counter_pink_card,
                R.drawable.widget_background_pink,
                R.drawable.widget_button_pink,
            ),
        CounterColor.TERRACOTTA to
            CounterShades(
                R.string.color_terracotta,
                R.color.counter_terracotta,
                R.color.counter_terracotta_accent,
                R.color.counter_terracotta_card,
                R.drawable.widget_background_terracotta,
                R.drawable.widget_button_terracotta,
            ),
        CounterColor.BROWN to
            CounterShades(
                R.string.color_brown,
                R.color.counter_brown,
                R.color.counter_brown_accent,
                R.color.counter_brown_card,
                R.drawable.widget_background_brown,
                R.drawable.widget_button_brown,
            ),
        CounterColor.GRAY to
            CounterShades(
                R.string.color_gray,
                R.color.counter_gray,
                R.color.counter_gray_accent,
                R.color.counter_gray_card,
                R.drawable.widget_background_gray,
                R.drawable.widget_button_gray,
            ),
    )

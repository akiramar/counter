package me.tsukanov.counter.view

import android.graphics.Color
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils

private const val OPAQUE = 255
private const val DARK_TEXT = 0xFF101416.toInt()

/** [color] over [background], see-through except for [strength] from 0 to 1. */
@ColorInt
fun mixColors(
    @ColorInt background: Int,
    @ColorInt color: Int,
    strength: Float,
): Int = // Blending can round the opacity down, and there is no contrast to a color that isn't opaque
    ColorUtils.setAlphaComponent(ColorUtils.blendARGB(background, color, strength), OPAQUE)

/** White or dark, whichever is easier to read. */
@ColorInt
fun readableTextOn(
    @ColorInt background: Int,
): Int = listOf(Color.WHITE, DARK_TEXT).maxByOrNull { ColorUtils.calculateContrast(it, background) }!!

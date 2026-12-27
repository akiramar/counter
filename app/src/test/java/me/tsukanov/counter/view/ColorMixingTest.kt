package me.tsukanov.counter.view

import android.graphics.Color
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ColorMixingTest {
    private val purple = 0xFF5B4A8A.toInt()
    private val surface = 0xFFFAF8FF.toInt()

    @Test
    fun textIsReadableOnEveryMix() {
        for (step in 0..1000) {
            val mix = mixColors(surface, purple, step / 1000f)
            assertEquals(255, Color.alpha(mix))
            assertTrue(ColorUtils.calculateContrast(readableTextOn(mix), mix) >= 4.1)
        }
    }

    @Test
    fun endsAreTheGivenColors() {
        assertEquals(surface, mixColors(surface, purple, 0f))
        assertEquals(purple, mixColors(surface, purple, 1f))
    }
}

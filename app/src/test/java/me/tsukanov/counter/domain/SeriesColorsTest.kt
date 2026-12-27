package me.tsukanov.counter.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SeriesColorsTest {
    private val series = listOf(0x0000FF, 0xFF0000, 0x00FF00)

    @Test
    fun withoutOwnColorsTheOrderStays() {
        assertEquals(series, SeriesColors.of(listOf(null, null, null), series))
    }

    @Test
    fun ownColorsStayAndOthersAreUnlikeThem() {
        // Blue is the first of the series, but too much like the color of the second counter
        assertEquals(listOf(0xFF0000, 0x0000EE), SeriesColors.of(listOf(null, 0x0000EE), series))
    }

    @Test
    fun noTwoAreTheSame() {
        val colors = SeriesColors.of(listOf(0x0000FF, 0x0000FF, null), series)
        assertEquals(0x0000FF, colors[0])
        assertEquals(3, colors.toSet().size)
    }
}

package me.tsukanov.counter.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WholeRatioTest {
    private fun of(ratio: Double) = WholeRatio.of(ratio).toString()

    @Test
    fun simpleFractionsAreExact() {
        assertEquals("1:2", of(0.5))
        assertEquals("1:3", of(1.0 / 3))
        assertEquals("3:4", of(0.75))
        assertEquals("1:1", of(1.0))
        assertEquals("2:1", of(2.0))
        assertEquals("3:2", of(1.5))
    }

    @Test
    fun otherRatiosAreRoundedToSmallNumbers() {
        assertEquals("3:5", of(183.0 / 304))
        assertEquals("9:1", of(9.15))
        assertEquals("1:9", of(1 / 9.15))
        assertEquals("1:1", of(0.97))
        assertEquals("250:1", of(250.2))
    }

    @Test
    fun zeroAndNegativeRatios() {
        assertEquals("0:1", of(0.0))
        assertNull(WholeRatio.of(-0.5))
    }

    @Test
    fun everyRatioIsCloseWithSmallNumbers() {
        for (i in 1..2000) {
            val ratio = i / 100.0
            val whole = WholeRatio.of(ratio)!!
            val error = whole.first.toDouble() / whole.second / ratio
            assertTrue("$ratio as $whole", abs(error - 1) < 0.0527)
            assertTrue("$ratio as $whole", minOf(whole.first, whole.second) <= 10)
        }
    }
}

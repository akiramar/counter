package me.tsukanov.counter.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WholeRatioTest {
    private fun of(vararg totals: Long?) = WholeRatio.of(totals.toList())?.toString()

    @Test
    fun simpleFractionsAreExact() {
        assertEquals("1:2", of(45, 90))
        assertEquals("1:3", of(5, 15))
        assertEquals("3:4", of(75, 100))
        assertEquals("1:1", of(7, 7))
        assertEquals("3:2", of(30, 20))
        assertEquals("1:2:3:4", of(10, 20, 30, 40))
    }

    @Test
    fun otherRatiosAreRoundedToSmallNumbers() {
        assertEquals("3:5", of(183, 304))
        assertEquals("9:1", of(787, 86))
        assertEquals("1:9", of(86, 787))
        assertEquals("1:1", of(97, 100))
        assertEquals("250:1", of(2502, 10))
        assertEquals("6:7:4", of(61, 71, 40))
        assertEquals("9:15:2", of(183, 304, 40))
    }

    @Test
    fun missingCountersKeepTheirPlace() {
        assertEquals("3:7:–", of(29, 68, null))
        assertEquals("–:1:2", of(null, 4, 8))
        assertNull(of(5, null, null))
    }

    @Test
    fun zeroAndNegativeTotals() {
        assertEquals("0:1", of(0, 5))
        assertEquals("3:0:5", of(3, 0, 5))
        assertNull(of(0, 0, 0))
        assertNull(of(-1, 2, 3))
    }

    @Test
    fun everyPartIsCloseWithSmallNumbers() {
        for (a in 1L..40) {
            for (b in 1L..40) {
                for (c in 1L..40 step 3) {
                    val totals = listOf(a, b, c)
                    val parts = WholeRatio.of(totals)!!.parts.map { it!! }
                    val smallest = totals.min().toDouble()
                    val scale = parts.min()
                    assertTrue("$totals as $parts", scale <= 10)
                    for ((total, part) in totals.zip(parts)) {
                        assertTrue("$totals as $parts", abs(part / (total * scale / smallest) - 1) <= 0.0501)
                    }
                }
            }
        }
    }
}

package me.tsukanov.counter.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class CounterGroupTest {
    private val pair = CounterGroup(1, "G", listOf("In", "Out"), showSum = true, showRatio = false)

    @Test
    fun countersAreMultipliedBeforeTheyAreAddedUp() {
        val totals = mapOf("In" to 40L, "Out" to 28L, "Other" to 5L)
        assertEquals(BigDecimal(68), pair.sumOf(totals))

        val room = pair.copy(factors = mapOf("Out" to BigDecimal(-1)))
        assertEquals(BigDecimal(12), room.sumOf(totals))
        assertEquals(BigDecimal(-3), room.sumOf(mapOf("Out" to 3L)))

        val budget = pair.copy(
            factors = mapOf("In" to BigDecimal("-1.5"), "Out" to BigDecimal("-0.1")),
            sumStart = BigDecimal(100),
        )
        assertEquals(BigDecimal("-62.8"), budget.sumOf(totals))
        assertEquals(BigDecimal("37.2"), budget.balanceOf(totals))
        assertEquals(BigDecimal(100), budget.balanceOf(emptyMap()))
        // Not 0.30000000000000004
        assertEquals(BigDecimal("0.3"), pair.copy(factors = mapOf("In" to BigDecimal("0.1"))).sumOf(mapOf("In" to 3L)))
    }

    @Test
    fun aSingleCounterHasASumOnlyIfItDiffers() {
        val single = pair.copy(counterNames = listOf("In"))
        assertTrue(pair.hasSum)
        assertFalse(pair.copy(showSum = false).hasSum)
        assertFalse(single.hasSum)
        assertTrue(single.copy(factors = mapOf("In" to BigDecimal("0.25"))).hasSum)
        assertTrue(single.copy(sumStart = BigDecimal.ONE).hasSum)
    }

    @Test
    fun numbersCanHaveAPointOrAComma() {
        assertEquals(BigDecimal("-1.5"), CounterGroup.parseNumber("-1,50"))
        assertEquals(BigDecimal("0.25"), CounterGroup.parseNumber(" .25 "))
        assertEquals(BigDecimal(100), CounterGroup.parseNumber("100"))
        assertEquals(BigDecimal.ZERO, CounterGroup.parseNumber("0.00"))
        listOf("", "-", "1,000.5", "1.23456", "99999999999", "abc").forEach {
            assertNull(it, CounterGroup.parseNumber(it))
        }
    }
}

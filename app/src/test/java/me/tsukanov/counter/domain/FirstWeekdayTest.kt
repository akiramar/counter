package me.tsukanov.counter.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class FirstWeekdayTest {
    @Test
    fun readsStoredNames() {
        FirstWeekday.entries.forEach { assertEquals(it, FirstWeekday.of(it.name)) }
    }

    @Test
    fun followsTheDeviceWithoutAValidChoice() {
        assertEquals(FirstWeekday.SYSTEM, FirstWeekday.of(null))
        assertEquals(FirstWeekday.SYSTEM, FirstWeekday.of("x"))
    }
}

package me.tsukanov.counter.repository

import android.app.Application
import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.infrastructure.Actions
import me.tsukanov.counter.infrastructure.BroadcastHelper
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import org.joda.time.DateTime
import org.joda.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SqliteCounterStorageTest {
    private val broadcastHelper = Mockito.mock(BroadcastHelper::class.java)
    private val storage = newStorage()

    private fun newStorage() = SqliteCounterStorage(RuntimeEnvironment.getApplication(), broadcastHelper, "Default")

    private fun summary(value: Int, year: Int = 2024) =
        CounterRecord.Summary("P", value, YearMonth(year, 1), YearMonth(year, 12))

    @Test
    fun defaultCounterIsOnlyAddedWhenAsked() {
        assertTrue(storage.readAll(false).isEmpty())
        assertEquals(listOf("Default"), storage.readAll(true).map { it.name })
        assertEquals(1, storage.readAll(false).size)
    }

    @Test
    fun everyClickIsARecordAndTheValueIsTheirSum() {
        storage.write(IntegerCounter("P"))
        assertNull(storage.read("P").lastUpdatedDate)

        storage.click("P", 1)
        storage.click("P", 1)
        val counter = storage.click("P", -1)

        assertEquals(1, counter.value)
        assertTrue(counter.lastUpdatedDate!!.isAfter(DateTime().minusMinutes(1)))
        assertEquals(listOf(1, 1, -1), storage.readRecords().map { (it as CounterRecord.Click).value })
        assertEquals(1, newStorage().read("P").value)
        Mockito.verify(broadcastHelper, Mockito.times(4)).sendBroadcast(Actions.COUNTER_SET_CHANGE)
    }

    @Test
    fun clickOnAMissingCounterFails() {
        assertThrows(MissingCounterException::class.java) { storage.click("P", 1) }
    }

    @Test
    fun clickPastTheLimitIsNotRecorded() {
        storage.write(IntegerCounter("P", IntegerCounter.MAX_VALUE))

        assertEquals(IntegerCounter.MAX_VALUE, storage.click("P", 1).value)
        assertEquals(1, storage.readRecords().size)
    }

    @Test
    fun resetKeepsHistoryAndAddsACorrection() {
        storage.write(IntegerCounter("P"))
        repeat(3) { storage.click("P", 1) }

        storage.write(storage.read("P").apply { reset() })

        assertEquals(0, storage.read("P").value)
        assertEquals(4, storage.readRecords().size)
        assertEquals(-3, storage.readRecords().filterIsInstance<CounterRecord.Correction>().single().value)
    }

    @Test
    fun writingAnUnchangedValueRecordsNothing() {
        storage.write(IntegerCounter("P", 5))
        storage.write(IntegerCounter("P", 5, DateTime()))

        assertEquals(1, storage.readRecords().size)
    }

    @Test
    fun importedCounterCountsInTheYearOfItsLastUpdate() {
        storage.write(IntegerCounter("P", 5, DateTime(2024, 5, 1, 12, 0)))

        assertEquals(2024, storage.readRecords().single().year)
    }

    @Test
    fun renameKeepsHistoryAndRefusesATakenName() {
        storage.write(IntegerCounter("P"))
        storage.write(IntegerCounter("R", 7))
        storage.click("P", 1)

        assertFalse(storage.rename("P", "R"))
        assertTrue(storage.rename("P", "Q"))

        assertEquals(listOf("Q" to 1, "R" to 7), storage.readAll(false).map { it.name to it.value })
    }

    @Test
    fun summaryAddsToTheValueAndReplacesThePreviousOneForItsYear() {
        storage.write(IntegerCounter("P"))
        storage.click("P", 1)
        storage.writeSummary(summary(100))
        storage.writeSummary(summary(10, year = 2023))
        storage.writeSummary(summary(200))

        assertEquals(211, storage.read("P").value)
        assertEquals(listOf(2023, 2024), storage.readRecords().take(2).map { it.year })

        storage.writeSummary(summary(0))
        assertEquals(11, storage.read("P").value)
    }

    @Test
    fun deletingACounterDeletesItsRecords() {
        storage.write(IntegerCounter("P", 1))
        storage.write(IntegerCounter("R", 2))

        storage.delete("P")
        assertEquals(listOf("R"), storage.readRecords().map { it.counterName })

        storage.wipe()
        assertTrue(storage.readAll(false).isEmpty())
        assertTrue(storage.readRecords().isEmpty())
    }
}

package me.tsukanov.counter.repository

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import me.tsukanov.counter.domain.CountPeriod
import me.tsukanov.counter.domain.CounterColor
import me.tsukanov.counter.domain.CounterDetails
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.Goal
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.infrastructure.Actions
import me.tsukanov.counter.infrastructure.BroadcastHelper
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import org.joda.time.DateTime
import org.joda.time.LocalDate
import org.joda.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.math.BigDecimal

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
    fun recordsCanBeReadForSomeCountersOrAlone() {
        listOf("P", "R", "S").forEach { storage.write(IntegerCounter(it)) }
        storage.click("P", 1)
        storage.click("R", 2)
        storage.click("S", 3)
        storage.click("P", 4)

        assertEquals(listOf(1, 3, 4), storage.readRecords(listOf("S", "P")).map { it.value })
        assertTrue(storage.readRecords(emptyList()).isEmpty())
        val last = storage.readRecords().last()
        assertEquals(last, storage.readRecord(last.id!!))
        storage.deleteRecord(last.id!!)
        assertNull(storage.readRecord(last.id!!))
    }

    @Test
    fun earlierClickKeepsItsTimeAndPlaceInHistory() {
        val now = DateTime()
        val earlier = DateTime.parse("2025-12-31T23:59:00+01:00")
        storage.write(IntegerCounter("P"))
        storage.click("P", 1, now)

        val counter = storage.click("P", 1, earlier)

        assertEquals(2, counter.value)
        assertEquals(now.millis, counter.lastUpdatedDate!!.millis)
        assertEquals(
            listOf(earlier.millis, now.millis),
            storage.readRecords().map { (it as CounterRecord.Click).at.millis },
        )
    }

    @Test
    fun clicksWithinAMonthAreOrderedByTimeAcrossOffsets() {
        storage.write(IntegerCounter("P"))
        val times = listOf("2025-05-02T10:00:00+02:00", "2025-05-02T09:30:00+01:00", "2025-05-01T10:00:00+02:00")
        times.forEach { storage.click("P", 1, DateTime.parse(it)) }

        val millis = storage.readRecords().map { (it as CounterRecord.Click).at.millis }
        assertEquals(millis.sorted(), millis)
    }

    @Test
    fun clickOnAMissingCounterFails() {
        assertThrows(MissingCounterException::class.java) { storage.click("P", 1) }
    }

    @Test
    fun clickCanAddAnyAmountAsOneRecord() {
        storage.write(IntegerCounter("P"))

        assertEquals(5, storage.click("P", 5).value)
        assertEquals(2, storage.click("P", -3).value)
        assertEquals(listOf(5, -3), storage.readRecords().map { (it as CounterRecord.Click).value })
        assertThrows(IllegalArgumentException::class.java) { storage.click("P", 0) }
    }

    @Test
    fun clickPastTheLimitIsNotRecorded() {
        storage.write(IntegerCounter("P", IntegerCounter.MAX_VALUE))

        assertEquals(IntegerCounter.MAX_VALUE, storage.click("P", 1).value)
        assertEquals(IntegerCounter.MAX_VALUE, storage.click("P", Int.MAX_VALUE).value)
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

    @Test
    fun groupsFollowTheirCounters() {
        listOf("P", "R", "S").forEach { storage.write(IntegerCounter(it, 1)) }
        storage.writeGroup(CounterGroup(null, "Pair", listOf("R", "P"), showSum = true, showRatio = false))

        val saved = storage.readGroups().single()
        val created = saved.created
        assertNotNull(created)
        assertEquals(CounterGroup(saved.id, "Pair", listOf("P", "R"), true, false, "", created), saved)

        storage.writeGroup(
            saved.copy(name = "Other", counterNames = listOf("R", "S"), showRatio = true, note = " Why \n"),
        )
        storage.rename("R", "Q")
        storage.delete("S")
        assertEquals(
            CounterGroup(saved.id, "Other", listOf("Q"), true, true, "Why", created),
            storage.readGroups().single(),
        )

        storage.deleteGroup(saved.id!!)
        assertTrue(storage.readGroups().isEmpty())
        assertEquals(listOf("P", "Q"), storage.readAll(false).map { it.name })
    }

    @Test
    fun groupsKeepTheirFactors() {
        listOf("In", "Out").forEach { storage.write(IntegerCounter(it)) }
        storage.writeGroup(
            CounterGroup(
                null,
                "Room",
                listOf("In", "Out"),
                showSum = true,
                showRatio = false,
                factors = mapOf("In" to BigDecimal("1.0"), "Out" to BigDecimal("-0.25")),
                sumName = " In the room ",
                sumStart = BigDecimal("100"),
            ),
        )
        storage.rename("Out", "Left")

        val group = newStorage().readGroups().single()
        assertEquals(mapOf("Left" to BigDecimal("-0.25")), group.factors)
        assertEquals("In the room", group.sumName)
        assertEquals(BigDecimal(100), group.sumStart)

        storage.writeGroup(group.copy(factors = emptyMap(), sumName = "", sumStart = BigDecimal.ZERO))
        assertTrue(storage.readGroups().single().isPlainSum)
    }

    @Test
    fun upgradeFromTheFirstVersionKeepsRecords() {
        val file = RuntimeEnvironment.getApplication().getDatabasePath("records.db")
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE counters (id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE)")
            db.execSQL(
                "CREATE TABLE records (id INTEGER PRIMARY KEY AUTOINCREMENT, counter_id INTEGER NOT NULL " +
                    "REFERENCES counters (id) ON DELETE CASCADE, kind TEXT NOT NULL, value INTEGER NOT NULL, " +
                    "at TEXT, period_from TEXT, period_to TEXT)",
            )
            db.execSQL("INSERT INTO counters VALUES (1, 'P')")
            db.execSQL("INSERT INTO records VALUES (1, 1, 'summary', 29, NULL, '2023-06', '2023-12')")
            db.execSQL(
                "INSERT INTO records VALUES (2, 1, 'click', 1, '2026-12-26T15:42:37.445+01:00', NULL, NULL), " +
                    "(3, 1, 'click', 1, '2026-12-25T15:42:00.000+01:00', NULL, NULL)",
            )
            db.version = 1
        }

        storage.writeGroup(CounterGroup(null, "G", listOf("P"), showSum = true, showRatio = true))

        assertEquals(31, storage.read("P").value)
        val (summary, picked, live) = storage.readRecords()
        assertNull(summary.added)
        assertNull(picked.added)
        assertEquals((live as CounterRecord.Click).at, live.added)
        assertEquals(CounterDetails("", null), storage.readDetails("P"))
        assertEquals(listOf("P"), storage.readGroups().single().counterNames)
    }

    @Test
    fun recordsKeepTheirNotes() {
        storage.write(IntegerCounter("P"))
        storage.click("P", 14, note = " Row 5 ")
        storage.click("P", 3)
        val total = CounterRecord.Summary("P", 70, YearMonth(2023, 6), YearMonth(2023, 12), note = "Estimate")
        storage.writeSummary(total)
        storage.writeSummary(total.copy(value = 71, note = ""))
        assertEquals(listOf("Estimate", "Row 5", ""), storage.readRecords().map { it.note })

        val (summary, row, other) = storage.readRecords()
        storage.updateRecord((row as CounterRecord.Click).copy(note = ""))
        storage.updateRecord((other as CounterRecord.Click).copy(note = "Row 6"))
        storage.updateRecord((summary as CounterRecord.Summary).copy(note = "Exact"))
        assertEquals(listOf("Exact", "", "Row 6"), storage.readRecords().map { it.note })
        assertEquals(88, storage.read("P").value)
    }

    @Test
    fun countersKeepTheirNoteStepAndTimeOfCreation() {
        storage.write(IntegerCounter("P", 1))
        val created = storage.readDetails("P").created
        assertNotNull(created)
        assertEquals("", storage.readDetails("P").note)

        assertEquals(1, storage.readDetails("P").step)
        storage.writeDetails("P", " Two\nlines ", 20, null, null)
        storage.write(IntegerCounter("P", 5))
        storage.rename("P", "Q")
        assertEquals(CounterDetails("Two\nlines", created, 20), storage.readDetails("Q"))

        storage.writeDetails("Q", " ", 0, null, null)
        assertEquals(CounterDetails("", created, 1), storage.readDetails("Q"))
        assertThrows(MissingCounterException::class.java) { storage.readDetails("P") }
    }

    @Test
    fun countersKeepTheirColor() {
        storage.write(IntegerCounter("P"))
        storage.write(IntegerCounter("Q"))
        assertEquals(emptyMap<String, CounterColor>(), storage.readColors())
        for (color in CounterColor.entries) {
            storage.writeDetails("P", "", 1, null, color)
            assertEquals(color, newStorage().readDetails("P").color)
        }
        storage.rename("P", "R")
        assertEquals(mapOf("R" to CounterColor.GRAY), storage.readColors())

        storage.writeDetails("R", "", 1, null, null)
        assertNull(storage.readDetails("R").color)
        assertEquals(emptyMap<String, CounterColor>(), storage.readColors())
        assertNull(CounterColor.of("SOMETHING_NEWER"))
    }

    @Test
    fun recordsKnowWhenTheyWereReallyAdded() {
        val start = DateTime()
        storage.write(IntegerCounter("P", 5, DateTime(2024, 5, 1, 12, 0)))
        storage.click("P", 1, DateTime(2025, 5, 1, 12, 0))
        storage.writeSummary(summary(10, year = 2023))

        val records = storage.readRecords()
        assertEquals(3, records.size)
        records.forEach { assertFalse(it.added!!.isBefore(start)) }
    }

    @Test
    fun recordsCanBeCorrected() {
        storage.write(IntegerCounter("P"))
        storage.write(IntegerCounter("R"))
        storage.click("P", 1)
        storage.writeSummary(summary(10))
        val (total, click) = storage.readRecords()
        val time = DateTime.parse("2025-03-04T05:06:07+01:00")

        storage.updateRecord((click as CounterRecord.Click).copy(counterName = "R", value = -1, at = time))
        storage.updateRecord((total as CounterRecord.Summary).copy(value = 20, from = YearMonth(2024, 6)))

        val (changedTotal, changedClick) = storage.readRecords()
        assertEquals(total.copy(value = 20, from = YearMonth(2024, 6)), changedTotal)
        assertEquals("R", changedClick.counterName)
        assertEquals(time.millis, (changedClick as CounterRecord.Click).at.millis)
        assertEquals(click.added, changedClick.added)
        assertEquals(listOf(20, -1), storage.readAll(false).map { it.value })
    }

    @Test
    fun deletingARecordOnlyRemovesItsValue() {
        storage.write(IntegerCounter("P"))
        repeat(3) { storage.click("P", 1) }

        storage.deleteRecord(storage.readRecords()[1].id!!)

        assertEquals(2, storage.read("P").value)
        assertEquals(2, storage.readRecords().size)
    }

    @Test
    fun addsUpRecordsFromThePeriodOfADay() {
        storage.write(IntegerCounter("P"))
        storage.write(IntegerCounter("Other"))
        val day = LocalDate(2026, 12, 26)
        // Late in the evening locally, which is already the next day in UTC
        storage.click("P", 1, DateTime.parse("2026-12-26T23:30:00.000-05:00"))
        storage.click("P", 1, DateTime.parse("2026-12-26T00:10:00.000+01:00"))
        storage.click("P", -1, DateTime.parse("2026-12-01T10:00:00.000+01:00"))
        storage.click("P", 1, DateTime.parse("2026-01-01T10:00:00.000+01:00"))
        storage.click("P", 1, DateTime.parse("2025-12-26T10:00:00.000+01:00"))
        storage.click("Other", 1, DateTime.parse("2026-12-26T10:00:00.000+01:00"))
        storage.writeSummary(summary(100))
        storage.writeSummary(CounterRecord.Summary("P", 10, YearMonth(2026, 3), YearMonth(2026, 12)))

        assertEquals(113, storage.sum("P", CountPeriod.TOTAL, day))
        assertEquals(storage.read("P").value, storage.sum("P", CountPeriod.TOTAL, day))
        assertEquals(12, storage.sum("P", CountPeriod.YEAR, day))
        assertEquals(1, storage.sum("P", CountPeriod.MONTH, day))
        assertEquals(2, storage.sum("P", CountPeriod.DAY, day))
        assertEquals(0, storage.sum("P", CountPeriod.DAY, day.plusDays(1)))
        assertEquals(100, storage.sum("P", CountPeriod.YEAR, LocalDate(2024, 5, 1)))
    }

    @Test
    @Config(qualifiers = "hr")
    fun listsAreInTheAlphabetOfTheLanguage() {
        val names = listOf("1", "2", "19", "auto", "Cesta", "Čaj", "Ćup", "Dan", "test", "Tes 123", "Žaba", "Zima")
        names.shuffled().forEach { storage.write(IntegerCounter(it)) }
        names.shuffled().forEach { storage.writeGroup(CounterGroup(null, it, listOf("Žaba", "19", "2"), true, false)) }

        val expected =
            listOf("1", "2", "19", "auto", "Cesta", "Čaj", "Ćup", "Dan", "Tes 123", "test", "Zima", "Žaba")
        assertEquals(expected, storage.readAll(false).map { it.name })
        assertEquals(expected, storage.readGroups().map { it.name })
        assertEquals(listOf("2", "19", "Žaba"), storage.readGroups().first().counterNames)
    }

    @Test
    fun countersKeepTheOrderSetByTheUser() {
        listOf("A", "B", "C").forEach { storage.write(IntegerCounter(it)) }
        storage.writeGroup(CounterGroup(null, "G", listOf("A", "C"), true, true))

        storage.writeOrder(listOf("C", "B", "A"))
        storage.rename("C", "X")
        storage.writeDetails("B", "note", 5, null, null)
        listOf("E", "D").forEach { storage.write(IntegerCounter(it)) }

        assertEquals(listOf("X", "B", "A", "D", "E"), newStorage().readAll(false).map { it.name })
        assertEquals(listOf("X", "A"), storage.readGroups().single().counterNames)

        storage.writeOrder(emptyList())
        assertEquals(listOf("A", "B", "D", "E", "X"), storage.readAll(false).map { it.name })
    }

    @Test
    fun groupsKeepTheOrderSetByTheUser() {
        listOf("G", "H", "G").forEach { storage.writeGroup(CounterGroup(null, it, emptyList(), true, false)) }
        val (first, second, h) = storage.readGroups()

        storage.writeGroupOrder(listOf(second.id!!, h.id!!, first.id!!))
        storage.writeGroup(h.copy(name = "Z"))
        storage.writeGroup(CounterGroup(null, "A", emptyList(), true, false))

        assertEquals(listOf(second.id, h.id, first.id), newStorage().readGroups().map { it.id }.take(3))
        assertEquals("A", storage.readGroups().last().name)
    }

    @Test
    fun countersKeepTheirGoal() {
        storage.write(IntegerCounter("P"))
        assertNull(storage.readDetails("P").goal)

        for (period in CountPeriod.entries) {
            storage.writeDetails("P", "", 1, Goal(8, period), null)
            assertEquals(Goal(8, period), newStorage().readDetails("P").goal)
        }

        storage.writeDetails("P", "", 1, null, null)
        assertNull(storage.readDetails("P").goal)
    }
}

package me.tsukanov.counter.repository

import android.app.Application
import android.content.Context
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.CountPeriod
import me.tsukanov.counter.domain.CounterColor
import me.tsukanov.counter.domain.CounterDetails
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.Goal
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.infrastructure.BroadcastHelper
import org.joda.time.DateTime
import org.joda.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BackupTest {
    private val app = RuntimeEnvironment.getApplication()
    private val storage = SqliteCounterStorage(app, Mockito.mock(BroadcastHelper::class.java), "Default")
    private val prefs = app.getSharedPreferences("test", Context.MODE_PRIVATE)

    @Before
    fun fill() {
        storage.write(IntegerCounter("P \"č\", 1"))
        storage.write(IntegerCounter("R", 5))
        storage.write(IntegerCounter("Empty"))
        storage.click("P \"č\", 1", 1, DateTime.parse("2026-03-01T10:00:00.000+01:00"))
        storage.click("R", -1, note = "Row \"5\"")
        storage.writeSummary(CounterRecord.Summary("R", 40, YearMonth(2023, 6), YearMonth(2023, 12)))
        storage.writeGroup(
            CounterGroup(null, "Both", listOf("P \"č\", 1", "R"), showSum = false, showRatio = true, note = "Why"),
        )
        storage.writeDetails("R", "Two\nlines \"č\"", 20, Goal(8, CountPeriod.DAY), CounterColor.PINK)
        storage.writeGroup(
            CounterGroup(
                null,
                "One",
                listOf("R"),
                showSum = true,
                showRatio = false,
                factors = mapOf("R" to BigDecimal("-1.5")),
                sumName = "Left",
                sumStart = BigDecimal(100),
            ),
        )
        storage.writeOrder(listOf("R", "P \"č\", 1"))
        storage.writeGroupOrder(storage.readGroups().map { it.id!! }.reversed())
        val edit = prefs.edit()
        SharedPrefKeys.entries.forEach { if (it.isText) edit.putString(it.key, "x") else edit.putBoolean(it.key, true) }
        edit.commit()
    }

    private fun everything() = listOf(
        storage.readAll(false).map { Triple(it.name, it.value, it.lastUpdatedDate) },
        storage.readRecords(),
        storage.readGroups(),
        storage.readAll(false).map { storage.readDetails(it.name) },
    )

    @Test
    fun restoresEverything() {
        val before = everything()
        val tables = storage.readTables()
        val settings = prefs.all
        val text = Backup.of(storage, prefs).toJson()

        storage.wipe()
        storage.write(IntegerCounter("Later", 3))
        prefs.edit().clear().putBoolean(SharedPrefKeys.SOUNDS_ON.key, false).commit()
        assertTrue(Backup.isBackup(text))
        val backup = Backup.read(text)
        storage.restoreTables(backup.tables)
        backup.restoreSettings(prefs)

        assertEquals(before, everything())
        assertEquals(tables, storage.readTables())
        assertEquals(settings, prefs.all)
        assertEquals(SharedPrefKeys.entries.size, settings.size)

        // What is added afterwards must not collide with restored rows
        storage.click("R", 1)
        assertEquals(45, storage.read("R").value)
    }

    @Test
    fun everyTableIsInTheBackupAndHasRowsInThisTest() {
        val rows = storage.readTables().rows

        assertEquals(setOf("counters", "records", "counter_groups", "group_members"), rows.keys)
        assertTrue(rows.values.none { it.isEmpty() })
    }

    @Test
    fun settingsMissingFromTheBackupReturnToDefaults() {
        prefs.edit().remove(SharedPrefKeys.THEME.key).commit()
        val backup = Backup.read(Backup.of(storage, prefs).toJson())
        prefs.edit().putString(SharedPrefKeys.THEME.key, "dark").commit()

        backup.restoreSettings(prefs)

        assertFalse(prefs.contains(SharedPrefKeys.THEME.key))
    }

    @Test
    fun aBackupThatCannotBeUsedChangesNothing() {
        val before = storage.readTables()
        val rows = before.rows

        fun changed(table: String, column: String, value: Any?) =
            before.copy(rows = rows + (table to rows.getValue(table).map { it + (column to value) }))
        val broken =
            listOf(
                before.copy(rows = rows - "counters"),
                changed("records", "kind", "other"),
                changed("records", "at", "yesterday"),
                changed("records", "counter_id", 999),
                changed("records", "value", null),
                changed("counters", "name", "Same"),
                changed("counters", "name", true),
            )

        for (tables in broken) {
            assertThrows(Exception::class.java) { storage.restoreTables(tables) }
            assertEquals(before, storage.readTables())
        }
        assertThrows(NewerBackupException::class.java) {
            storage.restoreTables(before.copy(schema = before.schema + 1))
        }
        assertEquals(before, storage.readTables())
    }

    @Test
    fun columnsAddedAfterTheBackupAreLeftEmpty() {
        val tables = storage.readTables()
        val old = tables.rows + ("records" to tables.rows.getValue("records").map { it - "added" })

        storage.restoreTables(StoredTables(2, old))

        assertTrue(storage.readRecords().all { it.added == null })
        assertEquals(tables.rows.getValue("records").size, storage.readRecords().size)
    }

    @Test
    fun backupsFromBeforeNotesAndStepsCanBeRestored() {
        val tables = storage.readTables()
        val old = tables.rows.mapValues { (_, rows) ->
            rows.map {
                it - "note" - "created" - "step" - "shown" -
                    "position" -
                    "goal" -
                    "goal_period" -
                    "color"
            }
        }

        storage.restoreTables(StoredTables(3, old))

        assertTrue(storage.readAll(false).all { storage.readDetails(it.name) == CounterDetails("", null) })
        assertTrue(storage.readGroups().all { it.note.isEmpty() && it.created == null })
        assertTrue(storage.readRecords().all { it.note.isEmpty() })
        assertEquals(old.getValue("records"), storage.readTables().rows.getValue("records").map { it - "note" })
    }

    @Test
    fun otherFilesAreNotBackups() {
        assertFalse(Backup.isBackup("\"Name\",\"Value\",\"Last Update\""))
        assertThrows(Exception::class.java) { Backup.read("{}") }
        assertThrows(Exception::class.java) { Backup.read(Backup.of(storage, prefs).toJson().dropLast(20)) }
        val wrongSetting = Backup.of(storage, prefs).copy(settings = mapOf(SharedPrefKeys.THEME.key to true))
        assertThrows(Exception::class.java) { Backup.read(wrongSetting.toJson()) }
    }
}

package me.tsukanov.counter.repository

import android.app.Application
import android.content.Context
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.infrastructure.BroadcastHelper
import org.joda.time.DateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AutoBackupTest {
    private class FakeFolder : BackupFolder {
        val files = linkedMapOf<String, String>()
        var isBroken = false

        override fun write(name: String, text: String): String {
            if (isBroken) throw IOException("No space")
            files["id:$name"] = text
            return "id:$name"
        }

        override fun delete(id: String) {
            files.remove(id) ?: throw IOException("Already gone")
        }
    }

    private val app = RuntimeEnvironment.getApplication()
    private val storage = SqliteCounterStorage(app, Mockito.mock(BroadcastHelper::class.java), "Default")
    private val prefs = app.getSharedPreferences("test", Context.MODE_PRIVATE)
    private val state = app.getSharedPreferences("state", Context.MODE_PRIVATE)
    private val folder = FakeFolder()
    private val day = DateTime(2026, 3, 1, 10, 0)

    @Before
    fun turnOn() {
        prefs.edit().putBoolean(SharedPrefKeys.AUTO_BACKUP.key, true).commit()
        storage.write(IntegerCounter("P"))
    }

    private fun run(now: DateTime, always: Boolean = false, target: BackupFolder? = folder) =
        AutoBackup(storage, prefs, state, target).run(now, always)

    @Test
    fun savesOnlyChangesAndOnlyOnceADay() {
        assertTrue(run(day))
        assertEquals(listOf("id:counter-auto-2026-03-01-100000.json"), folder.files.keys.toList())
        assertEquals(storage.readTables().toString(), Backup.read(folder.files.values.single()).tables.toString())

        storage.click("P", 1)
        run(day.plusHours(6))
        assertEquals(1, folder.files.size)

        run(day.plusDays(1))
        assertEquals(2, folder.files.size)

        // Opening another counter isn't a change
        prefs.edit().putString(SharedPrefKeys.ACTIVE_COUNTER.key, "P").commit()
        run(day.plusDays(2))
        assertEquals(2, folder.files.size)
        assertEquals(day.plusDays(1), AutoBackup.lastSaved(state))

        prefs.edit().putString(SharedPrefKeys.THEME.key, "dark").commit()
        run(day.plusDays(2))
        assertEquals(3, folder.files.size)

        run(day.plusDays(2).plusMinutes(1), always = true)
        assertEquals(4, folder.files.size)
    }

    @Test
    fun keepsTheLastOnesAndDeletesOnlyItsOwn() {
        folder.files["id:counter-auto-2020-01-01-000000.json"] = "from another phone"
        folder.files["id:counter-backup-2020.json"] = "by hand"
        repeat(13) {
            storage.click("P", 1)
            if (it == 5) folder.files.remove("id:counter-auto-2026-03-02-100000.json")
            assertTrue(run(day.plusDays(it)))
        }

        assertEquals(2 + AutoBackup.KEPT_FILES, folder.files.size)
        assertEquals("from another phone", folder.files.values.first())
        assertEquals("id:counter-auto-2026-03-04-100000.json", folder.files.keys.elementAt(2))
        assertEquals("id:counter-auto-2026-03-13-100000.json", folder.files.keys.last())
    }

    @Test
    fun aFailureIsRememberedUntilItWorksAgain() {
        run(day)
        storage.click("P", 1)
        folder.isBroken = true
        assertFalse(run(day.plusDays(1)))
        assertFalse(run(day.plusDays(1), target = null))
        assertTrue(AutoBackup.hasFailed(state))
        assertEquals(day, AutoBackup.lastSaved(state))

        folder.isBroken = false
        assertTrue(run(day.plusDays(1).plusHours(6)))
        assertFalse(AutoBackup.hasFailed(state))
        assertEquals(2, folder.files.size)
    }

    @Test
    fun doesNothingWhenTurnedOff() {
        prefs.edit().putBoolean(SharedPrefKeys.AUTO_BACKUP.key, false).commit()

        assertTrue(run(day, always = true, target = null))
        assertTrue(folder.files.isEmpty())
    }

    @Test
    fun anotherFolderStartsAnew() {
        AutoBackup.writeFolder(state, "one")
        run(day)
        AutoBackup.writeFolder(state, "one")
        assertEquals(day, AutoBackup.lastSaved(state))

        AutoBackup.writeFolder(state, "two")
        assertNull(AutoBackup.lastSaved(state))
        assertEquals("two", AutoBackup.readFolder(state))
    }

    @Test
    fun anOlderBackupDoesNotTurnItOff() {
        val backup = Backup.of(storage, prefs)
        backup.copy(settings = emptyMap()).restoreSettings(prefs)
        assertTrue(prefs.getBoolean(SharedPrefKeys.AUTO_BACKUP.key, false))

        backup.copy(settings = mapOf(SharedPrefKeys.AUTO_BACKUP.key to false)).restoreSettings(prefs)
        assertFalse(prefs.getBoolean(SharedPrefKeys.AUTO_BACKUP.key, true))
    }
}

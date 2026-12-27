package me.tsukanov.counter.repository

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import me.tsukanov.counter.SharedPrefKeys
import org.joda.time.DateTime
import org.joda.time.DateTimeZone
import java.security.MessageDigest

/** Where automatic backups are saved. Files are known by an ID that the folder gives them. */
interface BackupFolder {
    /** Saves a new file and returns its ID. Throws an exception, leaving no file, if it isn't saved completely. */
    fun write(name: String, text: String): String

    fun delete(id: String)
}

/**
 * Saves everything to a folder when something has changed since the last time, at most once a day. Only files that were
 * saved here are ever deleted. [state] is about this phone, so it isn't kept in backups.
 */
class AutoBackup(
    private val storage: CounterStorage<*>,
    private val prefs: SharedPreferences,
    private val state: SharedPreferences,
    private val folder: BackupFolder?,
) {
    /** Returns whether everything is in order. With [always], it saves even if it isn't time or nothing has changed. */
    fun run(now: DateTime, always: Boolean = false): Boolean = synchronized(LOCK) {
        if (!prefs.getBoolean(SharedPrefKeys.AUTO_BACKUP.key, false)) {
            return true
        }
        val hasFailed = hasFailed(state)
        if (!always && !hasFailed && lastSaved(state)?.toLocalDate() == now.toLocalDate()) {
            return true
        }
        return try {
            val target = checkNotNull(folder) { "There is no folder to save to" }
            val backup = Backup.of(storage, prefs)
            val contents = fingerprint(backup)
            if (always || hasFailed || contents != state.getString(CONTENTS, null)) {
                save(target, backup, contents, now)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Unable to save an automatic backup", e)
            state.edit { putBoolean(FAILED, true) }
            false
        }
    }

    private fun save(target: BackupFolder, backup: Backup, contents: String, now: DateTime) {
        val id = target.write("counter-auto-${now.toString("yyyy-MM-dd-HHmmss")}.json", backup.toJson())
        val files = state.getString(FILES, null).orEmpty().lines().filter { it.isNotEmpty() } + id
        for (old in files.dropLast(KEPT_FILES)) {
            try {
                target.delete(old)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to delete an old backup, it may already be gone", e)
            }
        }
        state.edit {
            putString(FILES, files.takeLast(KEPT_FILES).joinToString("\n"))
            putString(CONTENTS, contents)
            putLong(LAST_SAVED, now.millis)
            remove(FAILED)
        }
    }

    /** Is the same for backups that differ only in the time and in what was last open. */
    private fun fingerprint(backup: Backup): String {
        val compared = backup.copy(created = DateTime(0, DateTimeZone.UTC), settings = backup.settings - LAST_OPEN)
        return MessageDigest.getInstance("SHA-256").digest(compared.toJson().toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    companion object {
        private val TAG: String = AutoBackup::class.java.simpleName
        private val LOCK = Any()

        const val KEPT_FILES: Int = 10

        private const val FOLDER = "folder"
        private const val FILES = "files"
        private const val CONTENTS = "contents"
        private const val LAST_SAVED = "lastSaved"
        private const val FAILED = "failed"

        private val LAST_OPEN =
            setOf(
                SharedPrefKeys.ACTIVE_COUNTER,
                SharedPrefKeys.ACTIVE_GROUP,
                SharedPrefKeys.OVERVIEW_BY_COUNTER,
                SharedPrefKeys.COUNT_PERIOD,
                SharedPrefKeys.CHART_UNIT,
                SharedPrefKeys.RECORD_GROUPING,
            ).map { it.key }.toSet()

        fun lastSaved(state: SharedPreferences): DateTime? =
            state.getLong(LAST_SAVED, 0).takeIf { it > 0 }?.let { DateTime(it) }

        fun hasFailed(state: SharedPreferences): Boolean = state.getBoolean(FAILED, false)

        fun readFolder(state: SharedPreferences): String? = state.getString(FOLDER, null)

        /** Files in the previous folder stay there. */
        fun writeFolder(state: SharedPreferences, folder: String) = state.edit {
            if (folder != readFolder(state)) {
                clear()
            }
            putString(FOLDER, folder)
        }
    }
}

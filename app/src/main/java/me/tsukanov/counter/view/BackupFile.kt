package me.tsukanov.counter.view

import android.app.Activity
import android.app.AlertDialog
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.preference.PreferenceManager
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.repository.Backup
import me.tsukanov.counter.repository.NewerBackupException
import org.joda.time.DateTime
import java.io.IOException

/** Saves everything in the app to a file the user picked, and replaces everything in the app with such a file. */
class BackupFile(private val activity: Activity) {
    private val storage get() = CounterApplication.component!!.localStorage()!!
    private val prefs = PreferenceManager.getDefaultSharedPreferences(activity)

    fun save(uri: Uri) = inBackground {
        val message =
            try {
                val backup = Backup.of(storage, prefs)
                val stream =
                    activity.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Can't write to $uri")
                stream.bufferedWriter().use { it.write(backup.toJson()) }
                activity.getString(R.string.toast_backup_saved, contents(backup))
            } catch (e: Exception) {
                Log.e(TAG, "Unable to write to $uri", e)
                activity.getString(R.string.toast_backup_failed)
            }
        onScreen { Toast.makeText(activity, message, Toast.LENGTH_LONG).show() }
    }

    /** Also takes CSV files from the original app, whose counters are added to the existing ones. */
    fun restore(uri: Uri) = inBackground {
        try {
            val text = CounterImport.readText(activity, uri, MAX_FILE_CHARS)
            if (Backup.isBackup(text)) {
                val backup = Backup.read(text)
                onScreen { confirm(backup) }
            } else {
                onScreen { CounterImport(activity).importText(text) }
            }
        } catch (e: Exception) {
            onScreen { showFailure(e) }
        }
    }

    private fun confirm(backup: Backup) {
        val created = backup.created.toString("yyyy-MM-dd HH:mm")
        AlertDialog.Builder(activity)
            .setMessage(activity.getString(R.string.restore_confirmation, created, contents(backup)))
            .setPositiveButton(R.string.restore_confirmation_yes) { _, _ -> replaceEverything(backup) }
            .setNegativeButton(R.string.dialog_button_cancel, null)
            .show()
    }

    private fun replaceEverything(backup: Backup) = inBackground {
        try {
            storage.restoreTables(backup.tables)
            onScreen {
                backup.restoreSettings(prefs)
                Themes.initCurrentTheme(prefs)
                Toast.makeText(
                    activity,
                    activity.getString(R.string.toast_restored, contents(backup)),
                    Toast.LENGTH_LONG,
                ).show()
                // Shows the restored settings
                activity.recreate()
            }
        } catch (e: Exception) {
            onScreen { showFailure(e) }
        }
    }

    private fun contents(backup: Backup): String = activity.getString(
        R.string.backup_contents,
        backup.count("counters"),
        backup.count("records"),
        backup.count("counter_groups"),
    )

    private fun showFailure(e: Exception) {
        Log.e(TAG, "Unable to restore", e)
        AlertDialog.Builder(activity)
            .setMessage(if (e is NewerBackupException) R.string.restore_newer else R.string.restore_failed)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun inBackground(action: () -> Unit) {
        // Files can be slow when they are at a cloud provider
        Thread(action).start()
    }

    private fun onScreen(action: () -> Unit) = activity.runOnUiThread {
        if (!activity.isFinishing && !activity.isDestroyed) {
            action()
        }
    }

    companion object {
        private val TAG: String = BackupFile::class.java.simpleName
        private const val MAX_FILE_CHARS = 20_000_000

        const val MIME_TYPE: String = "application/json"

        fun fileName(): String = "counter-backup-${DateTime.now().toString("yyyy-MM-dd-HHmmss")}.json"
    }
}

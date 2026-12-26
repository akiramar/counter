package me.tsukanov.counter.view

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.view.Themes.Companion.getCurrent

class SettingsFragment : PreferenceFragmentCompat() {
    private val recordsFilePicker =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
            if (uri != null) {
                RecordsExport(requireActivity()).start(uri)
            }
        }

    private val backupFilePicker =
        registerForActivityResult(ActivityResultContracts.CreateDocument(BackupFile.MIME_TYPE)) { uri: Uri? ->
            if (uri != null) {
                BackupFile(requireActivity()).save(uri)
            }
        }

    private val restoreFilePicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                BackupFile(requireActivity()).restore(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            val sharedPrefs =
                PreferenceManager.getDefaultSharedPreferences(this.requireActivity())
            findPreference<Preference>(SharedPrefKeys.THEME.key)
                ?.setSummary(
                    resources.getString(getCurrent(sharedPrefs).labelId),
                )

            findPreference<Preference>(KEY_RESET_COUNTERS)!!.onPreferenceClickListener =
                Preference.OnPreferenceClickListener { p: Preference? ->
                    showResetAllDialog()
                    true
                }
            findPreference<Preference>(KEY_REMOVE_COUNTERS)!!.onPreferenceClickListener =
                onRemoveCountersClickListener
            pickFileOnClick(KEY_EXPORT_RECORDS, R.string.toast_unable_to_export) {
                recordsFilePicker.launch(RecordsExport.fileName())
            }
            pickFileOnClick(KEY_BACKUP, R.string.toast_backup_failed) {
                backupFilePicker.launch(BackupFile.fileName())
            }
            pickFileOnClick(KEY_RESTORE, R.string.toast_unable_to_import) {
                // Providers disagree on the types of JSON and CSV files, so the contents are checked instead
                restoreFilePicker.launch(arrayOf("*/*"))
            }
        } catch (e: NullPointerException) {
            Log.e(TAG, "Unable to retrieve one of the preferences", e)
        }
    }

    private fun pickFileOnClick(key: String, failure: Int, pick: () -> Unit) {
        findPreference<Preference>(key)!!.setOnPreferenceClickListener {
            try {
                pick()
            } catch (e: ActivityNotFoundException) {
                Log.e(TAG, "No app to pick a file with", e)
                Toast.makeText(activity, failure, Toast.LENGTH_SHORT).show()
            }
            true
        }
    }

    private val onRemoveCountersClickListener: Preference.OnPreferenceClickListener
        get() = Preference.OnPreferenceClickListener { preference: Preference? ->
            showWipeDialog()
            true
        }

    private fun showWipeDialog() {
        val builder = AlertDialog.Builder(this.activity)
        builder.setMessage(R.string.settings_wipe_confirmation)
        builder.setPositiveButton(
            R.string.settings_wipe_confirmation_yes,
        ) { dialog: DialogInterface?, id: Int ->
            CounterApplication.component!!.localStorage()!!.wipe()
            Toast.makeText(
                this.activity,
                resources.getText(R.string.toast_wipe_success),
                Toast.LENGTH_SHORT,
            )
                .show()
        }
        builder.setNegativeButton(
            R.string.dialog_button_cancel,
        ) { dialog: DialogInterface, id: Int -> dialog.dismiss() }

        builder.create().show()
    }

    private fun showResetAllDialog() {
        AlertDialog.Builder(this.activity)
            .setMessage(R.string.settings_reset_all_confirmation)
            .setPositiveButton(R.string.settings_reset_all_confirmation_yes) { dialog: DialogInterface?, id: Int ->
                val storage = CounterApplication.component!!.localStorage()!!
                for (counter in storage.readAll(false).filterNotNull()) {
                    counter.reset()
                    storage.write(counter)
                }
                Toast.makeText(
                    this.activity,
                    resources.getText(R.string.toast_reset_all_success),
                    Toast.LENGTH_SHORT,
                )
                    .show()
            }
            .setNegativeButton(R.string.dialog_button_cancel) { dialog: DialogInterface, id: Int -> dialog.dismiss() }
            .create()
            .show()
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.settings, rootKey)
    }

    companion object {
        private val TAG: String = SettingsFragment::class.java.simpleName

        const val KEY_RESET_COUNTERS: String = "resetCounters"
        const val KEY_REMOVE_COUNTERS: String = "removeCounters"
        const val KEY_EXPORT_RECORDS: String = "exportRecords"
        const val KEY_BACKUP: String = "backup"
        const val KEY_RESTORE: String = "restore"
    }
}

package me.tsukanov.counter.view

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.preference.CheckBoxPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.FirstWeekday
import me.tsukanov.counter.infrastructure.AutoBackupJob
import me.tsukanov.counter.repository.AutoBackup
import me.tsukanov.counter.view.Themes.Companion.getCurrent
import org.joda.time.LocalDate
import java.text.SimpleDateFormat
import java.util.Locale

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

    private val folderPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
            if (uri != null) {
                AutoBackupJob.changeFolder(requireContext(), uri)
                turnAutoBackup(true)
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

            findPreference<ListPreference>(SharedPrefKeys.FIRST_WEEKDAY.key)!!.apply {
                entryValues = FirstWeekday.entries.map { it.name }.toTypedArray()
                entries = FirstWeekday.entries.map(::nameOf).toTypedArray()
            }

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
            pickFileOnClick(KEY_AUTO_BACKUP_FOLDER, R.string.toast_backup_failed, ::pickFolder)
            autoBackup.setOnPreferenceChangeListener { _, isOn ->
                if (isOn == true && AutoBackupJob.folder(requireContext()) == null) {
                    // It is turned on when a folder is picked
                    pickFile(R.string.toast_backup_failed, ::pickFolder)
                } else {
                    turnAutoBackup(isOn == true)
                }
                false
            }
        } catch (e: NullPointerException) {
            Log.e(TAG, "Unable to retrieve one of the preferences", e)
        }
    }

    /** Names of days come from Android, in the language of the app. */
    private fun nameOf(weekday: FirstWeekday): String {
        val day = weekday.day ?: return getString(R.string.settings_theme_system)
        return SimpleDateFormat("cccc", Locale.getDefault())
            .format(LocalDate().withDayOfWeek(day).toDate())
            .replaceFirstChar { it.titlecase() }
    }

    private fun pickFileOnClick(key: String, failure: Int, pick: () -> Unit) {
        findPreference<Preference>(key)!!.setOnPreferenceClickListener {
            pickFile(failure, pick)
            true
        }
    }

    private fun pickFile(failure: Int, pick: () -> Unit) {
        try {
            pick()
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "No app to pick a file with", e)
            Toast.makeText(activity, failure, Toast.LENGTH_SHORT).show()
        }
    }

    private val autoBackup: CheckBoxPreference
        get() = findPreference(SharedPrefKeys.AUTO_BACKUP.key)!!

    private fun pickFolder() = folderPicker.launch(AutoBackupJob.folder(requireContext()))

    private fun turnAutoBackup(isOn: Boolean) {
        autoBackup.isChecked = isOn
        AutoBackupJob.schedule(requireContext())
        // The first one is saved right away, so that a folder that doesn't work is noticed
        AutoBackupJob.run(requireContext(), always = isOn) { if (isAdded) showAutoBackup() }
    }

    override fun onResume() {
        super.onResume()
        // A backup that was restored can turn it on
        AutoBackupJob.schedule(requireContext())
        showAutoBackup()
    }

    private fun showAutoBackup() {
        val folder = AutoBackupJob.folder(requireContext())
        val state = AutoBackupJob.state(requireContext())
        val lastSaved =
            AutoBackup.lastSaved(state)?.let { getString(R.string.auto_backup_last, it.toString("yyyy-MM-dd HH:mm")) }
        val description = getString(R.string.auto_backup_summary, AutoBackup.KEPT_FILES)
        autoBackup.summary =
            when {
                !autoBackup.isChecked -> description

                folder == null -> getString(R.string.auto_backup_no_folder)

                AutoBackup.hasFailed(
                    state,
                ) -> listOfNotNull(getString(R.string.auto_backup_failed), lastSaved).joinToString("\n")

                else -> listOfNotNull(description, lastSaved).joinToString("\n")
            }
        // Folders on the phone have IDs like "primary:Documents/Counter+"
        findPreference<Preference>(KEY_AUTO_BACKUP_FOLDER)!!.summary =
            folder?.let { DocumentsContract.getTreeDocumentId(it).substringAfter(':') }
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
        const val KEY_AUTO_BACKUP_FOLDER: String = "autoBackupFolder"
    }
}

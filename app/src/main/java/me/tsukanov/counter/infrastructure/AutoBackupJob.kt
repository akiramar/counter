package me.tsukanov.counter.infrastructure

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import androidx.core.net.toUri
import androidx.preference.PreferenceManager
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.repository.AutoBackup
import me.tsukanov.counter.repository.BackupFolder
import org.joda.time.DateTime
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Saves automatic backups while the app is closed. */
class AutoBackupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        run(this) { jobFinished(params, false) }
        return true
    }

    // It is tried again the next time
    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        private const val JOB_ID = 1
        private val INTERVAL = TimeUnit.HOURS.toMillis(6)

        /**
         * Turns the job on or off, as set by the user. The phone forgets the job when it restarts, but nothing can
         * change before the app or its widget is started, which calls this again.
         */
        fun schedule(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            if (!isOn(context)) {
                scheduler.cancel(JOB_ID)
            } else if (scheduler.getPendingJob(JOB_ID) == null) {
                scheduler.schedule(
                    JobInfo.Builder(JOB_ID, ComponentName(context, AutoBackupJob::class.java))
                        .setPeriodic(INTERVAL)
                        .build(),
                )
            }
        }

        /** Saves a backup in the background if it is time for it, and tells whether everything is in order. */
        fun run(context: Context, always: Boolean = false, whenDone: (Boolean) -> Unit) {
            val app = context.applicationContext
            if (!isOn(app)) {
                whenDone(true)
                return
            }
            Thread {
                val backup =
                    AutoBackup(
                        CounterApplication.component!!.localStorage()!!,
                        PreferenceManager.getDefaultSharedPreferences(app),
                        state(app),
                        folder(app)?.let { DocumentFolder(app, it) },
                    )
                val isInOrder = backup.run(DateTime(), always)
                Handler(Looper.getMainLooper()).post { whenDone(isInOrder) }
            }.start()
        }

        fun state(context: Context): SharedPreferences =
            context.getSharedPreferences("autoBackupState", Context.MODE_PRIVATE)

        /** The folder the user picked, if the app may still save to it. */
        fun folder(context: Context): Uri? {
            val folder = AutoBackup.readFolder(state(context))?.toUri()
            return folder?.takeIf {
                context.contentResolver.persistedUriPermissions.any { it.uri == folder && it.isWritePermission }
            }
        }

        fun changeFolder(context: Context, folder: Uri) {
            val access = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            val previous = folder(context)
            context.contentResolver.takePersistableUriPermission(folder, access)
            AutoBackup.writeFolder(state(context), folder.toString())
            if (previous != null && previous != folder) {
                context.contentResolver.releasePersistableUriPermission(previous, access)
            }
        }

        private fun isOn(context: Context): Boolean =
            PreferenceManager.getDefaultSharedPreferences(context).getBoolean(SharedPrefKeys.AUTO_BACKUP.key, false)
    }
}

/** A folder the user picked, on the phone or from another app. */
private class DocumentFolder(
    context: Context,
    private val tree: Uri,
) : BackupFolder {
    private val resolver = context.contentResolver

    override fun write(name: String, text: String): String {
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val file =
            DocumentsContract.createDocument(resolver, parent, "application/json", name)
                ?: throw IOException("Can't create a file in $tree")
        try {
            val output = resolver.openOutputStream(file, "wt") ?: throw IOException("Can't write to $file")
            output.bufferedWriter().use { it.write(text) }
            val saved = resolver.openInputStream(file)?.bufferedReader()?.use { it.readText() }
            if (saved != text) {
                throw IOException("$file wasn't saved completely")
            }
        } catch (e: Exception) {
            try {
                delete(file.toString())
            } catch (another: Exception) {
                e.addSuppressed(another)
            }
            throw e
        }
        return file.toString()
    }

    override fun delete(id: String) {
        DocumentsContract.deleteDocument(resolver, id.toUri())
    }
}

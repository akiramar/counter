package me.tsukanov.counter.view

import android.app.Activity
import android.net.Uri
import android.util.Log
import android.widget.Toast
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.repository.RecordsCsv
import org.joda.time.LocalDate
import java.io.IOException

/** Saves the full history, with a row for every click, to a file the user picked. */
class RecordsExport(private val activity: Activity) {
    fun start(uri: Uri) {
        // Writing can be slow when the file goes to a cloud provider
        Thread {
            val message =
                try {
                    val records = CounterApplication.component!!.localStorage()!!.readRecords()
                    val stream =
                        activity.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Can't write to $uri")
                    stream.bufferedWriter().use { RecordsCsv.write(records, it) }
                    activity.getString(R.string.toast_records_exported, records.size)
                } catch (e: Exception) {
                    Log.e(TAG, "Unable to write to $uri", e)
                    activity.getString(R.string.toast_unable_to_export)
                }
            activity.runOnUiThread { Toast.makeText(activity, message, Toast.LENGTH_SHORT).show() }
        }.start()
    }

    companion object {
        private val TAG: String = RecordsExport::class.java.simpleName

        fun fileName(): String = "counter-${LocalDate.now()}.csv"
    }
}

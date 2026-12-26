package me.tsukanov.counter.view

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.net.Uri
import android.util.Log
import android.widget.Toast
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.repository.CounterCsv
import me.tsukanov.counter.repository.ImportPlan
import me.tsukanov.counter.repository.ParsedCsv
import me.tsukanov.counter.repository.YearlyCounters
import org.joda.time.DateTime
import org.joda.time.YearMonth
import java.io.IOException

/**
 * Adds counters from a CSV file, asking once whether counters that already exist should be replaced.
 * Counters that aren't in the file are left alone.
 */
class CounterImport(
    private val activity: Activity,
    private val onImported: () -> Unit = {},
) {
    fun start(uri: Uri) {
        // Reading can be slow when the file comes from a cloud provider
        Thread {
            val csv =
                try {
                    readText(activity, uri, MAX_FILE_CHARS)
                } catch (e: Exception) {
                    Log.e(TAG, "Unable to read $uri", e)
                    null
                }
            activity.runOnUiThread {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    if (csv == null) {
                        Toast.makeText(activity, R.string.toast_unable_to_import, Toast.LENGTH_SHORT).show()
                    } else {
                        importText(csv)
                    }
                }
            }
        }.start()
    }

    fun importText(csv: String) {
        val parsed =
            try {
                CounterCsv.read(csv)
            } catch (e: Exception) {
                Log.e(TAG, "Not a CSV file", e)
                ParsedCsv(emptyList(), 0)
            }
        if (parsed.counters.isEmpty()) {
            showSummary(listOf(activity.getString(R.string.import_nothing_found)), parsed.invalidRows)
            return
        }

        val split = YearlyCounters.split(parsed.counters, YearMonth.now())
        if (split.summaries.isEmpty()) {
            importCounters(parsed.counters, parsed.invalidRows)
            return
        }

        val names = split.summaries.map { it.counterName }.distinct().sorted().joinToString()
        AlertDialog.Builder(activity)
            .setMessage(activity.getString(R.string.import_yearly_message, split.summaries.size, names))
            .setPositiveButton(R.string.import_yearly_merge) { d: DialogInterface?, id: Int ->
                applySummaries(split.summaries)
                if (split.others.isEmpty()) {
                    showSummary(listOf(yearlyLine(split.summaries)), parsed.invalidRows)
                } else {
                    importCounters(split.others, parsed.invalidRows, listOf(yearlyLine(split.summaries)))
                }
            }.setNegativeButton(R.string.import_yearly_separate) { d: DialogInterface?, id: Int ->
                importCounters(parsed.counters, parsed.invalidRows)
            }.setNeutralButton(R.string.dialog_button_cancel, null)
            .create()
            .show()
    }

    private fun yearlyLine(summaries: List<CounterRecord.Summary>): String =
        activity.getString(R.string.import_summary_yearly, summaries.size)

    private fun applySummaries(summaries: List<CounterRecord.Summary>) {
        val storage = CounterApplication.component!!.localStorage()!!
        val existingNames = storage.readAll(false).map { it!!.name }
        for (name in summaries.map { it.counterName }.distinct() - existingNames.toSet()) {
            storage.write(IntegerCounter(name))
        }
        summaries.forEach(storage::writeSummary)
        onImported()
    }

    private fun importCounters(
        counters: List<IntegerCounter>,
        invalidRows: Int,
        doneLines: List<String> = emptyList(),
    ) {
        val existingNames =
            CounterApplication.component!!
                .localStorage()!!
                .readAll(false)
                .mapNotNull { it?.name }
                .toSet()
        val plan = CounterCsv.plan(counters, existingNames)
        if (plan.clashing.isEmpty()) {
            apply(plan, replace = false, invalidRows, doneLines)
            return
        }

        AlertDialog.Builder(activity)
            .setMessage(
                activity.resources.getQuantityString(
                    R.plurals.import_clash_message,
                    plan.clashing.size,
                    plan.clashing.size,
                ),
            ).setPositiveButton(R.string.import_clash_replace) { d: DialogInterface?, id: Int ->
                apply(plan, replace = true, invalidRows, doneLines)
            }.setNegativeButton(R.string.import_clash_keep) { d: DialogInterface?, id: Int ->
                apply(plan, replace = false, invalidRows, doneLines)
            }.setNeutralButton(R.string.dialog_button_cancel, null)
            .create()
            .show()
    }

    private fun apply(plan: ImportPlan, replace: Boolean, invalidRows: Int, doneLines: List<String>) {
        val storage = CounterApplication.component!!.localStorage()!!
        val now = DateTime()
        val written = if (replace) plan.new + plan.clashing else plan.new
        for (c in written) {
            // A counter without a timestamp in the file changes here and now
            storage.write(IntegerCounter(c.name, c.value, c.lastUpdatedDate ?: now))
        }
        onImported()

        val lines = (doneLines + activity.getString(R.string.import_summary_added, plan.new.size)).toMutableList()
        if (plan.clashing.isNotEmpty()) {
            val clashLine = if (replace) R.string.import_summary_replaced else R.string.import_summary_kept
            lines.add(activity.getString(clashLine, plan.clashing.size))
        }
        showSummary(lines, invalidRows)
    }

    private fun showSummary(lines: List<String>, invalidRows: Int) {
        val message =
            if (invalidRows > 0) {
                lines + activity.getString(R.string.import_summary_invalid, invalidRows)
            } else {
                lines
            }
        AlertDialog.Builder(activity)
            .setTitle(R.string.import_summary_title)
            .setMessage(message.joinToString("\n"))
            .setPositiveButton(android.R.string.ok, null)
            .create()
            .show()
    }

    companion object {
        private val TAG: String = CounterImport::class.java.simpleName

        private const val MAX_FILE_CHARS = 1_000_000

        fun readText(context: Context, uri: Uri, maxChars: Int): String {
            val stream = context.contentResolver.openInputStream(uri) ?: throw IOException("No content at $uri")
            stream.bufferedReader().use { reader ->
                val text = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) {
                        return text.toString()
                    }
                    text.appendRange(buffer, 0, count)
                    if (text.length > maxChars) {
                        throw IOException("The file is too large")
                    }
                }
            }
        }
    }
}

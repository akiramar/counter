package me.tsukanov.counter.repository

import android.content.SharedPreferences
import androidx.core.content.edit
import me.tsukanov.counter.SharedPrefKeys
import org.joda.time.DateTime
import org.json.JSONArray
import org.json.JSONObject

/** Everything in the database: rows of every table, as values by column. */
data class StoredTables(
    val schema: Int,
    val rows: Map<String, List<Map<String, Any?>>>,
)

/** The backup was made by a newer version of the app than this one. */
class NewerBackupException : Exception()

/**
 * Everything the user has in the app. Tables and columns are copied whatever they are, and so are all settings in
 * [SharedPrefKeys], so new ones get into backups on their own. Anything stored elsewhere has to be added here.
 */
data class Backup(
    val created: DateTime,
    val tables: StoredTables,
    val settings: Map<String, Any>,
) {
    fun count(table: String): Int = tables.rows[table]?.size ?: 0

    fun toJson(): String {
        val rows = JSONObject()
        for ((table, tableRows) in tables.rows) {
            val array = JSONArray()
            for (row in tableRows) {
                val json = JSONObject()
                row.forEach { (column, value) -> json.put(column, value ?: JSONObject.NULL) }
                array.put(json)
            }
            rows.put(table, array)
        }
        return JSONObject()
            .put(KEY_FORMAT, FORMAT)
            .put("created", created.toString())
            .put("schema", tables.schema)
            .put("tables", rows)
            .put("settings", JSONObject(settings))
            .toString()
    }

    /**
     * Replaces all settings. The ones that aren't in the backup return to their defaults, except that an older backup
     * doesn't turn automatic backups off.
     */
    fun restoreSettings(prefs: SharedPreferences) {
        prefs.edit {
            for (key in SharedPrefKeys.entries) {
                when (val value = settings[key.key]) {
                    is Boolean -> putBoolean(key.key, value)
                    is String -> putString(key.key, value)
                    else -> if (key != SharedPrefKeys.AUTO_BACKUP) remove(key.key)
                }
            }
        }
    }

    companion object {
        private const val KEY_FORMAT = "counterPlusBackup"
        private const val FORMAT = 1

        fun of(storage: CounterStorage<*>, prefs: SharedPreferences): Backup {
            val stored = prefs.all
            val settings =
                SharedPrefKeys.entries
                    .mapNotNull { key -> stored[key.key]?.let { key.key to it } }
                    .toMap()
            check(settings.values.all { it is Boolean || it is String }) { "Unsupported type of a setting" }
            return Backup(DateTime(), storage.readTables(), settings)
        }

        /** Tells a backup from a CSV file. */
        fun isBackup(text: String): Boolean = text.trimStart().startsWith("{")

        /** Throws an exception if [text] isn't a complete backup. */
        fun read(text: String): Backup {
            val json = JSONObject(text)
            if (json.getInt(KEY_FORMAT) > FORMAT) {
                throw NewerBackupException()
            }
            val rows =
                json.getJSONObject("tables").toMap().mapValues { (_, tableRows) ->
                    val array = tableRows as JSONArray
                    (0 until array.length()).map { array.getJSONObject(it).toMap() }
                }
            val settings = json.getJSONObject("settings").toMap()
            for (key in SharedPrefKeys.entries) {
                val value = settings[key.key] ?: continue
                require(if (key.isText) value is String else value is Boolean) { "Wrong value of ${key.key}" }
            }
            return Backup(
                DateTime.parse(json.getString("created")),
                StoredTables(json.getInt("schema"), rows),
                settings.mapNotNull { (key, value) -> value?.let { key to it } }.toMap(),
            )
        }

        private fun JSONObject.toMap(): Map<String, Any?> =
            keys().asSequence().associateWith { key -> get(key).takeIf { it != JSONObject.NULL } }
    }
}

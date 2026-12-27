package me.tsukanov.counter.repository

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import me.tsukanov.counter.domain.CountPeriod
import me.tsukanov.counter.domain.CounterColor
import me.tsukanov.counter.domain.CounterDetails
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.Goal
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.domain.NameOrder
import me.tsukanov.counter.infrastructure.Actions
import me.tsukanov.counter.infrastructure.BroadcastHelper
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import org.joda.time.DateTime
import org.joda.time.LocalDate
import org.joda.time.YearMonth
import java.math.BigDecimal

/** Counter storage that keeps every click as a row in a database. Counter values are sums of those rows. */
class SqliteCounterStorage(
    context: Context,
    private val broadcastHelper: BroadcastHelper,
    private val defaultCounterName: String,
) : CounterStorage<IntegerCounter> {
    private val helper = Helper(context)

    override fun readAll(addDefault: Boolean): List<IntegerCounter> {
        val counters = query("", emptyArray())
        if (counters.isEmpty() && addDefault) {
            val defaultCounter = IntegerCounter(defaultCounterName)
            write(defaultCounter)
            return listOf(defaultCounter)
        }
        val positions =
            helper.readableDatabase.rawQuery("SELECT name, position FROM counters WHERE position IS NOT NULL", null)
                .use { cursor -> cursor.map { it.getString(0) to it.getInt(1) } }
                .toMap()
        return counters.sortedWith(listOrder({ positions[it.name] }, { it.name }))
    }

    /** The order set by the user, and then whatever is not in it by name. */
    private fun <T> listOrder(position: (T) -> Int?, name: (T) -> String): Comparator<T> =
        compareBy<T> { position(it) ?: Int.MAX_VALUE }.thenBy(NameOrder(), name)

    override fun writeOrder(names: List<String>) {
        helper.writableDatabase.transaction { writePositions(this, "counters", "name", names) }
        broadcastHelper.sendBroadcast(Actions.COUNTER_SET_CHANGE)
    }

    override fun writeGroupOrder(ids: List<Long>) {
        helper.writableDatabase.transaction { writePositions(this, "counter_groups", "id", ids.map { it.toString() }) }
    }

    private fun writePositions(db: SQLiteDatabase, table: String, key: String, values: List<String>) {
        db.update(table, ContentValues().apply { putNull("position") }, null, null)
        values.forEachIndexed { index, value ->
            db.update(table, ContentValues().apply { put("position", index) }, "$key = ?", arrayOf(value))
        }
    }

    @Throws(MissingCounterException::class)
    override fun read(counterIdentifier: Any): IntegerCounter {
        val name = counterIdentifier.toString()
        return find(name) ?: throw MissingCounterException(String.format("Unable find counter: %s", name))
    }

    override fun first(): IntegerCounter = readAll(true)[0]

    @Throws(MissingCounterException::class)
    override fun click(counterIdentifier: Any, delta: Int, at: DateTime, note: String): IntegerCounter {
        require(delta != 0) { "A click has to change the counter" }
        val name = counterIdentifier.toString()
        helper.writableDatabase.transaction {
            val value = read(name).value.toLong() + delta
            if (value in IntegerCounter.MIN_VALUE..IntegerCounter.MAX_VALUE) {
                insertTimed(this, idOf(this, name)!!, KIND_CLICK, delta, at, note)
            }
        }
        broadcastHelper.sendBroadcast(Actions.COUNTER_SET_CHANGE)
        return read(name)
    }

    override fun write(counter: IntegerCounter) {
        helper.writableDatabase.transaction {
            val existing = find(counter.name)
            val id =
                idOf(this, counter.name)
                    ?: insertOrThrow(
                        "counters",
                        null,
                        ContentValues().apply {
                            put("name", counter.name)
                            put("created", DateTime().toString())
                        },
                    )
            val difference = counter.value - (existing?.value ?: 0)
            if (difference != 0) {
                // Only a new counter can have been changed in the past, when it comes from a file
                val at = if (existing == null) counter.lastUpdatedDate ?: DateTime() else DateTime()
                insertTimed(this, id, KIND_CORRECTION, difference, at)
            }
        }
        broadcastHelper.sendBroadcast(Actions.COUNTER_SET_CHANGE)
    }

    @Throws(MissingCounterException::class)
    override fun readDetails(counterIdentifier: Any): CounterDetails = helper.readableDatabase.rawQuery(
        "SELECT note, created, step, goal, goal_period, color FROM counters WHERE name = ?",
        arrayOf(counterIdentifier.toString()),
    ).use { cursor ->
        cursor.map {
            CounterDetails(
                it.getString(0).orEmpty(),
                it.getString(1)?.let(DateTime::parse),
                // Empty for counters from before steps
                it.getInt(2).coerceAtLeast(1),
                it.getInt(3).takeIf { amount -> amount > 0 }
                    ?.let { amount -> Goal(amount, CountPeriod.of(it.getString(4))) },
                CounterColor.of(it.getString(5)),
            )
        }
    }.firstOrNull() ?: throw MissingCounterException("Unable find counter: $counterIdentifier")

    override fun readColors(): Map<String, CounterColor> =
        helper.readableDatabase.rawQuery("SELECT name, color FROM counters WHERE color IS NOT NULL", null)
            .use { cursor -> cursor.map { row -> CounterColor.of(row.getString(1))?.let { row.getString(0) to it } } }
            .filterNotNull()
            .toMap()

    override fun writeDetails(
        counterIdentifier: Any,
        note: String,
        step: Int,
        goal: Goal?,
        color: CounterColor?,
    ) {
        helper.writableDatabase.update(
            "counters",
            ContentValues().apply {
                put("note", noteOrNull(note))
                put("step", step.coerceAtLeast(1))
                put("goal", goal?.amount)
                put("goal_period", goal?.period?.name)
                put("color", color?.name)
            },
            "name = ?",
            arrayOf(counterIdentifier.toString()),
        )
        broadcastHelper.sendBroadcast(Actions.COUNTER_SET_CHANGE)
    }

    override fun rename(oldName: String, newName: String): Boolean {
        if (oldName == newName) {
            return true
        }
        if (find(newName) != null) {
            return false
        }
        helper.writableDatabase.update(
            "counters",
            ContentValues().apply { put("name", newName) },
            "name = ?",
            arrayOf(oldName),
        )
        broadcastHelper.sendBroadcast(Actions.COUNTER_SET_CHANGE)
        return true
    }

    @Throws(MissingCounterException::class)
    override fun writeSummary(summary: CounterRecord.Summary) {
        helper.writableDatabase.transaction {
            read(summary.counterName)
            val id = idOf(this, summary.counterName)!!
            val sameYear = "counter_id = ? AND kind = ? AND substr(period_from, 1, 4) = ?"
            val args = arrayOf(id.toString(), KIND_SUMMARY, summary.from.toString("yyyy"))
            val previousNote =
                rawQuery("SELECT note FROM records WHERE $sameYear", args)
                    .use { cursor -> cursor.map { it.getString(0) } }
                    .firstOrNull()
            delete("records", sameYear, args)
            if (summary.value != 0) {
                insertOrThrow(
                    "records",
                    null,
                    ContentValues().apply {
                        put("counter_id", id)
                        put("kind", KIND_SUMMARY)
                        put("value", summary.value)
                        put("period_from", summary.from.toString())
                        put("period_to", summary.to.toString())
                        put("note", noteOrNull(summary.note) ?: previousNote)
                        put("added", DateTime().toString())
                    },
                )
            }
        }
        broadcastHelper.sendBroadcast(Actions.COUNTER_SET_CHANGE)
    }

    override fun sum(counterIdentifier: Any, period: CountPeriod, day: LocalDate): Int {
        // Times are stored with their UTC offset, so they start with the local date of the click
        val prefix = period.datePrefix(day)
        return helper.readableDatabase.rawQuery(
            """
            SELECT coalesce(sum(r.value), 0) FROM records r JOIN counters c ON c.id = r.counter_id
            WHERE c.name = ? AND substr(coalesce(r.at, r.period_from), 1, ${prefix.length}) = ?
              AND substr(coalesce(r.at, r.period_to), 1, ${prefix.length}) = ?
            """,
            arrayOf(counterIdentifier.toString(), prefix, prefix),
        ).use { cursor -> cursor.map { it.getLong(0) } }
            .first()
            .coerceIn(IntegerCounter.MIN_VALUE.toLong(), IntegerCounter.MAX_VALUE.toLong())
            .toInt()
    }

    override fun readRecords(): List<CounterRecord> = queryRecords("", emptyArray())

    override fun readRecords(counterNames: Collection<String>): List<CounterRecord> =
        queryRecords("WHERE c.name IN (${counterNames.joinToString { "?" }})", counterNames.toTypedArray())

    override fun readRecord(id: Long): CounterRecord? =
        queryRecords("WHERE r.id = ?", arrayOf(id.toString())).firstOrNull()

    private fun queryRecords(where: String, args: Array<String>) = helper.readableDatabase.rawQuery(
        """
        SELECT c.name, r.kind, r.value, r.at, r.period_from, r.period_to, r.id, r.added, r.note
        FROM records r JOIN counters c ON c.id = r.counter_id $where
        ORDER BY substr(coalesce(r.at, r.period_from), 1, 7), r.at IS NOT NULL, julianday(r.at), r.id
        """,
        args,
    ).use { cursor -> cursor.map(::toRecord) }

    override fun updateRecord(record: CounterRecord) {
        helper.writableDatabase.transaction {
            val values = ContentValues().apply {
                put("value", record.value)
                put("note", noteOrNull(record.note))
            }
            when (record) {
                is CounterRecord.Click -> values.put("at", record.at.toString())
                is CounterRecord.Correction -> values.put("at", record.at.toString())
                is CounterRecord.Summary -> values.put("period_from", record.from.toString())
            }
            if (record !is CounterRecord.Summary) {
                idOf(this, record.counterName)?.let { values.put("counter_id", it) }
            }
            update("records", values, "id = ?", arrayOf(record.id!!.toString()))
        }
        broadcastHelper.sendBroadcast(Actions.COUNTER_SET_CHANGE)
    }

    override fun deleteRecord(id: Long) {
        helper.writableDatabase.delete("records", "id = ?", arrayOf(id.toString()))
        broadcastHelper.sendBroadcast(Actions.COUNTER_SET_CHANGE)
    }

    override fun readGroups(): List<CounterGroup> {
        val db = helper.readableDatabase
        val members =
            db.rawQuery(
                "SELECT m.group_id, c.name, m.factor FROM group_members m JOIN counters c ON c.id = m.counter_id",
                null,
            ).use { cursor ->
                cursor.map { Triple(it.getLong(0), it.getString(1), number(it, 2)) }
            }.groupBy { it.first }
        val counterOrder =
            db.rawQuery("SELECT name, position FROM counters", null)
                .use { cursor -> cursor.map { it.getString(0) to if (it.isNull(1)) null else it.getInt(1) } }
                .sortedWith(listOrder({ it.second }, { it.first }))
                .map { it.first }
        return db.rawQuery(
            "SELECT id, name, show_sum, show_ratio, note, created, position, sum_name, sum_start FROM counter_groups ORDER BY id",
            null,
        )
            .use { cursor ->
                cursor.map {
                    val id = it.getLong(0)
                    val position = if (it.isNull(6)) null else it.getInt(6)
                    position to CounterGroup(
                        id,
                        it.getString(1),
                        members[id].orEmpty().map { member -> member.second }.sortedBy(counterOrder::indexOf),
                        it.getInt(2) != 0,
                        it.getInt(3) != 0,
                        it.getString(4).orEmpty(),
                        it.getString(5)?.let(DateTime::parse),
                        members[id].orEmpty()
                            .mapNotNull { (_, name, factor) -> factor?.let { name to factor } }
                            .toMap(),
                        it.getString(7).orEmpty(),
                        number(it, 8) ?: BigDecimal.ZERO,
                    )
                }
            }
            .sortedWith(listOrder({ it.first }, { it.second.name }))
            .map { it.second }
    }

    private fun number(cursor: Cursor, column: Int): BigDecimal? =
        cursor.getString(column)?.let { requireNotNull(CounterGroup.parseNumber(it)) { "Not a number: $it" } }

    override fun writeGroup(group: CounterGroup): Long = helper.writableDatabase.transaction {
        val values =
            ContentValues().apply {
                put("name", group.name)
                put("show_sum", group.showSum)
                put("show_ratio", group.showRatio)
                put("note", noteOrNull(group.note))
                put("sum_name", noteOrNull(group.sumName))
                put("sum_start", group.sumStart.takeIf { it.signum() != 0 }?.toPlainString())
                if (group.id == null) {
                    put("created", DateTime().toString())
                }
            }
        val id = group.id ?: insertOrThrow("counter_groups", null, values)
        if (group.id != null) {
            update("counter_groups", values, "id = ?", arrayOf(id.toString()))
            delete("group_members", "group_id = ?", arrayOf(id.toString()))
        }
        for (name in group.counterNames) {
            val counterId = idOf(this, name) ?: continue
            insertOrThrow(
                "group_members",
                null,
                ContentValues().apply {
                    put("group_id", id)
                    put("counter_id", counterId)
                    put(
                        "factor",
                        group.factors[name]?.takeIf {
                            it.compareTo(BigDecimal.ONE) != 0
                        }?.toPlainString(),
                    )
                },
            )
        }
        id
    }

    override fun deleteGroup(id: Long) {
        helper.writableDatabase.delete("counter_groups", "id = ?", arrayOf(id.toString()))
    }

    override fun delete(counterIdentifier: Any) {
        helper.writableDatabase.delete("counters", "name = ?", arrayOf(counterIdentifier.toString()))
        broadcastHelper.sendBroadcast(Actions.COUNTER_SET_CHANGE)
    }

    override fun wipe() {
        helper.writableDatabase.transaction {
            delete("counters", null, null)
            delete("counter_groups", null, null)
        }
        broadcastHelper.sendBroadcast(Actions.COUNTER_SET_CHANGE)
    }

    override fun readTables(): StoredTables = helper.writableDatabase.transaction {
        StoredTables(
            SCHEMA,
            tableNames(this).associateWith { table ->
                rawQuery("SELECT * FROM $table ORDER BY rowid", null).use { cursor ->
                    cursor.map { row ->
                        (0 until row.columnCount).associate { row.getColumnName(it) to value(row, it) }
                    }
                }
            },
        )
    }

    override fun restoreTables(tables: StoredTables) {
        if (tables.schema > SCHEMA) {
            throw NewerBackupException()
        }
        require("counters" in tables.rows && "records" in tables.rows) { "The backup has no counters" }
        helper.writableDatabase.transaction {
            // Rows can refer to ones that come later
            execSQL("PRAGMA defer_foreign_keys = ON")
            val names = tableNames(this)
            names.forEach { delete(it, null, null) }
            for (table in names) {
                // Backups from older versions don't have all columns; the missing ones get their defaults
                val columns = rawQuery("PRAGMA table_info($table)", null).use { c -> c.map { it.getString(1) } }
                for (row in tables.rows[table].orEmpty()) {
                    val values = ContentValues()
                    columns.filter { it in row }.forEach { put(values, it, row[it]) }
                    insertOrThrow(table, null, values)
                }
            }
            val orphans = rawQuery("PRAGMA foreign_key_check", null).use { it.count }
            require(orphans == 0) { "$orphans rows refer to missing ones" }
            // Anything that can't be read must not replace what is stored
            readAll(false)
            readRecords()
            readAll(false).forEach { readDetails(it.name) }
            readGroups()
        }
        broadcastHelper.sendBroadcast(Actions.COUNTER_SET_CHANGE)
    }

    private fun tableNames(db: SQLiteDatabase): List<String> = db.rawQuery(
        "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata'",
        null,
    ).use { cursor -> cursor.map { it.getString(0) } }

    private fun value(cursor: Cursor, column: Int): Any? = when (cursor.getType(column)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(column)
        Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(column)
        else -> cursor.getString(column)
    }

    private fun put(values: ContentValues, column: String, value: Any?) = when (value) {
        null -> values.putNull(column)
        is Int -> values.put(column, value)
        is Long -> values.put(column, value)
        is Double -> values.put(column, value)
        is String -> values.put(column, value)
        else -> throw IllegalArgumentException("Unexpected value of $column")
    }

    private fun find(name: String): IntegerCounter? = query("WHERE c.name = ?", arrayOf(name)).firstOrNull()

    private fun query(where: String, args: Array<String>): List<IntegerCounter> = helper.readableDatabase.rawQuery(
        """
        SELECT c.name, (SELECT coalesce(sum(value), 0) FROM records WHERE counter_id = c.id),
          (SELECT at FROM records WHERE counter_id = c.id AND at IS NOT NULL
            ORDER BY julianday(at) DESC, id DESC LIMIT 1)
        FROM counters c $where
        """,
        args,
    ).use { cursor ->
        cursor.map {
            // Summaries can add up to more than a counter can show
            val value =
                it.getLong(1).coerceIn(IntegerCounter.MIN_VALUE.toLong(), IntegerCounter.MAX_VALUE.toLong())
            IntegerCounter(it.getString(0), value.toInt(), it.getString(2)?.let(DateTime::parse))
        }
    }

    private fun idOf(db: SQLiteDatabase, name: String): Long? =
        db.rawQuery("SELECT id FROM counters WHERE name = ?", arrayOf(name)).use { cursor ->
            cursor.map { it.getLong(0) }.firstOrNull()
        }

    private fun insertTimed(
        db: SQLiteDatabase,
        counterId: Long,
        kind: String,
        value: Int,
        at: DateTime,
        note: String = "",
    ) {
        db.insertOrThrow(
            "records",
            null,
            ContentValues().apply {
                put("counter_id", counterId)
                put("kind", kind)
                put("value", value)
                // With the UTC offset, so that a click keeps its local date after travelling
                put("at", at.toString())
                put("added", DateTime().toString())
                put("note", noteOrNull(note))
            },
        )
    }

    private fun noteOrNull(note: String): String? = note.trim().ifEmpty { null }

    private fun toRecord(cursor: Cursor): CounterRecord {
        val name = cursor.getString(0)
        val value = cursor.getInt(2)
        val id = cursor.getLong(6)
        val added = cursor.getString(7)?.let(DateTime::parse)
        val note = cursor.getString(8).orEmpty()
        return when (val kind = cursor.getString(1)) {
            KIND_CLICK -> CounterRecord.Click(name, value, DateTime.parse(cursor.getString(3)), id, added, note)

            KIND_CORRECTION ->
                CounterRecord.Correction(name, value, DateTime.parse(cursor.getString(3)), id, added, note)

            KIND_SUMMARY ->
                CounterRecord.Summary(
                    name,
                    value,
                    YearMonth.parse(cursor.getString(4)),
                    YearMonth.parse(cursor.getString(5)),
                    id,
                    added,
                    note,
                )

            else -> error("Unknown kind of record: $kind")
        }
    }

    private fun <R> Cursor.map(transform: (Cursor) -> R): List<R> {
        val result = ArrayList<R>(count)
        while (moveToNext()) {
            result.add(transform(this))
        }
        return result
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, "records.db", null, SCHEMA) {
        override fun onConfigure(db: SQLiteDatabase) {
            db.setForeignKeyConstraintsEnabled(true)
        }

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE counters (id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE)")
            db.execSQL(
                """
                CREATE TABLE records (
                  id INTEGER PRIMARY KEY AUTOINCREMENT,
                  counter_id INTEGER NOT NULL REFERENCES counters (id) ON DELETE CASCADE,
                  kind TEXT NOT NULL,
                  value INTEGER NOT NULL,
                  at TEXT,
                  period_from TEXT,
                  period_to TEXT,
                  added TEXT
                )
                """,
            )
            db.execSQL("CREATE INDEX records_by_counter ON records (counter_id)")
            createGroups(db)
            addDetails(db)
            addStep(db)
            addRecordNotes(db)
            addShown(db)
            addPositions(db)
            addGoals(db)
            addFactors(db)
            addColors(db)
        }

        private fun createGroups(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE counter_groups (
                  id INTEGER PRIMARY KEY,
                  name TEXT NOT NULL,
                  show_sum INTEGER NOT NULL,
                  show_ratio INTEGER NOT NULL
                )
                """,
            )
            db.execSQL(
                """
                CREATE TABLE group_members (
                  group_id INTEGER NOT NULL REFERENCES counter_groups (id) ON DELETE CASCADE,
                  counter_id INTEGER NOT NULL REFERENCES counters (id) ON DELETE CASCADE,
                  PRIMARY KEY (group_id, counter_id)
                )
                """,
            )
        }

        private fun addDetails(db: SQLiteDatabase) {
            for (table in listOf("counters", "counter_groups")) {
                db.execSQL("ALTER TABLE $table ADD COLUMN note TEXT")
                db.execSQL("ALTER TABLE $table ADD COLUMN created TEXT")
            }
        }

        private fun addStep(db: SQLiteDatabase) {
            db.execSQL("ALTER TABLE counters ADD COLUMN step INTEGER")
        }

        private fun addRecordNotes(db: SQLiteDatabase) {
            db.execSQL("ALTER TABLE records ADD COLUMN note TEXT")
        }

        /** The choice of counters shown together up to 1.29. Groups replaced it, and backups still have it. */
        private fun addShown(db: SQLiteDatabase) {
            db.execSQL("ALTER TABLE counters ADD COLUMN shown INTEGER")
        }

        private fun addPositions(db: SQLiteDatabase) {
            for (table in listOf("counters", "counter_groups")) {
                db.execSQL("ALTER TABLE $table ADD COLUMN position INTEGER")
            }
        }

        private fun addGoals(db: SQLiteDatabase) {
            db.execSQL("ALTER TABLE counters ADD COLUMN goal INTEGER")
            db.execSQL("ALTER TABLE counters ADD COLUMN goal_period TEXT")
        }

        /** Decimal numbers as text, so that they stay exact. */
        private fun addFactors(db: SQLiteDatabase) {
            db.execSQL("ALTER TABLE group_members ADD COLUMN factor TEXT")
            db.execSQL("ALTER TABLE counter_groups ADD COLUMN sum_name TEXT")
            db.execSQL("ALTER TABLE counter_groups ADD COLUMN sum_start TEXT")
        }

        private fun addColors(db: SQLiteDatabase) {
            db.execSQL("ALTER TABLE counters ADD COLUMN color TEXT")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                createGroups(db)
            }
            if (oldVersion < 3) {
                db.execSQL("ALTER TABLE records ADD COLUMN added TEXT")
                // Picked and imported times have no milliseconds. The others are from the moment of the click.
                db.execSQL("UPDATE records SET added = at WHERE at NOT LIKE '%.000%'")
            }
            if (oldVersion < 4) {
                addDetails(db)
            }
            if (oldVersion < 5) {
                addStep(db)
            }
            if (oldVersion < 6) {
                addRecordNotes(db)
            }
            if (oldVersion < 7) {
                addShown(db)
            }
            if (oldVersion < 8) {
                addPositions(db)
            }
            if (oldVersion < 9) {
                addGoals(db)
            }
            if (oldVersion < 10) {
                addFactors(db)
            }
            if (oldVersion < 11) {
                addColors(db)
            }
        }
    }

    private companion object {
        const val SCHEMA = 11
        const val KIND_CLICK = "click"
        const val KIND_CORRECTION = "correction"
        const val KIND_SUMMARY = "summary"
    }
}

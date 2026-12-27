package me.tsukanov.counter.repository

import me.tsukanov.counter.domain.CountPeriod
import me.tsukanov.counter.domain.CounterColor
import me.tsukanov.counter.domain.CounterDetails
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.domain.Goal
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import org.joda.time.DateTime
import org.joda.time.LocalDate

interface CounterStorage<T> {
    /**
     * Retrieves all stored counters.
     *
     * @param addDefault Whether default counter needs to be added if no counters are stored.
     */
    fun readAll(addDefault: Boolean): List<T>

    /** Retrieves counter with a specified identifier.  */
    @Throws(MissingCounterException::class)
    fun read(counterIdentifier: Any): T

    /** Retrieves first encountered counter. If one doesn't exists, creates a default one.  */
    fun first(): T?

    /**
     * Records a click that adds [delta] (which can be negative) at [at], and returns the counter with its new value. A
     * click that would take the counter out of the allowed range isn't recorded.
     */
    @Throws(MissingCounterException::class)
    fun click(counterIdentifier: Any, delta: Int, at: DateTime = DateTime(), note: String = ""): T

    /**
     * Saves provided counter in storage. If its value differs from the sum of its records, the difference is
     * recorded as a correction, so the existing history is kept.
     */
    fun write(counter: T)

    /** Retrieves the note, the time of creation and the step of a counter. */
    @Throws(MissingCounterException::class)
    fun readDetails(counterIdentifier: Any): CounterDetails

    /** Retrieves the colors of counters that have one, by name. */
    fun readColors(): Map<String, CounterColor>

    /**
     * Replaces the note, the step, the goal and the color of a counter. An empty note removes it, and a step can't be
     * below 1.
     */
    fun writeDetails(
        counterIdentifier: Any,
        note: String,
        step: Int,
        goal: Goal?,
        color: CounterColor?,
    )

    /** Renames a counter, keeping its records. Returns false if the new name is already taken. */
    fun rename(oldName: String, newName: String): Boolean

    /**
     * Saves a yearly summary. It replaces the counter's previous summary for the same year, but keeps its note if
     * there is no new one. A summary with a value of 0 only removes the previous one.
     */
    @Throws(MissingCounterException::class)
    fun writeSummary(summary: CounterRecord.Summary)

    /**
     * Adds up a counter's records from the [period] that [day] is in. A yearly summary has no detailed times, so it only
     * counts if all of its months are in the period.
     */
    fun sum(counterIdentifier: Any, period: CountPeriod, day: LocalDate = LocalDate()): Int

    /** Retrieves records of all counters, from the oldest. */
    fun readRecords(): List<CounterRecord>

    /** Retrieves records of the named counters, from the oldest. */
    fun readRecords(counterNames: Collection<String>): List<CounterRecord>

    /** Retrieves the record with the given ID, or null if it was deleted. */
    fun readRecord(id: Long): CounterRecord?

    /**
     * Changes the stored record with the same ID. Its kind and the time it was added stay the same, and so do the
     * counter and the year of a yearly summary.
     */
    fun updateRecord(record: CounterRecord)

    fun deleteRecord(id: Long)

    /** Puts counters in lists in the order of [names]. Those that are not in it follow by name. */
    fun writeOrder(names: List<String>)

    /** Puts groups in lists in the order of [ids]. Those that are not in it follow by name. */
    fun writeGroupOrder(ids: List<Long>)

    /** Retrieves groups of counters, in the order set by the user or by name. */
    fun readGroups(): List<CounterGroup>

    /** Saves a new group, or changes the one with the same ID. Returns its ID. */
    fun writeGroup(group: CounterGroup): Long

    /** Deletes a group. Its counters stay. */
    fun deleteGroup(id: Long)

    /** Deletes counter with a specified identifier, along with its records.  */
    fun delete(counterIdentifier: Any)

    /** Removes all stored counters, records and groups.  */
    fun wipe()

    /** Retrieves everything that is stored, for a backup. */
    fun readTables(): StoredTables

    /**
     * Replaces everything that is stored. If [tables] can't be used, it throws an exception and changes nothing.
     */
    @Throws(NewerBackupException::class)
    fun restoreTables(tables: StoredTables)
}

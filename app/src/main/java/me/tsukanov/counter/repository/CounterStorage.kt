package me.tsukanov.counter.repository

import me.tsukanov.counter.domain.CounterRecord
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import java.io.IOException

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
     * Records a click of [delta] (+1 or -1) made now, and returns the counter with its new value. A click that
     * would take the counter out of the allowed range isn't recorded.
     */
    @Throws(MissingCounterException::class)
    fun click(counterIdentifier: Any, delta: Int): T

    /**
     * Saves provided counter in storage. If its value differs from the sum of its records, the difference is
     * recorded as a correction, so the existing history is kept.
     */
    fun write(counter: T)

    /** Renames a counter, keeping its records. Returns false if the new name is already taken. */
    fun rename(oldName: String, newName: String): Boolean

    /**
     * Saves a yearly summary. It replaces the counter's previous summary for the same year; one with a value of 0
     * only removes it.
     */
    @Throws(MissingCounterException::class)
    fun writeSummary(summary: CounterRecord.Summary)

    /** Retrieves records of all counters, from the oldest. */
    fun readRecords(): List<CounterRecord>

    /** Deletes counter with a specified identifier, along with its records.  */
    fun delete(counterIdentifier: Any)

    /** Removes all stored counters and records.  */
    fun wipe()

    /** Exports all counters into CSV formatted string.  */
    @Throws(IOException::class)
    fun toCsv(): String
}

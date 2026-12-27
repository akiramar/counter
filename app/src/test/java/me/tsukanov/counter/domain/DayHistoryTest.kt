package me.tsukanov.counter.domain

import org.joda.time.DateTime
import org.joda.time.LocalDate
import org.joda.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class DayHistoryTest {
    private val today = LocalDate(2026, 3, 2)
    private val dailyGoal = Goal(5, CountPeriod.DAY)

    private fun click(value: Int, day: String, time: String = "12:00:00") =
        CounterRecord.Click("P", value, DateTime.parse("${day}T$time+01:00"))

    private fun correction(value: Int, day: String) =
        CounterRecord.Correction("P", value, DateTime.parse("${day}T12:00:00+01:00"))

    @Test
    fun addsUpDays() {
        val history =
            DayHistory.of(
                listOf(click(2, "2026-02-28", "00:00:00"), click(3, "2026-02-28", "23:59:59"), click(1, "2026-03-01")),
                null,
            )
        assertEquals(
            mapOf(LocalDate(2026, 2, 28) to BigDecimal(5), LocalDate(2026, 3, 1) to BigDecimal(1)),
            history.totals,
        )
        assertFalse(history.hidesSummaries)
    }

    @Test
    fun todayDoesNotEndStreak() {
        val records = listOf(click(5, "2026-02-28"), click(6, "2026-03-01"), click(1, "2026-03-02"))
        assertEquals(2, DayHistory.of(records, dailyGoal).currentStreak(today))
        assertEquals(3, DayHistory.of(records + click(4, "2026-03-02"), dailyGoal).currentStreak(today))
    }

    @Test
    fun missedDayEndsStreak() {
        val records =
            listOf("2026-01-30", "2026-01-31", "2026-02-01", "2026-02-27", "2026-02-28").map { click(5, it) } +
                click(4, "2026-03-01")
        val history = DayHistory.of(records, dailyGoal)
        assertEquals(0, history.currentStreak(today))
        assertEquals(3, history.longestStreak())
    }

    @Test
    fun withoutDailyGoalAnythingCountedIsEnough() {
        val records = listOf(click(1, "2026-02-28"), click(1, "2026-03-01"), click(1, "2026-03-02"))
        for (goal in listOf(null, Goal(100, CountPeriod.MONTH))) {
            val history = DayHistory.of(records, goal)
            assertNull(history.target)
            assertEquals(3, history.currentStreak(today))
        }
    }

    @Test
    fun correctionsAndClicksTakenBackAreNotCounting() {
        val records =
            listOf(
                correction(9, "2026-02-28"),
                click(1, "2026-03-01"),
                click(-1, "2026-03-01"),
                click(-2, "2026-03-02"),
            )
        val history = DayHistory.of(records, null)
        assertFalse(history.isReached(LocalDate(2026, 2, 28)))
        assertFalse(history.isReached(LocalDate(2026, 3, 1)))
        assertTrue(history.isReached(today))
        assertEquals(BigDecimal(9), history.totals[LocalDate(2026, 2, 28)])
    }

    @Test
    fun summariesAreNotOnDays() {
        val summary = CounterRecord.Summary("P", 100, YearMonth(2024, 1), YearMonth(2024, 12))
        val history = DayHistory.of(listOf(summary, click(1, "2026-02-10")), null)
        assertTrue(history.hidesSummaries)
        assertEquals(LocalDate(2026, 2, 10)..today, history.range(today))
    }

    @Test
    fun monthHasAllDaysAndOnlyItsTotals() {
        val records =
            listOf(
                click(9, "2026-01-31"),
                click(5, "2026-02-01"),
                click(3, "2026-02-28"),
                correction(-10, "2026-02-15"),
            )
        val month = DayHistory.of(records, dailyGoal).month(LocalDate(2026, 2, 10))
        assertEquals(28, month.days.size)
        assertEquals(BigDecimal(-2), month.total)
        assertEquals(1, month.reached)
        assertEquals(BigDecimal(5), month.highest)
    }

    @Test
    fun emptyHistoryHasNoStreaks() {
        val history = DayHistory.of(emptyList(), dailyGoal)
        assertEquals(0, history.currentStreak(today))
        assertEquals(0, history.longestStreak())
        assertEquals(today..today, history.range(today))
        assertEquals(BigDecimal.ZERO, history.month(today).highest)
    }

    private val water = listOf(click(5, "2026-02-28"), click(6, "2026-03-01"), click(2, "2026-03-02"))
    private val pushUps = listOf(click(30, "2026-02-28"), click(10, "2026-03-01"), correction(-40, "2026-03-02"))

    @Test
    fun sumOfGroupUsesFactorsButNotItsStart() {
        val group =
            CounterGroup(
                1,
                "G",
                listOf("In", "Out"),
                showSum = true,
                showRatio = false,
                factors = mapOf("Out" to BigDecimal("-0.5")),
                sumStart = BigDecimal(100),
            )
        val members =
            mapOf(
                "In" to DayHistory.of(listOf(click(3, "2026-02-28"), click(1, "2026-03-02")), dailyGoal),
                "Out" to DayHistory.of(listOf(click(3, "2026-02-28"), click(4, "2026-03-01")), null),
            )
        val history = DayHistory.sumOf(group, members)
        assertNull(history.target)
        assertEquals(0, BigDecimal("1.5").compareTo(history.totals[LocalDate(2026, 2, 28)]))
        // Not -2.0
        assertEquals(BigDecimal(-2), history.totals[LocalDate(2026, 3, 1)])
        assertEquals(3, history.currentStreak(today))
    }

    @Test
    fun shareOfGroupIsReachedWithAllCounters() {
        val history =
            DayHistory.shareOf(mapOf("W" to DayHistory.of(water, dailyGoal), "P" to DayHistory.of(pushUps, null)))
        assertEquals(2, history.target)
        assertEquals(
            listOf(2, 2, 0).map { BigDecimal(it) },
            listOf(LocalDate(2026, 2, 28), LocalDate(2026, 3, 1), today).map { history.totals[it] },
        )
        assertEquals(2, history.currentStreak(today))
        assertFalse(history.isReached(today))
    }

    @Test
    fun groupHidesSummariesOfAnyCounter() {
        val summary = CounterRecord.Summary("P", 100, YearMonth(2024, 1), YearMonth(2024, 12))
        val members =
            mapOf("W" to DayHistory.of(water, null), "P" to DayHistory.of(listOf(summary), null))
        val history = DayHistory.shareOf(members)
        assertTrue(history.hidesSummaries)
        assertEquals(0, history.longestStreak())
        assertEquals(LocalDate(2026, 2, 28)..today, history.range(today))
    }
}

package id.famos.app.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StockCalculatorTest {
    private val d0 = LocalDate.of(2026, 1, 1)
    private fun day(n: Long) = d0.plusDays(n)

    @Test fun noHistoryUsesEstimate() {
        assertEquals(14 to IntervalSource.ESTIMATE, StockCalculator.intervalDays(emptyList(), 14))
        assertEquals(14 to IntervalSource.ESTIMATE, StockCalculator.intervalDays(listOf(d0), 14))
    }

    @Test fun meanOfLastThreeGaps() {
        // gaps 10, 14, 12, 20 -> last three 14, 12, 20 -> 15.33 -> 15
        val dates = listOf(day(0), day(10), day(24), day(36), day(56))
        assertEquals(15 to IntervalSource.HISTORY, StockCalculator.intervalDays(dates, 7))
    }

    @Test fun roundsHalfUp() {
        // gaps 13, 14 -> 13.5 -> 14
        assertEquals(14 to IntervalSource.HISTORY, StockCalculator.intervalDays(listOf(day(0), day(13), day(27)), 7))
    }

    @Test fun ignoresZeroGapsAndOrder() {
        val dates = listOf(day(20), day(0), day(10), day(10))
        assertEquals(10 to IntervalSource.HISTORY, StockCalculator.intervalDays(dates, 3))
    }

    @Test fun statusWithoutSnooze() {
        val s = StockCalculator.status(day(0), emptyList(), 10, null, today = day(5))
        assertEquals(day(10), s.estimatedEmpty)
        assertEquals(day(10), s.effectiveDue)
        assertEquals(0.5f, s.usage, 0.001f)
        assertEquals(UsageLevel.OK, s.level)
    }

    @Test fun levels() {
        assertEquals(UsageLevel.LOW, StockCalculator.status(day(0), emptyList(), 30, null, day(27)).level)
        assertEquals(UsageLevel.LOW, StockCalculator.status(day(0), emptyList(), 10, null, day(9)).level)
        assertEquals(UsageLevel.EMPTY, StockCalculator.status(day(0), emptyList(), 10, null, day(10)).level)
        assertEquals(UsageLevel.EMPTY, StockCalculator.status(day(0), emptyList(), 10, null, day(15)).level)
    }

    @Test fun snoozeMovesDueOnly() {
        val s = StockCalculator.status(day(0), emptyList(), 10, snoozedUntil = day(13), today = day(11))
        assertEquals(day(10), s.estimatedEmpty)
        assertEquals(day(13), s.effectiveDue)
        assertEquals(10, s.intervalDays)
        assertEquals(1f, s.usage, 0.001f)
        assertEquals(UsageLevel.LOW, s.level)
    }

    @Test fun oldSnoozeIgnored() {
        val s = StockCalculator.status(day(20), emptyList(), 10, snoozedUntil = day(5), today = day(21))
        assertEquals(day(30), s.effectiveDue)
    }
}

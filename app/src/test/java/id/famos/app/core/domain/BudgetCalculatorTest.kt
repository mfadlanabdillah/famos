package id.famos.app.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BudgetCalculatorTest {
    private val oct = YearMonth.of(2026, 10)

    @Test fun levels() {
        assertEquals(BudgetLevel.OK, BudgetCalculator.status(1_000, 799, oct, LocalDate.of(2026, 10, 31)).level)
        assertEquals(BudgetLevel.WARN, BudgetCalculator.status(1_000, 800, oct, LocalDate.of(2026, 10, 31)).level)
        assertEquals(BudgetLevel.OVER, BudgetCalculator.status(1_000, 1_000, oct, LocalDate.of(2026, 10, 31)).level)
        val over = BudgetCalculator.status(500_000, 550_000, oct, LocalDate.of(2026, 10, 10))
        assertEquals(110, over.percent)
        assertEquals(-50_000L, over.remaining)
    }

    @Test fun paceAheadAndRunOutDay() {
        // Day 10 of 31: allowance 2.000.000 × 10/31 ≈ 645.161; spent 1.640.000 → ahead; 164.000/day → runs out day 13
        val s = BudgetCalculator.status(2_000_000, 1_640_000, oct, LocalDate.of(2026, 10, 10))
        assertTrue(s.ahead)
        assertEquals(13, s.runOutDay)
        assertTrue(BudgetCalculator.needsAttention(s))
    }

    @Test fun onScheduleHasNoRunOutInsideMonth() {
        val s = BudgetCalculator.status(600_000, 150_000, oct, LocalDate.of(2026, 10, 10))
        assertFalse(s.ahead)
        assertNull(s.runOutDay)
        assertEquals(BudgetLevel.OK, s.level)
        assertFalse(BudgetCalculator.needsAttention(s))
    }

    @Test fun monthEdges() {
        // First day: any spend above 10% of 1/31 of the limit is ahead
        val first = BudgetCalculator.status(3_100_000, 200_000, oct, LocalDate.of(2026, 10, 1))
        assertTrue(first.ahead)
        assertEquals(16, first.runOutDay)
        // Last day: allowance is the whole limit
        val last = BudgetCalculator.status(1_000_000, 950_000, oct, LocalDate.of(2026, 10, 31))
        assertFalse(last.ahead)
        assertNull(last.runOutDay)
    }

    @Test fun pastMonthHasNoPace() {
        val s = BudgetCalculator.status(1_000_000, 900_000, YearMonth.of(2026, 9), LocalDate.of(2026, 10, 10))
        assertFalse(s.ahead)
        assertNull(s.runOutDay)
        assertEquals(BudgetLevel.WARN, s.level)
    }

    @Test fun suggestion() {
        assertNull(BudgetCalculator.suggestion(listOf(1_000, 2_000)))
        assertEquals(1_850_000L, BudgetCalculator.suggestion(listOf(1_700_000, 1_900_000, 1_943_000)))
        assertNull(BudgetCalculator.suggestion(listOf(0, 0, 0)))
    }
}

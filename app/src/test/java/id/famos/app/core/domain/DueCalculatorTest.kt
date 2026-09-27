package id.famos.app.core.domain

import id.famos.app.core.time.addMonthsClamped
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DueCalculatorTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test
    fun clampToMonthEndWithoutDrift() {
        val anchor = d(2028, 1, 31)
        assertEquals(d(2028, 2, 29), addMonthsClamped(anchor, 1))
        assertEquals(d(2028, 3, 31), addMonthsClamped(anchor, 2))
        assertEquals(d(2027, 2, 28), addMonthsClamped(d(2027, 1, 31), 1))
        assertEquals(d(2026, 4, 30), addMonthsClamped(d(2026, 1, 30), 3))
    }

    @Test
    fun billCycles() {
        val first = d(2026, 1, 31)
        assertEquals(d(2026, 1, 31), DueCalculator.billCycle(first, 1, 0))
        assertEquals(d(2026, 2, 28), DueCalculator.billCycle(first, 1, 1))
        assertEquals(d(2026, 7, 31), DueCalculator.billCycle(first, 3, 2))
    }

    @Test
    fun billActiveDueIsEarliestUnpaidCycle() {
        val first = d(2026, 1, 10)
        assertEquals(first, DueCalculator.billActiveDue(first, 1, emptySet()))
        val paid = setOf(d(2026, 1, 10), d(2026, 3, 10))
        assertEquals(d(2026, 2, 10), DueCalculator.billActiveDue(first, 1, paid))
    }

    @Test
    fun yearlyBill() {
        val first = d(2026, 4, 1)
        assertEquals(d(2027, 4, 1), DueCalculator.billActiveDue(first, 12, setOf(first)))
    }

    @Test
    fun assetDueByDate() {
        assertEquals(
            d(2026, 9, 1),
            DueCalculator.assetDue(d(2026, 3, 1), 6, null, null, null, today = d(2026, 5, 1)),
        )
    }

    @Test
    fun assetKmThresholdMakesDueToday() {
        val today = d(2026, 5, 1)
        assertEquals(today, DueCalculator.assetDue(d(2026, 3, 1), 6, 15000, 10000, 5000, today))
        assertEquals(d(2026, 9, 1), DueCalculator.assetDue(d(2026, 3, 1), 6, 14999, 10000, 5000, today))
    }

    @Test
    fun kmDueNeedsAllValues() {
        assertTrue(DueCalculator.kmDue(15000, 10000, 5000))
        assertFalse(DueCalculator.kmDue(14999, 10000, 5000))
        assertFalse(DueCalculator.kmDue(15000, null, 5000))
        assertFalse(DueCalculator.kmDue(15000, 10000, null))
        assertFalse(DueCalculator.kmDue(null, 10000, 5000))
    }

    @Test
    fun kmOverdueKeepsEarlierDateDue() {
        val today = d(2026, 12, 1)
        assertEquals(d(2026, 9, 1), DueCalculator.assetDue(d(2026, 3, 1), 6, 20000, 10000, 5000, today))
    }
}

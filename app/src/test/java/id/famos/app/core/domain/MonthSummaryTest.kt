package id.famos.app.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonthSummaryTest {
    @Test fun remainderAndPercent() {
        val s = MonthSummary(income = 12_500_000, expense = 8_250_000)
        assertEquals(4_250_000L, s.remainder)
        assertEquals(66, s.spentPercent)
        assertNull(MonthSummary(0, 100).spentPercent)
        assertEquals(-100L, MonthSummary(0, 100).remainder)
        assertEquals(120, MonthSummary(1_000, 1_200).spentPercent)
    }
}

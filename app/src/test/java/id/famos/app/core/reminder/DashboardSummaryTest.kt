package id.famos.app.core.reminder

import id.famos.app.core.domain.RefType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class DashboardSummaryTest {
    private val today = LocalDate.of(2026, 9, 27)
    private fun item(type: RefType, offset: Long, amount: Long? = null) =
        DueItem(type, "$type$offset", "x", today.plusDays(offset), amount)

    private val items = listOf(
        item(RefType.BILL, -2, 250_000),
        item(RefType.STOCK, 0),
        item(RefType.ASSET, 3),
        item(RefType.BILL, 5, 350_000),
        item(RefType.BILL, 20, 1_000_000),
    )

    @Test fun summary() {
        val s = summarize(bucket(items, today))
        assertEquals(2, s.needsAction)
        assertEquals(600_000L, s.billTotal)
        assertEquals(mapOf(RefType.BILL to 2, RefType.STOCK to 1, RefType.ASSET to 1), s.categoryCounts)
    }

    @Test fun filterByCategory() {
        val b = bucket(items, today).filter(RefType.BILL)
        assertEquals(1, b.overdue.size)
        assertEquals(0, b.today.size)
        assertEquals(1, b.next7.size)
        assertEquals(b, bucket(items, today).filter(RefType.BILL))
        assertEquals(bucket(items, today), bucket(items, today).filter(null))
    }
}

package id.famos.app.core.reminder

import id.famos.app.core.domain.RefType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ReminderPlannerTest {
    private val today = LocalDate.of(2026, 5, 1)
    private fun item(id: String, offsetDays: Long) =
        DueItem(RefType.BILL, id, "Item $id", today.plusDays(offsetDays), 100_000)

    @Test fun selectsOnlyLeadDaysAndOverdue() {
        val items = listOf(-30L, -1L, 0L, 1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 30L).map { item("d$it", it) }
        val selected = ReminderPlanner.select(items, today, emptySet()).map { it.refId }.toSet()
        assertEquals(setOf("d-30", "d-1", "d0", "d1", "d3", "d7"), selected)
    }

    @Test fun skipsAlreadyFiredToday() {
        val a = item("a", 3)
        val b = item("b", 0)
        val selected = ReminderPlanner.select(listOf(a, b), today, setOf(a.refId to a.dueDate))
        assertEquals(listOf(b), selected)
    }

    @Test fun firedForOtherDueDateDoesNotBlock() {
        val a = item("a", 3)
        val selected = ReminderPlanner.select(listOf(a), today, setOf(a.refId to a.dueDate.minusMonths(1)))
        assertEquals(listOf(a), selected)
    }

    @Test fun perItemLeads() {
        fun stock(id: String, offset: Long) =
            DueItem(RefType.STOCK, id, "Stok $id", today.plusDays(offset), null, ReminderPlanner.STOCK_LEADS)
        val items = listOf(stock("s7", 7), stock("s3", 3), stock("s1", 1), stock("s0", 0), stock("s-2", -2), item("b7", 7))
        val selected = ReminderPlanner.select(items, today, emptySet()).map { it.refId }.toSet()
        assertEquals(setOf("s3", "s1", "s0", "s-2", "b7"), selected)
    }

    @Test fun bucketsSortedByDueDate() {
        val items = listOf(item("n5", 5), item("o1", -1), item("t", 0), item("n1", 1), item("o9", -9), item("far", 8))
        val b = bucket(items, today)
        assertEquals(listOf("o9", "o1"), b.overdue.map { it.refId })
        assertEquals(listOf("t"), b.today.map { it.refId })
        assertEquals(listOf("n1", "n5"), b.next7.map { it.refId })
        assertEquals(5, b.count)
    }
}

package id.famos.app.core.domain

import id.famos.app.core.db.RecordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class ExpenseCalculatorTest {
    private val t = Instant.EPOCH
    private fun r(type: RefType, date: String, amount: Long?, deleted: Boolean = false) = RecordEntity(
        refType = type, refId = "x", periodDueDate = LocalDate.parse(date), doneAt = LocalDate.parse(date),
        amount = amount, createdAt = t, updatedAt = t, deletedAt = if (deleted) t else null,
    )

    @Test fun bucketsByMonthAndCategoryIncludingEmptyMonths() {
        val records = listOf(
            r(RefType.BILL, "2026-09-05", 300_000),
            r(RefType.BILL, "2026-09-20", 50_000),
            r(RefType.STOCK, "2026-09-10", 23_000),
            r(RefType.ASSET, "2026-07-01", 85_000),
            r(RefType.BILL, "2026-03-01", 999_999), // outside 6 months
            r(RefType.BILL, "2026-09-01", null),
            r(RefType.BILL, "2026-09-02", 1_000, deleted = true),
        )
        val months = ExpenseCalculator.monthly(records, 6, LocalDate.of(2026, 9, 27))
        assertEquals((4..9).map { YearMonth.of(2026, it) }, months.map { it.month })
        assertEquals(MonthExpense(YearMonth.of(2026, 9), 350_000, 0, 23_000), months.last())
        assertEquals(85_000L, months.single { it.month == YearMonth.of(2026, 7) }.services)
        assertEquals(0L, months.first().total)
        assertEquals(373_000L, months.last().total)
    }

    @Test fun change() {
        assertEquals(12, ExpenseCalculator.change(1_120, 1_000))
        assertEquals(-50, ExpenseCalculator.change(500, 1_000))
        assertNull(ExpenseCalculator.change(500, 0))
    }
}

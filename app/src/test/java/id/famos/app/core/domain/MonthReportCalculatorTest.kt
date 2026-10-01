package id.famos.app.core.domain

import id.famos.app.core.db.MonthCategoryTotal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class MonthReportCalculatorTest {
    private val sep = YearMonth.of(2026, 9)
    private val kinds = mapOf("food" to CategoryKind.EXPENSE, "fun" to CategoryKind.EXPENSE, "shop" to CategoryKind.EXPENSE, "salary" to CategoryKind.INCOME)
    private fun t(m: String, c: String, v: Long) = MonthCategoryTotal(m, c, v)

    @Test fun summaryAndChanges() {
        val totals = listOf(
            t("2026-06", "shop", -2_000_000), t("2026-07", "shop", -2_100_000), t("2026-08", "shop", -2_200_000), t("2026-09", "shop", -2_900_000),
            t("2026-06", "food", -1_000_000), t("2026-07", "food", -1_000_000), t("2026-08", "food", -1_000_000), t("2026-09", "food", -1_100_000),
            t("2026-09", "fun", -300_000),
            t("2026-08", "salary", 10_000_000), t("2026-09", "salary", 12_500_000),
        )
        val r = MonthReportCalculator.compute(sep, totals, kinds)
        assertEquals(12_500_000, r.summary.income)
        assertEquals(4_300_000, r.summary.expense)
        assertEquals(8_200_000, r.summary.remainder)
        assertEquals(34, r.summary.spentPercent)
        assertEquals(34, r.summary.expenseChangePercent)
        assertEquals(listOf("shop", "fun"), r.changes.map { it.categoryId })
        assertTrue(r.changes.single { it.categoryId == "fun" }.isNew)
        assertEquals(2_100_000, r.changes.first().avg3)
        assertEquals(38, r.changes.first().changePercent)
        assertEquals(2_200_000L, r.lastMonthByCategory["shop"])
    }

    @Test fun emptyMonthAndZeroIncome() {
        val r = MonthReportCalculator.compute(sep, emptyList(), kinds)
        assertEquals(ReportSummary(0, 0, 0, null, null), r.summary)
        assertTrue(r.changes.isEmpty())
        val r2 = MonthReportCalculator.compute(sep, listOf(t("2026-09", "food", -50_000)), kinds)
        assertNull(r2.summary.spentPercent)
        assertNull(r2.summary.expenseChangePercent)
    }

    @Test fun smallRupiahChangeIgnoredAndMaxFive() {
        val many = (1..7).flatMap { i -> listOf(t("2026-08", "c$i", -100_000), t("2026-09", "c$i", -(100_000 + i * 200_000L))) }
        val k = (1..7).associate { "c$it" to CategoryKind.EXPENSE } + ("tiny" to CategoryKind.EXPENSE)
        val r = MonthReportCalculator.compute(sep, many + t("2026-09", "tiny", -60_000), k)
        assertEquals(listOf("c7", "c6", "c5", "c4", "c3"), r.changes.map { it.categoryId })
    }

    @Test fun dropToZeroIsAChange() {
        val totals = listOf(t("2026-06", "fun", -600_000), t("2026-07", "fun", -600_000), t("2026-08", "fun", -600_000))
        val r = MonthReportCalculator.compute(sep, totals, kinds)
        assertEquals(-600_000L, r.changes.single().diff)
        assertEquals(-100, r.changes.single().changePercent)
    }

    @Test fun fingerprintStableAndOrderIndependent() {
        val a = MonthReportCalculator.fingerprint(1, 2, linkedMapOf("a" to 1L, "b" to 2L))
        val b = MonthReportCalculator.fingerprint(1, 2, linkedMapOf("b" to 2L, "a" to 1L))
        assertEquals(a, b)
        assertEquals(16, a.length)
        assertNotEquals(a, MonthReportCalculator.fingerprint(1, 3, mapOf("a" to 1L, "b" to 2L)))
    }
}

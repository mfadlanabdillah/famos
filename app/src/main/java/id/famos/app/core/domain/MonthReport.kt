package id.famos.app.core.domain

import id.famos.app.core.db.MonthCategoryTotal
import java.security.MessageDigest
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

/** Month totals. [spentPercent] needs income; [expenseChangePercent] needs last month's expense. */
data class ReportSummary(
    val income: Long,
    val expense: Long,
    val remainder: Long,
    val spentPercent: Int?,
    val expenseChangePercent: Int?,
)

/** An expense category whose spending moved notably against its 3-month average. */
data class CategoryChange(val categoryId: String, val spent: Long, val lastMonth: Long, val avg3: Long, val isNew: Boolean) {
    val diff: Long get() = spent - avg3
    val changePercent: Int? get() = if (avg3 > 0) (diff * 100.0 / avg3).roundToInt() else null
}

/** Numbers of a monthly report, computed live from the ledger. Expense amounts are positive. */
data class ReportNumbers(
    val month: YearMonth,
    val summary: ReportSummary,
    val changes: List<CategoryChange>,
    val spentByCategory: Map<String, Long>,
    val avg3ByCategory: Map<String, Long>,
    val lastMonthByCategory: Map<String, Long>,
    val fingerprint: String,
)

object MonthReportCalculator {
    const val MIN_DIFF = 100_000L
    const val MIN_PERCENT = 20
    const val MAX_CHANGES = 5

    /** [totals] must cover month−3 .. month (signed ledger sums); [kinds] maps category id to kind. */
    fun compute(month: YearMonth, totals: List<MonthCategoryTotal>, kinds: Map<String, CategoryKind>): ReportNumbers {
        val key = month.toString()
        val window = (1L..3L).map { month.minusMonths(it).toString() }.toSet()
        val expenses = totals.filter { kinds[it.categoryId] == CategoryKind.EXPENSE }
        fun expenseOf(m: String) = expenses.filter { it.month == m }.associate { it.categoryId to -it.total }
        val spent = expenseOf(key)
        val last = expenseOf(month.minusMonths(1).toString())
        val avg3 = expenses.filter { it.month in window }.groupBy { it.categoryId }.mapValues { (_, l) -> -l.sumOf { it.total } / 3 }
        val income = totals.filter { it.month == key && kinds[it.categoryId] == CategoryKind.INCOME }.sumOf { it.total }
        val expense = spent.values.sum()
        val lastExpense = last.values.sum()
        val summary = ReportSummary(
            income = income,
            expense = expense,
            remainder = income - expense,
            spentPercent = if (income > 0) (expense * 100 / income).toInt() else null,
            expenseChangePercent = if (lastExpense > 0) ((expense - lastExpense) * 100.0 / lastExpense).roundToInt() else null,
        )
        val changes = (spent.keys + avg3.keys)
            .map { id -> CategoryChange(id, spent[id] ?: 0, last[id] ?: 0, avg3[id] ?: 0, isNew = (avg3[id] ?: 0) == 0L) }
            .filter { c -> abs(c.diff) >= MIN_DIFF && (c.isNew || abs(c.diff) * 100 >= c.avg3 * MIN_PERCENT) }
            .sortedByDescending { abs(it.diff) }
            .take(MAX_CHANGES)
        return ReportNumbers(month, summary, changes, spent, avg3, last, fingerprint(income, expense, spent))
    }

    /** Short hash of the numbers an AI suggestion was based on; independent of map order. */
    fun fingerprint(income: Long, expense: Long, byCategory: Map<String, Long>): String {
        val canonical = "$income|$expense|" + byCategory.toSortedMap().entries.joinToString(",") { "${it.key}=${it.value}" }
        return MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
    }
}

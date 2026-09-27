package id.famos.app.core.domain

import id.famos.app.core.db.RecordEntity
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

data class MonthExpense(val month: YearMonth, val bills: Long, val services: Long, val stock: Long) {
    val total: Long get() = bills + services + stock
}

/** Spending per month and category from payment, service and refill records. */
object ExpenseCalculator {
    /** The last [months] months up to [today]'s month, oldest first; months without records are zero. */
    fun monthly(records: List<RecordEntity>, months: Int, today: LocalDate): List<MonthExpense> {
        val current = YearMonth.from(today)
        val active = records.filter { it.deletedAt == null }
        return (months - 1 downTo 0).map { back ->
            val month = current.minusMonths(back.toLong())
            val inMonth = active.filter { YearMonth.from(it.doneAt) == month }
            fun sum(type: RefType) = inMonth.filter { it.refType == type }.sumOf { it.amount ?: 0L }
            MonthExpense(month, sum(RefType.BILL), sum(RefType.ASSET), sum(RefType.STOCK))
        }
    }

    /** Whole-percent change from [previous] to [current], or null when there is nothing to compare. */
    fun change(current: Long, previous: Long): Int? =
        if (previous <= 0) null else ((current - previous) * 100.0 / previous).roundToInt()
}

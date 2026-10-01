package id.famos.app.core.domain

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.ceil

enum class BudgetLevel { OK, WARN, OVER }

data class BudgetStatus(
    val limit: Long,
    val spent: Long,
    val percent: Int,
    val level: BudgetLevel,
    /** Spending faster than the month's pace (current month only). */
    val ahead: Boolean,
    /** Day of month the budget runs out at the current pace, if inside the month. */
    val runOutDay: Int?,
) {
    val remaining: Long get() = limit - spent
}

object BudgetCalculator {
    const val WARN_PERCENT = 80
    private const val PACE_TOLERANCE = 1.1

    fun status(limit: Long, spent: Long, month: YearMonth, today: LocalDate): BudgetStatus {
        val percent = if (limit <= 0) 0 else (spent * 100 / limit).toInt()
        val level = when {
            spent >= limit -> BudgetLevel.OVER
            spent * 100 >= limit * WARN_PERCENT -> BudgetLevel.WARN
            else -> BudgetLevel.OK
        }
        var ahead = false
        var runOutDay: Int? = null
        if (YearMonth.from(today) == month && limit > 0) {
            val day = today.dayOfMonth
            val days = month.lengthOfMonth()
            val allowance = limit.toDouble() * day / days
            ahead = spent > allowance * PACE_TOLERANCE
            if (spent in 1 until limit) {
                val perDay = spent.toDouble() / day
                val out = ceil(limit / perDay).toInt()
                if (out <= days) runOutDay = out
            }
        }
        return BudgetStatus(limit, spent, percent, level, ahead, runOutDay)
    }

    fun needsAttention(s: BudgetStatus) = s.level != BudgetLevel.OK || s.ahead

    /** Average of the last 3 complete months, rounded up to Rp10.000; null without 3 months of spending. */
    fun suggestion(lastMonthsSpent: List<Long>): Long? {
        val months = lastMonthsSpent.takeLast(3)
        if (months.size < 3 || months.all { it <= 0 }) return null
        val avg = months.sum() / 3.0
        return (ceil(avg / 10_000) * 10_000).toLong()
    }
}

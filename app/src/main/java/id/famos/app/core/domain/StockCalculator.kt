package id.famos.app.core.domain

import id.famos.app.core.time.daysBetween
import java.time.LocalDate

enum class IntervalSource { HISTORY, ESTIMATE }

enum class UsageLevel { OK, LOW, EMPTY }

data class StockStatus(
    val intervalDays: Int,
    val source: IntervalSource,
    val historyCount: Int,
    val estimatedEmpty: LocalDate,
    val effectiveDue: LocalDate,
    val usage: Float,
    val level: UsageLevel,
)

object StockCalculator {
    private const val GAPS_USED = 3
    private const val LOW_USAGE = 0.9f
    private const val LOW_DAYS = 3

    /** Mean of the last [GAPS_USED] non-zero gaps between refill dates, or [estimateDays] without history. */
    fun intervalDays(refillDates: List<LocalDate>, estimateDays: Int): Pair<Int, IntervalSource> {
        val sorted = refillDates.distinct().sorted()
        val gaps = sorted.zipWithNext { a, b -> daysBetween(a, b) }.filter { it >= 1 }.takeLast(GAPS_USED)
        if (gaps.isEmpty()) return estimateDays.coerceAtLeast(1) to IntervalSource.ESTIMATE
        val mean = gaps.sum().toDouble() / gaps.size
        return (mean + 0.5).toInt().coerceAtLeast(1) to IntervalSource.HISTORY
    }

    fun status(
        lastRefillDate: LocalDate,
        refillDates: List<LocalDate>,
        estimateDays: Int,
        snoozedUntil: LocalDate?,
        today: LocalDate,
    ): StockStatus {
        val (interval, source) = intervalDays(refillDates, estimateDays)
        val estimatedEmpty = lastRefillDate.plusDays(interval.toLong())
        val effectiveDue = if (snoozedUntil != null && snoozedUntil > estimatedEmpty) snoozedUntil else estimatedEmpty
        val usage = (daysBetween(lastRefillDate, today).toFloat() / interval).coerceIn(0f, 1f)
        val daysLeft = daysBetween(today, effectiveDue)
        val level = when {
            daysLeft <= 0 -> UsageLevel.EMPTY
            usage >= LOW_USAGE || daysLeft <= LOW_DAYS -> UsageLevel.LOW
            else -> UsageLevel.OK
        }
        val historyGaps = refillDates.distinct().size - 1
        return StockStatus(interval, source, historyGaps.coerceAtLeast(0), estimatedEmpty, effectiveDue, usage, level)
    }

}

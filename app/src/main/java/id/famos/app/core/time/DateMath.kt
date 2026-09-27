package id.famos.app.core.time

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Adds [months] to [anchor]. If the anchor's day does not exist in the target month,
 * the month's last day is used. Always computed from the original anchor, so there is
 * no drift: 31 Jan -> 28/29 Feb -> 31 Mar.
 */
fun addMonthsClamped(anchor: LocalDate, months: Int): LocalDate = anchor.plusMonths(months.toLong())

fun daysBetween(from: LocalDate, to: LocalDate): Long = ChronoUnit.DAYS.between(from, to)

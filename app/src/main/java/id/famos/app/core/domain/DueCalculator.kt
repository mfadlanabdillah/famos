package id.famos.app.core.domain

import id.famos.app.core.time.addMonthsClamped
import java.time.LocalDate

object DueCalculator {
    private const val MAX_CYCLES = 1200

    fun kmDue(currentKm: Int?, lastServiceKm: Int?, intervalKm: Int?): Boolean {
        if (currentKm == null || lastServiceKm == null || intervalKm == null || intervalKm <= 0) return false
        return currentKm - lastServiceKm >= intervalKm
    }

    fun assetDue(
        lastServiceDate: LocalDate,
        intervalMonths: Int,
        currentKm: Int?,
        lastServiceKm: Int?,
        intervalKm: Int?,
        today: LocalDate,
    ): LocalDate {
        val byDate = addMonthsClamped(lastServiceDate, intervalMonths)
        return if (kmDue(currentKm, lastServiceKm, intervalKm) && today < byDate) today else byDate
    }

    fun billCycle(firstDueDate: LocalDate, intervalMonths: Int, k: Int): LocalDate =
        addMonthsClamped(firstDueDate, k * intervalMonths)

    fun billActiveDue(firstDueDate: LocalDate, intervalMonths: Int, paidPeriods: Set<LocalDate>): LocalDate {
        for (k in 0 until MAX_CYCLES) {
            val cycle = billCycle(firstDueDate, intervalMonths, k)
            if (cycle !in paidPeriods) return cycle
        }
        return billCycle(firstDueDate, intervalMonths, MAX_CYCLES)
    }
}

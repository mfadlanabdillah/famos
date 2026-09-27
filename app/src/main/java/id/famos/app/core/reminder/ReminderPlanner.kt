package id.famos.app.core.reminder

import id.famos.app.core.time.daysBetween
import java.time.LocalDate

object ReminderPlanner {
    val DEFAULT_LEADS = setOf(7L, 3L, 1L, 0L)
    val STOCK_LEADS = setOf(3L, 1L, 0L)

    /** Items to notify today: the item's exact lead days, or overdue (every day), minus ones already fired today. */
    fun select(
        items: List<DueItem>,
        today: LocalDate,
        alreadyFired: Set<Pair<String, LocalDate>>,
    ): List<DueItem> = items
        .filter { val days = daysBetween(today, it.dueDate); days < 0 || days in it.leads }
        .filterNot { (it.refId to it.dueDate) in alreadyFired }
        .sortedBy { it.dueDate }
}

data class DashboardBuckets(
    val overdue: List<DueItem>,
    val today: List<DueItem>,
    val next7: List<DueItem>,
) {
    val count: Int get() = overdue.size + today.size + next7.size
}

fun bucket(items: List<DueItem>, today: LocalDate): DashboardBuckets {
    val sorted = items.sortedBy { it.dueDate }
    return DashboardBuckets(
        overdue = sorted.filter { it.dueDate < today },
        today = sorted.filter { it.dueDate == today },
        next7 = sorted.filter { daysBetween(today, it.dueDate) in 1..7 },
    )
}

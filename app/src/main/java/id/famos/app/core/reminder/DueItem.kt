package id.famos.app.core.reminder

import id.famos.app.core.domain.RefType
import java.time.LocalDate

data class DueItem(
    val refType: RefType,
    val refId: String,
    val title: String,
    val dueDate: LocalDate,
    val amount: Long?,
    val leads: Set<Long> = ReminderPlanner.DEFAULT_LEADS,
    /** Emoji shown for items that have one (stock). */
    val icon: String? = null,
)

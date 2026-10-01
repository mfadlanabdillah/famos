package id.famos.app.core.budget

import id.famos.app.core.data.BudgetRepository
import id.famos.app.core.data.BudgetRow
import id.famos.app.core.db.BudgetAlertEntity
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.domain.BudgetCalculator
import id.famos.app.core.domain.BudgetLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

fun interface BudgetNotifier {
    /** [daysLeft] includes today. */
    fun notify(row: BudgetRow, threshold: Int, daysLeft: Int)
}

/**
 * Watches the current month's budgets (local saves, synced transactions and limit changes all
 * flow through Room) and notifies once per category per threshold on this device.
 */
class BudgetAlertMonitor(
    private val db: FamosDatabase,
    private val budgets: BudgetRepository,
    private val notifier: BudgetNotifier,
    private val clock: Clock,
) {
    fun start(scope: CoroutineScope) {
        scope.launch {
            val month = YearMonth.from(LocalDate.now(clock))
            budgets.observeMonth(month).collect { rows -> check(rows, month) }
        }
    }

    suspend fun check(rows: List<BudgetRow>, month: YearMonth) {
        val dao = db.budgetDao()
        val key = month.toString()
        val stored = dao.alerts(key).groupBy({ it.categoryId }, { it.threshold })
        val daysLeft = month.lengthOfMonth() - LocalDate.now(clock).dayOfMonth + 1
        rows.forEach { row ->
            val reached = buildList {
                if (row.status.level != BudgetLevel.OK) add(BudgetCalculator.WARN_PERCENT)
                if (row.status.level == BudgetLevel.OVER) add(100)
            }
            val already = stored[row.category.id].orEmpty()
            // Falling below a threshold (limit raised, transaction removed) re-arms it.
            already.filter { it !in reached }.forEach { dao.deleteAlert(key, row.category.id, it) }
            val fresh = reached.filter { it !in already }
            if (fresh.isNotEmpty()) {
                notifier.notify(row, fresh.max(), daysLeft)
                fresh.forEach { dao.insertAlert(BudgetAlertEntity(key, row.category.id, it)) }
            }
        }
        // Budgets removed this month: forget their alerts.
        val active = rows.map { it.category.id }.toSet()
        stored.keys.filter { it !in active }.forEach { cat -> stored.getValue(cat).forEach { dao.deleteAlert(key, cat, it) } }
    }
}

package id.famos.app.core.reminder

import id.famos.app.core.data.StockRepository
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.domain.RefType

class StockReminderSource(private val db: FamosDatabase, private val repo: StockRepository) : ReminderSource {
    override suspend fun dueItems(): List<DueItem> = db.stockDao().active().map {
        DueItem(RefType.STOCK, it.id, it.name, repo.status(it).effectiveDue, null, ReminderPlanner.STOCK_LEADS, it.icon)
    }
}

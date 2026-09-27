package id.famos.app.core.reminder

import id.famos.app.core.data.AssetRepository
import id.famos.app.core.data.BillRepository
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.domain.RefType

class AssetReminderSource(private val db: FamosDatabase, private val repo: AssetRepository) : ReminderSource {
    override suspend fun dueItems(): List<DueItem> = db.assetDao().active().map {
        DueItem(RefType.ASSET, it.id, "Servis ${it.name}", repo.dueDate(it), null)
    }
}

class BillReminderSource(private val db: FamosDatabase, private val repo: BillRepository) : ReminderSource {
    override suspend fun dueItems(): List<DueItem> = db.billDao().active().map {
        DueItem(RefType.BILL, it.id, it.name, repo.activeDue(it), it.amount)
    }
}

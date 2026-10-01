package id.famos.app.core.data

import androidx.room.withTransaction
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.db.StockItemEntity
import id.famos.app.core.domain.RefType
import id.famos.app.core.domain.TxSource
import id.famos.app.core.sync.NoSync
import id.famos.app.core.sync.SyncSink
import id.famos.app.core.sync.SyncedWrites
import id.famos.app.core.domain.StockCalculator
import id.famos.app.core.domain.StockStatus
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

class StockRepository(private val db: FamosDatabase, private val clock: Clock, sync: SyncSink = NoSync) {
    private val writes = SyncedWrites(db, sync)
    private val ledger = LedgerRepository(db, clock, sync)
    private val dao = db.stockDao()

    fun observeAll(): Flow<List<StockItemEntity>> = dao.observeActive()
    fun observe(id: String): Flow<StockItemEntity?> = dao.observe(id)
    suspend fun get(id: String): StockItemEntity? = dao.get(id)

    fun today(): LocalDate = LocalDate.now(clock)

    suspend fun refillDates(id: String): List<LocalDate> = db.recordDao().doneDates(id)

    suspend fun status(item: StockItemEntity): StockStatus = statusOf(item, refillDates(item.id), today())

    /** Creates the item and records the first refill ("Terakhir diisi") so it counts toward the interval. */
    suspend fun create(item: StockItemEntity) = db.withTransaction {
        val now = Instant.now(clock)
        writes.stock(item.copy(createdAt = now, updatedAt = now))
        writes.record(
            RecordEntity(
                refType = RefType.STOCK, refId = item.id, periodDueDate = item.lastRefillDate,
                doneAt = item.lastRefillDate, createdAt = now, updatedAt = now,
            ),
        )
    }

    suspend fun update(item: StockItemEntity) {
        val existing = requireNotNull(dao.get(item.id)) { "Stok tidak ditemukan" }
        writes.stock(item.copy(createdAt = existing.createdAt, lastRefillDate = existing.lastRefillDate, updatedAt = Instant.now(clock)))
    }

    suspend fun softDelete(id: String) {
        val item = dao.get(id) ?: return
        val now = Instant.now(clock)
        writes.stock(item.copy(deletedAt = now, updatedAt = now))
    }

    /** Records a refill. Returns the new status (next estimated run-out). */
    suspend fun refill(id: String, date: LocalDate, amount: Long?, note: String?, walletId: String? = null): StockStatus = db.withTransaction {
        val item = requireNotNull(dao.get(id)) { "Stok tidak ditemukan" }
        val now = Instant.now(clock)
        val txId = if (amount != null && amount > 0) {
            ledger.createLinkedExpense(TxSource.STOCK, "STOCK", walletId ?: ledger.lastUsedWalletId(), amount, date)
        } else null
        writes.record(
            RecordEntity(
                refType = RefType.STOCK, refId = id, periodDueDate = status(item).effectiveDue,
                doneAt = date, amount = amount, note = note, createdAt = now, updatedAt = now, transactionId = txId,
            ),
        )
        val updated = item.copy(
            lastRefillDate = maxOf(item.lastRefillDate, date),
            snoozedUntil = null,
            updatedAt = now,
        )
        writes.stock(updated)
        status(updated)
    }

    suspend fun snooze(id: String, days: Int) {
        val item = requireNotNull(dao.get(id)) { "Stok tidak ditemukan" }
        writes.stock(item.copy(snoozedUntil = today().plusDays(days.toLong()), updatedAt = Instant.now(clock)))
    }

    /** After a refill record is deleted: move lastRefillDate back to the latest remaining refill. */
    suspend fun recomputeLastRefill(id: String) {
        val item = dao.get(id) ?: return
        val latest = refillDates(id).maxOrNull() ?: return
        if (latest != item.lastRefillDate) writes.stock(item.copy(lastRefillDate = latest, updatedAt = Instant.now(clock)))
    }

    companion object {
        fun statusOf(item: StockItemEntity, refillDates: List<LocalDate>, today: LocalDate): StockStatus =
            StockCalculator.status(item.lastRefillDate, refillDates, item.estimateDays, item.snoozedUntil, today)
    }
}

package id.famos.app.core.data

import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.domain.RefType
import androidx.room.withTransaction
import id.famos.app.core.sync.NoSync
import id.famos.app.core.sync.SyncSink
import id.famos.app.core.sync.SyncedWrites
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant

class RecordRepository(
    private val db: FamosDatabase,
    private val clock: Clock,
    private val stock: StockRepository = StockRepository(db, clock),
    sync: SyncSink = NoSync,
) {
    private val writes = SyncedWrites(db, sync)
    private val ledger = LedgerRepository(db, clock, sync)
    private val dao = db.recordDao()

    fun observeFor(refId: String): Flow<List<RecordEntity>> = dao.observeFor(refId)

    /**
     * Soft-deletes a record. For bills this reopens the cycle it closed; for stock it moves
     * the item's last refill date back to the latest remaining refill.
     */
    suspend fun softDelete(id: String) = db.withTransaction {
        val record = dao.get(id) ?: return@withTransaction
        val now = Instant.now(clock)
        writes.record(record.copy(deletedAt = now, updatedAt = now))
        record.transactionId?.let { ledger.delete(it) }
        if (record.refType == RefType.STOCK) stock.recomputeLastRefill(record.refId)
    }

    /** Deletes a transaction; when it came from a payment/service/refill, that record goes too. */
    suspend fun deleteTransaction(transactionId: String) = db.withTransaction {
        val record = dao.byTransaction(transactionId)
        if (record != null) softDelete(record.id) else ledger.delete(transactionId)
    }

    suspend fun recordForTransaction(transactionId: String) = dao.byTransaction(transactionId)
}

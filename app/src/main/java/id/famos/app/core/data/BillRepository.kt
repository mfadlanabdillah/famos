package id.famos.app.core.data

import id.famos.app.core.db.BillEntity
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.domain.DueCalculator
import id.famos.app.core.domain.RefType
import id.famos.app.core.domain.TxSource
import androidx.room.withTransaction
import id.famos.app.core.sync.NoSync
import id.famos.app.core.sync.SyncSink
import id.famos.app.core.sync.SyncedWrites
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

class BillRepository(private val db: FamosDatabase, private val clock: Clock, sync: SyncSink = NoSync) {
    private val writes = SyncedWrites(db, sync)
    private val ledger = LedgerRepository(db, clock, sync)
    private val dao = db.billDao()

    fun observeAll(): Flow<List<BillEntity>> = dao.observeActive()
    fun observe(id: String): Flow<BillEntity?> = dao.observe(id)
    suspend fun get(id: String): BillEntity? = dao.get(id)

    suspend fun activeDue(bill: BillEntity): LocalDate =
        DueCalculator.billActiveDue(bill.firstDueDate, bill.intervalMonths, db.recordDao().paidPeriods(bill.id).toSet())

    suspend fun save(bill: BillEntity) {
        val existing = dao.get(bill.id)
        val now = Instant.now(clock)
        writes.bill(bill.copy(createdAt = existing?.createdAt ?: now, updatedAt = now))
    }

    suspend fun softDelete(id: String) {
        val bill = dao.get(id) ?: return
        val now = Instant.now(clock)
        writes.bill(bill.copy(deletedAt = now, updatedAt = now))
    }

    /** Closes the active (earliest unpaid) cycle. */
    /** Closes the active cycle; with an amount it also records the expense from [walletId]. */
    suspend fun markPaid(id: String, doneAt: LocalDate, amount: Long?, note: String?, photoPath: String?, walletId: String? = null) = db.withTransaction {
        val bill = requireNotNull(dao.get(id)) { "Tagihan tidak ditemukan" }
        val now = Instant.now(clock)
        val txId = if (amount != null && amount > 0) {
            ledger.createLinkedExpense(TxSource.BILL, "BILLS", walletId ?: ledger.lastUsedWalletId(), amount, doneAt)
        } else null
        writes.record(
            RecordEntity(
                refType = RefType.BILL,
                refId = id,
                periodDueDate = activeDue(bill),
                doneAt = doneAt,
                amount = amount,
                note = note,
                photoPath = photoPath,
                createdAt = now,
                updatedAt = now,
                transactionId = txId,
            ),
        )
        Unit
    }
}

package id.famos.app.core.data

import androidx.room.withTransaction
import id.famos.app.core.db.AssetEntity
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.domain.DueCalculator
import id.famos.app.core.domain.RefType
import id.famos.app.core.domain.TxSource
import id.famos.app.core.sync.NoSync
import id.famos.app.core.sync.SyncSink
import id.famos.app.core.sync.SyncedWrites
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

class AssetRepository(private val db: FamosDatabase, private val clock: Clock, sync: SyncSink = NoSync) {
    private val writes = SyncedWrites(db, sync)
    private val ledger = LedgerRepository(db, clock, sync)
    private val dao = db.assetDao()

    fun observeAll(): Flow<List<AssetEntity>> = dao.observeActive()
    fun observe(id: String): Flow<AssetEntity?> = dao.observe(id)
    suspend fun get(id: String): AssetEntity? = dao.get(id)

    fun dueDate(asset: AssetEntity): LocalDate = DueCalculator.assetDue(
        asset.lastServiceDate, asset.intervalMonths,
        asset.currentKm, asset.lastServiceKm, asset.intervalKm,
        LocalDate.now(clock),
    )

    suspend fun save(asset: AssetEntity) {
        val existing = dao.get(asset.id)
        val now = Instant.now(clock)
        writes.asset(asset.copy(createdAt = existing?.createdAt ?: now, updatedAt = now))
    }

    suspend fun softDelete(id: String) {
        val asset = dao.get(id) ?: return
        val now = Instant.now(clock)
        writes.asset(asset.copy(deletedAt = now, updatedAt = now))
    }

    /** Updates the odometer. Throws [IllegalArgumentException] when [km] is lower than the current km. */
    suspend fun updateKm(id: String, km: Int) {
        val asset = requireNotNull(dao.get(id)) { "Aset tidak ditemukan" }
        require(km >= 0) { "Km tidak valid" }
        require(asset.currentKm == null || km >= asset.currentKm) { "Km tidak boleh turun" }
        writes.asset(asset.copy(currentKm = km, updatedAt = Instant.now(clock)))
    }

    suspend fun completeService(
        id: String,
        doneAt: LocalDate,
        km: Int?,
        amount: Long?,
        note: String?,
        photoPath: String?,
        walletId: String? = null,
    ) = db.withTransaction {
        val asset = requireNotNull(dao.get(id)) { "Aset tidak ditemukan" }
        val now = Instant.now(clock)
        val txId = if (amount != null && amount > 0) {
            ledger.createLinkedExpense(TxSource.SERVICE, "SERVICE", walletId ?: ledger.lastUsedWalletId(), amount, doneAt)
        } else null
        writes.record(
            RecordEntity(
                refType = RefType.ASSET,
                refId = id,
                periodDueDate = dueDate(asset),
                doneAt = doneAt,
                amount = amount,
                km = km,
                note = note,
                photoPath = photoPath,
                createdAt = now,
                updatedAt = now,
                transactionId = txId,
            ),
        )
        val newCurrent = listOfNotNull(asset.currentKm, km).maxOrNull()
        writes.asset(
            asset.copy(
                lastServiceDate = doneAt,
                lastServiceKm = km ?: asset.currentKm ?: asset.lastServiceKm,
                currentKm = newCurrent,
                updatedAt = now,
            ),
        )
    }
}

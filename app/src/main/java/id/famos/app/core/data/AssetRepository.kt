package id.famos.app.core.data

import androidx.room.withTransaction
import id.famos.app.core.db.AssetEntity
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.domain.DueCalculator
import id.famos.app.core.domain.RefType
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

class AssetRepository(private val db: FamosDatabase, private val clock: Clock) {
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
        dao.upsert(asset.copy(createdAt = existing?.createdAt ?: now, updatedAt = now))
    }

    suspend fun softDelete(id: String) {
        val asset = dao.get(id) ?: return
        val now = Instant.now(clock)
        dao.upsert(asset.copy(deletedAt = now, updatedAt = now))
    }

    /** Updates the odometer. Throws [IllegalArgumentException] when [km] is lower than the current km. */
    suspend fun updateKm(id: String, km: Int) {
        val asset = requireNotNull(dao.get(id)) { "Aset tidak ditemukan" }
        require(km >= 0) { "Km tidak valid" }
        require(asset.currentKm == null || km >= asset.currentKm) { "Km tidak boleh turun" }
        dao.upsert(asset.copy(currentKm = km, updatedAt = Instant.now(clock)))
    }

    suspend fun completeService(
        id: String,
        doneAt: LocalDate,
        km: Int?,
        amount: Long?,
        note: String?,
        photoPath: String?,
    ) = db.withTransaction {
        val asset = requireNotNull(dao.get(id)) { "Aset tidak ditemukan" }
        val now = Instant.now(clock)
        db.recordDao().upsert(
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
            ),
        )
        val newCurrent = listOfNotNull(asset.currentKm, km).maxOrNull()
        dao.upsert(
            asset.copy(
                lastServiceDate = doneAt,
                lastServiceKm = km ?: asset.currentKm ?: asset.lastServiceKm,
                currentKm = newCurrent,
                updatedAt = now,
            ),
        )
    }
}

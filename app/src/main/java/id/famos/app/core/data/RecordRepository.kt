package id.famos.app.core.data

import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.RecordEntity
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant

class RecordRepository(private val db: FamosDatabase, private val clock: Clock) {
    private val dao = db.recordDao()

    fun observeFor(refId: String): Flow<List<RecordEntity>> = dao.observeFor(refId)

    /** Soft-deletes a record. For bills this reopens the cycle it closed. */
    suspend fun softDelete(id: String) {
        val record = dao.get(id) ?: return
        val now = Instant.now(clock)
        dao.upsert(record.copy(deletedAt = now, updatedAt = now))
    }
}

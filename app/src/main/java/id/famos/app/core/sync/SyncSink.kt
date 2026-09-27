package id.famos.app.core.sync

import id.famos.app.core.db.AssetEntity
import id.famos.app.core.db.BillEntity
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.db.StockItemEntity

data class SyncIdentity(val uid: String, val name: String)

/** Receives local changes to be sent to the household. */
interface SyncSink {
    /** Current member when the device belongs to a household, else null (local mode). */
    fun identity(): SyncIdentity?

    /** [old] is null for a new document (sent in full); otherwise only changed fields are sent. */
    fun push(collection: SyncCollection, id: String, old: Map<String, Any?>?, new: Map<String, Any?>)
}

object NoSync : SyncSink {
    override fun identity(): SyncIdentity? = null
    override fun push(collection: SyncCollection, id: String, old: Map<String, Any?>?, new: Map<String, Any?>) = Unit
}

/**
 * The only way repositories write syncable rows: saves to Room, stamps who changed it, and
 * forwards the change to the [SyncSink].
 */
class SyncedWrites(private val db: FamosDatabase, private val sink: SyncSink) {
    suspend fun asset(e: AssetEntity): AssetEntity {
        val old = db.assetDao().get(e.id)
        val who = sink.identity()
        val saved = if (who == null) e else e.copy(updatedBy = who.uid, updatedByName = who.name)
        db.assetDao().upsert(saved)
        sink.push(SyncCollection.ASSETS, saved.id, old?.let(RemoteMappers::toRemote), RemoteMappers.toRemote(saved))
        return saved
    }

    suspend fun bill(e: BillEntity): BillEntity {
        val old = db.billDao().get(e.id)
        val who = sink.identity()
        val saved = if (who == null) e else e.copy(updatedBy = who.uid, updatedByName = who.name)
        db.billDao().upsert(saved)
        sink.push(SyncCollection.BILLS, saved.id, old?.let(RemoteMappers::toRemote), RemoteMappers.toRemote(saved))
        return saved
    }

    suspend fun stock(e: StockItemEntity): StockItemEntity {
        val old = db.stockDao().get(e.id)
        val who = sink.identity()
        val saved = if (who == null) e else e.copy(updatedBy = who.uid, updatedByName = who.name)
        db.stockDao().upsert(saved)
        sink.push(SyncCollection.STOCK, saved.id, old?.let(RemoteMappers::toRemote), RemoteMappers.toRemote(saved))
        return saved
    }

    suspend fun record(e: RecordEntity): RecordEntity {
        val old = db.recordDao().get(e.id)
        val who = sink.identity()
        val hasPhoto = e.hasPhoto || e.photoPath != null
        var saved = e.copy(hasPhoto = hasPhoto, photoOwnerName = e.photoOwnerName ?: if (e.photoPath != null) who?.name else null)
        if (who != null) saved = saved.copy(updatedBy = who.uid, updatedByName = who.name)
        db.recordDao().upsert(saved)
        sink.push(SyncCollection.RECORDS, saved.id, old?.let(RemoteMappers::toRemote), RemoteMappers.toRemote(saved))
        return saved
    }
}

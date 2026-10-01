package id.famos.app.core.sync

import id.famos.app.core.db.AssetEntity
import id.famos.app.core.db.BudgetLimitEntity
import id.famos.app.core.db.MonthNoteEntity
import id.famos.app.core.db.MonthReviewEntity
import id.famos.app.core.db.CategoryEntity
import id.famos.app.core.db.TransactionEntity
import id.famos.app.core.db.TransactionLineEntity
import id.famos.app.core.db.WalletEntity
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

    suspend fun wallet(e: WalletEntity): WalletEntity {
        val dao = db.ledgerDao()
        val old = dao.wallet(e.id)
        val saved = stamp(e) { who -> e.copy(updatedBy = who.uid, updatedByName = who.name) }
        dao.upsertWallet(saved)
        sink.push(SyncCollection.WALLETS, saved.id, old?.let(RemoteMappers::toRemote), RemoteMappers.toRemote(saved))
        return saved
    }

    suspend fun category(e: CategoryEntity): CategoryEntity {
        val dao = db.ledgerDao()
        val old = dao.category(e.id)
        val saved = stamp(e) { who -> e.copy(updatedBy = who.uid, updatedByName = who.name) }
        dao.upsertCategory(saved)
        sink.push(SyncCollection.CATEGORIES, saved.id, old?.let(RemoteMappers::toRemote), RemoteMappers.toRemote(saved))
        return saved
    }

    /** Saves a journal entry: header and lines replace the previous version as one unit. */
    suspend fun transaction(e: TransactionEntity, lines: List<TransactionLineEntity>): TransactionEntity {
        val dao = db.ledgerDao()
        val old = dao.transaction(e.id)?.let { RemoteMappers.toRemote(it, dao.lines(e.id)) }
        val saved = stamp(e) { who -> e.copy(updatedBy = who.uid, updatedByName = who.name) }
        val savedLines = lines.map { it.copy(transactionId = saved.id, date = saved.date, deletedAt = saved.deletedAt) }
        dao.upsertTransaction(saved)
        dao.deleteLines(saved.id)
        dao.insertLines(savedLines)
        sink.push(SyncCollection.TRANSACTIONS, saved.id, old, RemoteMappers.toRemote(saved, savedLines))
        return saved
    }

    suspend fun review(e: MonthReviewEntity): MonthReviewEntity {
        val dao = db.reportDao()
        val old = dao.review(e.id)
        val saved = stamp(e) { who -> e.copy(updatedBy = who.uid, updatedByName = who.name) }
        dao.upsertReview(saved)
        sink.push(SyncCollection.MONTH_REVIEWS, saved.id, old?.let(RemoteMappers::toRemote), RemoteMappers.toRemote(saved))
        return saved
    }

    suspend fun note(e: MonthNoteEntity): MonthNoteEntity {
        val dao = db.reportDao()
        val old = dao.note(e.id)
        val saved = stamp(e) { who -> e.copy(updatedBy = who.uid, updatedByName = who.name) }
        dao.upsertNote(saved)
        sink.push(SyncCollection.MONTH_NOTES, saved.id, old?.let(RemoteMappers::toRemote), RemoteMappers.toRemote(saved))
        return saved
    }

    suspend fun budget(e: BudgetLimitEntity): BudgetLimitEntity {
        val dao = db.budgetDao()
        val old = dao.get(e.id)
        val saved = stamp(e) { who -> e.copy(updatedBy = who.uid, updatedByName = who.name) }
        dao.upsert(saved)
        sink.push(SyncCollection.BUDGETS, saved.id, old?.let(RemoteMappers::toRemote), RemoteMappers.toRemote(saved))
        return saved
    }

    private inline fun <T> stamp(e: T, copy: (SyncIdentity) -> T): T = sink.identity()?.let(copy) ?: e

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

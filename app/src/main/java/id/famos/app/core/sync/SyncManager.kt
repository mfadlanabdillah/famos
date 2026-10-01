package id.famos.app.core.sync

import androidx.room.withTransaction
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.domain.RefType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant

data class SyncStatus(
    val active: Boolean = false,
    val pendingWrites: Boolean = false,
    val lastSyncAt: Instant? = null,
    val error: String? = null,
)

/**
 * Bridges Room and the household [RemoteStore]: sends local changes (per changed field) and
 * applies remote documents to Room without echoing them back.
 */
class SyncManager(
    private val db: FamosDatabase,
    private val remote: RemoteStore,
    private val configStore: SyncConfigStore,
    private val clock: Clock,
) : SyncSink {
    private val config = MutableStateFlow(SyncConfig())
    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()
    private val writes = SyncedWrites(db, this)
    private var listeners: Job? = null
    private val pendingByCollection = mutableMapOf<SyncCollection, Boolean>()

    val available: Boolean get() = remote.available

    /** Loads the stored household membership. Call once at startup before writes. */
    suspend fun load() {
        config.value = configStore.current()
        _status.update { it.copy(active = config.value.householdId != null && remote.available, lastSyncAt = config.value.lastSyncAt) }
    }

    fun householdId(): String? = config.value.householdId

    override fun identity(): SyncIdentity? = config.value.identity

    override fun push(collection: SyncCollection, id: String, old: Map<String, Any?>?, new: Map<String, Any?>) {
        val hid = config.value.householdId ?: return
        if (!remote.available) return
        val fields = if (old == null) null else RemoteMappers.diffFields(old, new).ifEmpty { return }
        remote.write(hid, collection, id, new, fields)
    }

    suspend fun joinHousehold(householdId: String, householdName: String, uid: String, displayName: String) {
        configStore.setHousehold(householdId, householdName, uid, displayName)
        load()
    }

    suspend fun leaveHousehold() {
        stop()
        configStore.clearHousehold()
        load()
    }

    /** Uploads every local row (including soft-deleted) in full, stamped with the current member. */
    suspend fun uploadAll() {
        val who = identity() ?: return
        db.assetDao().all().forEach { a ->
            val s = a.copy(updatedBy = who.uid, updatedByName = who.name).also { db.assetDao().upsert(it) }
            pushFull(SyncCollection.ASSETS, s.id, RemoteMappers.toRemote(s))
        }
        db.billDao().all().forEach { b ->
            val s = b.copy(updatedBy = who.uid, updatedByName = who.name).also { db.billDao().upsert(it) }
            pushFull(SyncCollection.BILLS, s.id, RemoteMappers.toRemote(s))
        }
        db.stockDao().all().forEach { st ->
            val s = st.copy(updatedBy = who.uid, updatedByName = who.name).also { db.stockDao().upsert(it) }
            pushFull(SyncCollection.STOCK, s.id, RemoteMappers.toRemote(s))
        }
        val ledger = db.ledgerDao()
        ledger.allWallets().forEach { w ->
            val s = w.copy(updatedBy = who.uid, updatedByName = who.name).also { ledger.upsertWallet(it) }
            pushFull(SyncCollection.WALLETS, s.id, RemoteMappers.toRemote(s))
        }
        ledger.allCategories().forEach { c ->
            val s = c.copy(updatedBy = who.uid, updatedByName = who.name).also { ledger.upsertCategory(it) }
            pushFull(SyncCollection.CATEGORIES, s.id, RemoteMappers.toRemote(s))
        }
        db.budgetDao().all().forEach { b ->
            val s = b.copy(updatedBy = who.uid, updatedByName = who.name).also { db.budgetDao().upsert(it) }
            pushFull(SyncCollection.BUDGETS, s.id, RemoteMappers.toRemote(s))
        }
        db.reportDao().allReviews().forEach { r ->
            val s = r.copy(updatedBy = who.uid, updatedByName = who.name).also { db.reportDao().upsertReview(it) }
            pushFull(SyncCollection.MONTH_REVIEWS, s.id, RemoteMappers.toRemote(s))
        }
        db.reportDao().allNotes().forEach { n ->
            val s = n.copy(updatedBy = who.uid, updatedByName = who.name).also { db.reportDao().upsertNote(it) }
            pushFull(SyncCollection.MONTH_NOTES, s.id, RemoteMappers.toRemote(s))
        }
        val linesByTx = ledger.allLines().groupBy { it.transactionId }
        ledger.allTransactions().forEach { t ->
            val s = t.copy(updatedBy = who.uid, updatedByName = who.name).also { ledger.upsertTransaction(it) }
            pushFull(SyncCollection.TRANSACTIONS, s.id, RemoteMappers.toRemote(s, linesByTx[s.id].orEmpty()))
        }
        db.recordDao().all().forEach { r ->
            val owner = if (r.photoPath != null) r.photoOwnerName ?: who.name else r.photoOwnerName
            val s = r.copy(updatedBy = who.uid, updatedByName = who.name, hasPhoto = r.hasPhoto || r.photoPath != null, photoOwnerName = owner)
                .also { db.recordDao().upsert(it) }
            pushFull(SyncCollection.RECORDS, s.id, RemoteMappers.toRemote(s))
        }
    }

    private fun pushFull(collection: SyncCollection, id: String, data: Map<String, Any?>) {
        val hid = config.value.householdId ?: return
        if (remote.available) remote.write(hid, collection, id, data, null)
    }

    /** Pulls every collection once (background worker, manual refresh, tests). */
    suspend fun syncOnce() {
        val hid = config.value.householdId ?: return
        if (!remote.available) return
        try {
            SyncCollection.entries.forEach { applyRemote(it, remote.fetchAll(hid, it)) }
            markSynced()
        } catch (e: Exception) {
            _status.update { it.copy(error = e.message ?: "Sinkronisasi gagal") }
            throw e
        }
    }

    /** Listens to all collections while the app is running. */
    fun start(scope: CoroutineScope) {
        val hid = config.value.householdId ?: return
        if (!remote.available || listeners?.isActive == true) return
        listeners = scope.launch {
            SyncCollection.entries.forEach { collection ->
                launch {
                    remote.listen(hid, collection).catch { e ->
                        _status.update { it.copy(error = e.message ?: "Sinkronisasi terputus") }
                    }.collect { snap ->
                        applyRemote(collection, snap.docs)
                        pendingByCollection[collection] = snap.hasPendingWrites
                        _status.update { it.copy(pendingWrites = pendingByCollection.values.any { p -> p }, error = null) }
                        if (!snap.fromCache) markSynced()
                    }
                }
            }
        }
    }

    fun stop() {
        listeners?.cancel()
        listeners = null
    }

    private suspend fun markSynced() {
        val now = Instant.now(clock)
        configStore.setLastSync(now)
        _status.update { it.copy(lastSyncAt = now, error = null) }
    }

    /** Writes remote documents into Room (no push), then reconciles derived fields. */
    suspend fun applyRemote(collection: SyncCollection, docs: List<RemoteDoc>) {
        val touchedStock = mutableSetOf<String>()
        val touchedAssets = mutableSetOf<String>()
        db.withTransaction {
            docs.forEach { doc ->
                runCatching {
                    when (collection) {
                        SyncCollection.ASSETS -> {
                            val incoming = RemoteMappers.asset(doc.id, doc.data)
                            if (db.assetDao().get(doc.id) != incoming) db.assetDao().upsert(incoming)
                            touchedAssets += doc.id
                        }
                        SyncCollection.BILLS -> {
                            val incoming = RemoteMappers.bill(doc.id, doc.data)
                            if (db.billDao().get(doc.id) != incoming) db.billDao().upsert(incoming)
                        }
                        SyncCollection.STOCK -> {
                            val incoming = RemoteMappers.stock(doc.id, doc.data)
                            if (db.stockDao().get(doc.id) != incoming) db.stockDao().upsert(incoming)
                            touchedStock += doc.id
                        }
                        SyncCollection.BUDGETS -> {
                            val incoming = RemoteMappers.budget(doc.id, doc.data)
                            if (db.budgetDao().get(doc.id) != incoming) db.budgetDao().upsert(incoming)
                        }
                        SyncCollection.MONTH_REVIEWS -> {
                            val incoming = RemoteMappers.review(doc.id, doc.data)
                            if (db.reportDao().review(doc.id) != incoming) db.reportDao().upsertReview(incoming)
                        }
                        SyncCollection.MONTH_NOTES -> {
                            val incoming = RemoteMappers.note(doc.id, doc.data)
                            if (db.reportDao().note(doc.id) != incoming) db.reportDao().upsertNote(incoming)
                        }
                        SyncCollection.WALLETS -> {
                            val incoming = RemoteMappers.wallet(doc.id, doc.data)
                            if (db.ledgerDao().wallet(doc.id) != incoming) db.ledgerDao().upsertWallet(incoming)
                        }
                        SyncCollection.CATEGORIES -> {
                            val incoming = RemoteMappers.category(doc.id, doc.data)
                            if (db.ledgerDao().category(doc.id) != incoming) db.ledgerDao().upsertCategory(incoming)
                        }
                        SyncCollection.TRANSACTIONS -> {
                            val (tx, lines) = RemoteMappers.transaction(doc.id, doc.data)
                            val dao = db.ledgerDao()
                            if (dao.transaction(doc.id) != tx || dao.lines(doc.id).sortedBy { it.id } != lines.sortedBy { it.id }) {
                                dao.upsertTransaction(tx)
                                dao.deleteLines(tx.id)
                                dao.insertLines(lines)
                            }
                        }
                        SyncCollection.RECORDS -> {
                            val local = db.recordDao().get(doc.id)
                            val incoming = RemoteMappers.record(doc.id, doc.data, local)
                            if (local != incoming) db.recordDao().upsert(incoming)
                            when (incoming.refType) {
                                RefType.STOCK -> touchedStock += incoming.refId
                                RefType.ASSET -> touchedAssets += incoming.refId
                                RefType.BILL -> Unit
                            }
                        }
                    }
                }
            }
        }
        touchedStock.forEach { reconcileStock(it) }
        touchedAssets.forEach { reconcileAsset(it) }
    }

    /** lastRefillDate must never be older than the latest refill record (concurrent offline refills). */
    private suspend fun reconcileStock(id: String) {
        val item = db.stockDao().get(id) ?: return
        val latest = db.recordDao().doneDates(id).maxOrNull() ?: return
        if (latest > item.lastRefillDate) {
            writes.stock(item.copy(lastRefillDate = latest, snoozedUntil = null, updatedAt = Instant.now(clock)))
        }
    }

    /** lastServiceDate must never be older than the latest service record. */
    private suspend fun reconcileAsset(id: String) {
        val asset = db.assetDao().get(id) ?: return
        val latest = db.recordDao().activeFor(id).maxWithOrNull(compareBy({ it.doneAt }, { it.createdAt })) ?: return
        if (latest.doneAt > asset.lastServiceDate) {
            writes.asset(
                asset.copy(
                    lastServiceDate = latest.doneAt,
                    lastServiceKm = latest.km ?: asset.lastServiceKm,
                    currentKm = listOfNotNull(asset.currentKm, latest.km).maxOrNull(),
                    updatedAt = Instant.now(clock),
                ),
            )
        }
    }
}

package id.famos.app.core.sync

import androidx.room.withTransaction
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.domain.RefType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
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
    private val pendingByCollection = java.util.concurrent.ConcurrentHashMap<SyncCollection, Boolean>()
    private val errors = java.util.concurrent.ConcurrentHashMap<SyncCollection, String>()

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
        SyncCollection.entries.forEach { c -> localDocs(c, who).forEach { (id, data) -> pushFull(c, id, data) } }
    }

    /**
     * Re-sends local rows the server does not have, or has in an older version: writes the
     * server rejected, e.g. while its rules did not allow a new collection yet. The Firestore SDK
     * drops rejected writes, so without this they would stay on this phone only. Returns the ids
     * sent; the caller must not apply the server's older copies of those over local data.
     */
    suspend fun repair(collection: SyncCollection, remoteDocs: List<RemoteDoc>): Set<String> {
        val byId = remoteDocs.associateBy { it.id }
        val stale = localDocs(collection, stampAs = null).filter { (id, data) ->
            val remote = byId[id]?.data ?: return@filter true
            // A field-only edit of a document whose creation was rejected leaves a partial
            // document (no createdAt) that other phones cannot read.
            if (remote["createdAt"] == null) return@filter true
            val local = (data["updatedAt"] as? Number)?.toLong() ?: return@filter false
            val remoteUpdated = (remote["updatedAt"] as? Number)?.toLong() ?: return@filter true
            local > remoteUpdated
        }
        stale.forEach { (id, data) -> pushFull(collection, id, data) }
        return stale.mapTo(HashSet()) { it.first }
    }

    /**
     * Local rows of [collection] as remote documents. With [stampAs] each row is first re-stamped
     * with that member and saved (full upload when joining); without it rows are sent as they are.
     */
    private suspend fun localDocs(collection: SyncCollection, stampAs: SyncIdentity?): List<Pair<String, Map<String, Any?>>> {
        val ledger = db.ledgerDao()
        val uid = stampAs?.uid
        val name = stampAs?.name
        return when (collection) {
            SyncCollection.ASSETS -> db.assetDao().all().map { a ->
                val s = if (stampAs == null) a else a.copy(updatedBy = uid, updatedByName = name).also { db.assetDao().upsert(it) }
                s.id to RemoteMappers.toRemote(s)
            }
            SyncCollection.BILLS -> db.billDao().all().map { b ->
                val s = if (stampAs == null) b else b.copy(updatedBy = uid, updatedByName = name).also { db.billDao().upsert(it) }
                s.id to RemoteMappers.toRemote(s)
            }
            SyncCollection.STOCK -> db.stockDao().all().map { st ->
                val s = if (stampAs == null) st else st.copy(updatedBy = uid, updatedByName = name).also { db.stockDao().upsert(it) }
                s.id to RemoteMappers.toRemote(s)
            }
            SyncCollection.WALLETS -> ledger.allWallets().map { w ->
                val s = if (stampAs == null) w else w.copy(updatedBy = uid, updatedByName = name).also { ledger.upsertWallet(it) }
                s.id to RemoteMappers.toRemote(s)
            }
            SyncCollection.CATEGORIES -> ledger.allCategories().map { c ->
                val s = if (stampAs == null) c else c.copy(updatedBy = uid, updatedByName = name).also { ledger.upsertCategory(it) }
                s.id to RemoteMappers.toRemote(s)
            }
            SyncCollection.BUDGETS -> db.budgetDao().all().map { b ->
                val s = if (stampAs == null) b else b.copy(updatedBy = uid, updatedByName = name).also { db.budgetDao().upsert(it) }
                s.id to RemoteMappers.toRemote(s)
            }
            SyncCollection.MONTH_REVIEWS -> db.reportDao().allReviews().map { r ->
                val s = if (stampAs == null) r else r.copy(updatedBy = uid, updatedByName = name).also { db.reportDao().upsertReview(it) }
                s.id to RemoteMappers.toRemote(s)
            }
            SyncCollection.MONTH_NOTES -> db.reportDao().allNotes().map { n ->
                val s = if (stampAs == null) n else n.copy(updatedBy = uid, updatedByName = name).also { db.reportDao().upsertNote(it) }
                s.id to RemoteMappers.toRemote(s)
            }
            SyncCollection.TRANSACTIONS -> {
                val linesByTx = ledger.allLines().groupBy { it.transactionId }
                ledger.allTransactions().map { t ->
                    val s = if (stampAs == null) t else t.copy(updatedBy = uid, updatedByName = name).also { ledger.upsertTransaction(it) }
                    s.id to RemoteMappers.toRemote(s, linesByTx[s.id].orEmpty())
                }
            }
            SyncCollection.RECORDS -> db.recordDao().all().map { r ->
                val owner = if (r.photoPath != null) r.photoOwnerName ?: name ?: identity()?.name else r.photoOwnerName
                val shared = r.copy(hasPhoto = r.hasPhoto || r.photoPath != null, photoOwnerName = owner)
                val s = if (stampAs == null) shared else shared.copy(updatedBy = uid, updatedByName = name).also { db.recordDao().upsert(it) }
                s.id to RemoteMappers.toRemote(s)
            }
        }
    }

    private fun pushFull(collection: SyncCollection, id: String, data: Map<String, Any?>) {
        val hid = config.value.householdId ?: return
        if (remote.available) remote.write(hid, collection, id, data, null)
    }

    /**
     * Pulls every collection once (background worker, manual refresh, tests) and re-sends local
     * rows the server is missing. A rejected collection does not stop the others; the first
     * error is reported and rethrown at the end.
     */
    suspend fun syncOnce() {
        val hid = config.value.householdId ?: return
        if (!remote.available) return
        var first: Exception? = null
        SyncCollection.entries.forEach { collection ->
            try {
                val docs = remote.fetchAll(hid, collection)
                val sent = repair(collection, docs)
                applyRemote(collection, docs.filterNot { it.id in sent })
                setError(collection, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setError(collection, e)
                if (first == null) first = e
            }
        }
        first?.let { throw it }
        markSynced()
    }

    /** Listens to all collections while the app is running; a failed listener retries with backoff. */
    fun start(scope: CoroutineScope) {
        val hid = config.value.householdId ?: return
        if (!remote.available || listeners?.isActive == true) return
        listeners = scope.launch {
            SyncCollection.entries.forEach { collection ->
                launch { listen(hid, collection) }
            }
        }
    }

    private suspend fun listen(hid: String, collection: SyncCollection) {
        var attempt = 0
        while (true) {
            var repaired = false
            try {
                remote.listen(hid, collection).collect { snap ->
                    attempt = 0
                    // First server view after (re)connecting: re-send what the server lost first.
                    val sent = if (!snap.fromCache && !repaired) repair(collection, snap.docs).also { repaired = true } else emptySet()
                    applyRemote(collection, snap.docs.filterNot { it.id in sent })
                    pendingByCollection[collection] = snap.hasPendingWrites
                    setError(collection, null)
                    _status.update { it.copy(pendingWrites = pendingByCollection.values.any { p -> p }) }
                    if (!snap.fromCache) markSynced()
                }
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setError(collection, e)
                delay(RETRY_DELAYS_MS[minOf(attempt++, RETRY_DELAYS_MS.lastIndex)])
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
        _status.update { it.copy(lastSyncAt = now, error = currentError()) }
    }

    private fun setError(collection: SyncCollection, e: Exception?) {
        if (e == null) errors.remove(collection) else errors[collection] = describe(collection, e)
        _status.update { it.copy(error = currentError()) }
    }

    private fun currentError(): String? = SyncCollection.entries.firstNotNullOfOrNull { errors[it] }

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

    companion object {
        private val RETRY_DELAYS_MS = longArrayOf(5_000, 15_000, 60_000, 300_000)

        /** User-facing text; a rules rejection says what to do instead of the raw Firestore code. */
        fun describe(collection: SyncCollection, e: Exception): String {
            val message = e.message.orEmpty()
            return if ("PERMISSION_DENIED" in message) {
                "Server menolak data \"${collection.path}\". Rules Firestore perlu dipublish ulang (lihat docs/firebase-setup.md)."
            } else {
                message.ifBlank { "Sinkronisasi gagal" }
            }
        }
    }
}

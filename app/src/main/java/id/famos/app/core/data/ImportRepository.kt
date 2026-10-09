package id.famos.app.core.data

import androidx.room.withTransaction
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.ImportItemEntity
import id.famos.app.core.db.ImportStatus
import id.famos.app.core.db.UnparsedSampleEntity
import id.famos.app.core.db.newId
import id.famos.app.core.domain.Direction
import id.famos.app.core.domain.ImportCandidate
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.MatchItem
import id.famos.app.core.domain.TransferMatcher
import id.famos.app.core.domain.TxSource
import id.famos.app.core.domain.TxType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/** What the importing code needs from the queue; lets the processor be tested with a fake. */
interface ImportSink {
    /** Queues a candidate; false when the same notification was queued before. */
    suspend fun add(packageName: String, postedAt: Instant, rawText: String, candidate: ImportCandidate, walletId: String?): Boolean
    suspend fun addSample(packageName: String, postedAt: Instant, rawText: String, reason: String)
}

/** One line of the review list: a single notification, or two paired ones shown as a transfer. */
data class ImportRow(
    val id: String,
    val ids: List<String>,
    val direction: Direction,
    val amount: Long,
    val counterparty: String?,
    /** Wallet of the money leaving for a transfer, otherwise the item's wallet. */
    val walletId: String?,
    val toWalletId: String?,
    val categoryId: String?,
    val postedAt: Instant,
    val isTransfer: Boolean,
)

/** Review queue of payment notifications. Device-local; saved items become ordinary ledger transactions. */
class ImportRepository(private val db: FamosDatabase, private val ledger: LedgerRepository, private val clock: Clock) : ImportSink {
    private val dao = db.importDao()

    fun observeRows(): Flow<List<ImportRow>> = dao.observePending().map(::group)
    fun observePendingCount(): Flow<Int> = dao.observePendingCount()
    fun observeSamples() = dao.observeSamples()
    suspend fun clearSamples() = dao.clearSamples()

    suspend fun row(id: String): ImportRow? {
        val item = dao.item(id)?.takeIf { it.status == ImportStatus.PENDING } ?: return null
        val items = item.pairId?.let { dao.byPair(it) }?.takeIf { it.size == 2 } ?: listOf(item)
        return group(items).firstOrNull()
    }

    override suspend fun add(packageName: String, postedAt: Instant, rawText: String, candidate: ImportCandidate, walletId: String?): Boolean =
        db.withTransaction {
            val now = Instant.now(clock)
            val kind = if (candidate.direction == Direction.IN) "INCOME" else "EXPENSE"
            val category = candidate.counterparty?.let { db.ledgerDao().lastCategoryForNote(it, kind) }
            val item = ImportItemEntity(
                id = newId(), fingerprint = fingerprint(packageName, candidate, rawText, postedAt), packageName = packageName,
                postedAt = postedAt, amount = candidate.amount, direction = candidate.direction, counterparty = candidate.counterparty,
                walletId = walletId, categoryId = category, rawText = rawText, createdAt = now, updatedAt = now,
            )
            if (dao.insert(item) < 0) return@withTransaction false
            pairUp(now)
            true
        }

    override suspend fun addSample(packageName: String, postedAt: Instant, rawText: String, reason: String) = db.withTransaction {
        dao.insertSample(UnparsedSampleEntity(newId(), packageName, postedAt, rawText, reason))
        dao.trimSamples(UnparsedSampleEntity.KEEP)
    }

    /** Marks the items saved; returns how many were still pending (0 means they were already handled). */
    suspend fun markSaved(ids: List<String>, transactionId: String): Int = dao.finish(ids, ImportStatus.SAVED, transactionId, Instant.now(clock))

    suspend fun discard(id: String) {
        val row = row(id) ?: return
        dao.finish(row.ids, ImportStatus.DISCARDED, null, Instant.now(clock))
    }

    /** Turns a paired transfer row back into two separate items. */
    suspend fun split(id: String) = db.withTransaction {
        val row = row(id) ?: return@withTransaction
        val now = Instant.now(clock)
        row.ids.mapNotNull { dao.item(it) }.forEach { dao.update(it.copy(pairId = null, updatedAt = now)) }
    }

    /** Saves every row that already has a wallet (and a category unless it is a transfer). Returns how many were saved. */
    suspend fun saveAllReady(): Int {
        var saved = 0
        for (row in group(dao.pending())) {
            val wallet = row.walletId ?: continue
            if (!row.isTransfer && row.categoryId == null) continue
            val lines = when {
                row.isTransfer -> listOf(LineDraft(wallet, null, -row.amount), LineDraft(row.toWalletId ?: continue, null, row.amount))
                row.direction == Direction.IN -> listOf(LineDraft(wallet, row.categoryId, row.amount))
                else -> listOf(LineDraft(wallet, row.categoryId, -row.amount))
            }
            val type = when {
                row.isTransfer -> TxType.TRANSFER
                row.direction == Direction.IN -> TxType.INCOME
                else -> TxType.EXPENSE
            }
            try {
                val txId = ledger.save(TxDraft(type, row.postedAt.atZone(clock.zone).toLocalDate(), lines, row.counterparty, TxSource.IMPORT))
                if (markSaved(row.ids, txId) > 0) saved++
            } catch (_: LedgerException) {
                // A deleted wallet or similar: leave the row for the user to fix by hand.
            }
        }
        return saved
    }

    /** Deletes finished items after 30 days and expires pending ones after 60 days. */
    suspend fun cleanup() {
        val now = Instant.now(clock)
        dao.deleteFinishedBefore(now.minus(Duration.ofDays(FINISHED_DAYS)))
        dao.expirePendingBefore(now.minus(Duration.ofDays(PENDING_DAYS)), now)
    }

    private suspend fun pairUp(now: Instant) {
        val unpaired = dao.pending().filter { it.pairId == null }
        val byId = unpaired.associateBy { it.id }
        val pairs = TransferMatcher.pairs(unpaired.map { MatchItem(it.id, it.direction, it.amount, it.postedAt, it.walletId) })
        for ((out, inn) in pairs) {
            val pairId = newId()
            listOf(out.id, inn.id).forEach { dao.update(byId.getValue(it).copy(pairId = pairId, categoryId = null, updatedAt = now)) }
        }
    }

    private fun group(items: List<ImportItemEntity>): List<ImportRow> {
        val rows = mutableListOf<ImportRow>()
        val used = mutableSetOf<String>()
        for (item in items) {
            if (item.id in used) continue
            val partner = item.pairId?.let { p -> items.firstOrNull { it.pairId == p && it.id != item.id } }
            if (partner != null && partner.direction != item.direction) {
                val (out, inn) = if (item.direction == Direction.OUT) item to partner else partner to item
                used += item.id; used += partner.id
                rows += ImportRow(
                    id = out.id, ids = listOf(out.id, inn.id), direction = Direction.OUT, amount = out.amount,
                    counterparty = out.counterparty ?: inn.counterparty, walletId = out.walletId, toWalletId = inn.walletId,
                    categoryId = null, postedAt = minOf(out.postedAt, inn.postedAt), isTransfer = true,
                )
            } else {
                used += item.id
                rows += ImportRow(item.id, listOf(item.id), item.direction, item.amount, item.counterparty, item.walletId, null, item.categoryId, item.postedAt, false)
            }
        }
        return rows.sortedByDescending { it.postedAt }
    }

    companion object {
        const val FINISHED_DAYS = 30L
        const val PENDING_DAYS = 60L

        fun fingerprint(packageName: String, c: ImportCandidate, rawText: String, postedAt: Instant): String {
            val minute = postedAt.truncatedTo(ChronoUnit.MINUTES).toEpochMilli()
            val bytes = MessageDigest.getInstance("SHA-256").digest("$packageName|${c.amount}|${c.direction}|$rawText|$minute".toByteArray())
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}

package id.famos.app.core.data

import androidx.room.withTransaction
import id.famos.app.core.db.CategoryEntity
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.LedgerSeed
import id.famos.app.core.db.TransactionEntity
import id.famos.app.core.db.TransactionLineEntity
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.db.newId
import id.famos.app.core.domain.CategoryKind
import id.famos.app.core.domain.LedgerRules
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.MonthSummary
import id.famos.app.core.domain.TxSource
import id.famos.app.core.domain.TxType
import id.famos.app.core.sync.NoSync
import id.famos.app.core.sync.SyncSink
import id.famos.app.core.sync.SyncedWrites
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class LedgerException(message: String) : Exception(message)

/** A transaction to save; [id] null creates a new one. Amounts in [lines] are signed. */
data class TxDraft(
    val type: TxType,
    val date: LocalDate,
    val lines: List<LineDraft>,
    val note: String? = null,
    val source: TxSource = TxSource.MANUAL,
    val id: String? = null,
)

/** The only writer of the ledger: checks [LedgerRules], keeps lines in step with their header. */
class LedgerRepository(private val db: FamosDatabase, private val clock: Clock, sync: SyncSink = NoSync) {
    private val dao = db.ledgerDao()
    private val writes = SyncedWrites(db, sync)

    fun today(): LocalDate = LocalDate.now(clock)

    fun observeBalances() = dao.observeBalances(today())
    fun observeActiveWallets() = dao.observeActiveWallets()
    fun observeCategories() = dao.observeCategories()
    fun observeTransaction(id: String) = dao.observeTransaction(id)
    fun observeLines(id: String) = dao.observeLines(id)
    fun pagedRows(month: YearMonth) = dao.pagedRows(month.atDay(1), month.atEndOfMonth())
    fun pagedRowsForWallet(walletId: String) = dao.pagedRowsForWallet(walletId)
    fun pagedRowsForCategory(categoryId: String, month: YearMonth) = dao.pagedRowsForCategory(categoryId, month.atDay(1), month.atEndOfMonth())
    fun observeDayNets(month: YearMonth) = dao.observeDayNets(month.atDay(1), month.atEndOfMonth())
    fun observeCategoryTotals(month: YearMonth) = dao.observeCategoryTotals(month.atDay(1), month.atEndOfMonth())

    /** Income and expense (both positive) per month for the last [months] months, oldest first. */
    fun observeMonths(months: Int): Flow<List<Pair<YearMonth, MonthSummary>>> {
        val current = YearMonth.from(today())
        val first = current.minusMonths((months - 1).toLong())
        return dao.observeMonthTotals(first.atDay(1), current.atEndOfMonth()).map { totals ->
            (0 until months).map { i ->
                val m = first.plusMonths(i.toLong())
                val inMonth = totals.filter { it.month == m.toString() }
                m to MonthSummary(
                    income = inMonth.filter { it.kind == CategoryKind.INCOME }.sumOf { it.total },
                    expense = -inMonth.filter { it.kind == CategoryKind.EXPENSE }.sumOf { it.total },
                )
            }
        }
    }

    fun observeMonth(month: YearMonth): Flow<MonthSummary> =
        dao.observeMonthTotals(month.atDay(1), month.atEndOfMonth()).map { totals ->
            MonthSummary(
                income = totals.filter { it.kind == CategoryKind.INCOME }.sumOf { it.total },
                expense = -totals.filter { it.kind == CategoryKind.EXPENSE }.sumOf { it.total },
            )
        }

    suspend fun lastUsedWalletId(): String = dao.lastUsedWalletId() ?: LedgerSeed.MAIN_WALLET

    suspend fun categoryIdsByUse(kind: CategoryKind): List<String> = dao.categoryIdsByUse(kind.name, today().minusDays(90))

    suspend fun transaction(id: String) = dao.transaction(id)
    suspend fun lines(id: String) = dao.lines(id)

    /** Saves a new or edited transaction. Throws [LedgerException] when the rules are broken. */
    suspend fun save(draft: TxDraft): String = db.withTransaction {
        val kinds = dao.allCategories().associate { it.id to it.kind }
        LedgerRules.validate(draft.type, draft.lines, kinds)?.let { throw LedgerException(it) }
        draft.lines.forEach { line ->
            val wallet = dao.wallet(line.walletId)
            if (wallet == null || wallet.deletedAt != null) throw LedgerException("Dompet tidak ditemukan")
        }
        val now = Instant.now(clock)
        val existing = draft.id?.let { dao.transaction(it) }
        val header = TransactionEntity(
            id = draft.id ?: newId(),
            type = draft.type,
            date = draft.date,
            note = draft.note?.trim()?.ifBlank { null },
            source = existing?.source ?: draft.source,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        val lines = draft.lines.map {
            TransactionLineEntity(id = newId(), transactionId = header.id, walletId = it.walletId, categoryId = it.categoryId, amount = it.amount, memo = it.memo, date = header.date)
        }
        writes.transaction(header, lines)
        // A linked payment/service/refill keeps showing the amount actually spent.
        db.recordDao().byTransaction(header.id)?.let { record ->
            val spent = -lines.sumOf { it.amount }
            if (record.amount != spent || record.doneAt != header.date) writes.record(record.copy(amount = spent, doneAt = header.date, updatedAt = now))
        }
        header.id
    }

    /** Soft-deletes a manual transaction. Linked ones are deleted through their record (see RecordRepository). */
    suspend fun delete(id: String) = db.withTransaction {
        val tx = dao.transaction(id) ?: return@withTransaction
        if (tx.deletedAt != null) return@withTransaction
        val now = Instant.now(clock)
        writes.transaction(tx.copy(deletedAt = now, updatedAt = now), dao.lines(id))
    }

    /** Creates the expense for a paid bill / finished service / refill. Call inside the caller's Room transaction. */
    suspend fun createLinkedExpense(source: TxSource, systemKey: String, walletId: String, amount: Long, date: LocalDate): String {
        val category = dao.categoryBySystemKey(systemKey) ?: throw LedgerException("Kategori $systemKey tidak ada")
        return save(TxDraft(TxType.EXPENSE, date, listOf(LineDraft(walletId, category.id, -amount)), source = source))
    }

    /** Records an adjustment so the wallet shows [actual] today. Returns the difference (0 = nothing to do). */
    suspend fun adjustBalance(walletId: String, actual: Long, note: String? = null): Long {
        val diff = actual - dao.balance(walletId, today())
        if (diff == 0L) return 0
        val category = dao.categoryBySystemKey("ADJUSTMENT") ?: throw LedgerException("Kategori penyesuaian tidak ada")
        save(TxDraft(TxType.ADJUSTMENT, today(), listOf(LineDraft(walletId, category.id, diff)), note ?: "Penyesuaian saldo"))
        return diff
    }

    suspend fun balance(walletId: String) = dao.balance(walletId, today())

    suspend fun saveWallet(wallet: WalletEntity) {
        if (wallet.name.isBlank()) throw LedgerException("Nama dompet wajib diisi")
        val existing = dao.wallet(wallet.id)
        val now = Instant.now(clock)
        writes.wallet(wallet.copy(name = wallet.name.trim(), createdAt = existing?.createdAt ?: now, updatedAt = now))
    }

    /** Wallets with history are archived (hidden from pickers, history kept); empty ones are deleted. */
    suspend fun removeWallet(id: String): Boolean {
        if (id == LedgerSeed.MAIN_WALLET) throw LedgerException("Dompet Utama tidak bisa dihapus")
        val wallet = dao.wallet(id) ?: return false
        val now = Instant.now(clock)
        val hasHistory = dao.lineCountForWallet(id) > 0
        writes.wallet(if (hasHistory) wallet.copy(archived = true, updatedAt = now) else wallet.copy(deletedAt = now, updatedAt = now))
        return hasHistory
    }

    suspend fun saveCategory(category: CategoryEntity) {
        if (category.name.isBlank()) throw LedgerException("Nama kategori wajib diisi")
        val existing = dao.category(category.id)
        if (existing?.systemKey != null && category.hidden) throw LedgerException("Kategori bawaan tidak bisa disembunyikan")
        val now = Instant.now(clock)
        writes.category(
            category.copy(
                name = category.name.trim(),
                systemKey = existing?.systemKey ?: category.systemKey,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            ),
        )
    }
}

package id.famos.app.core.data

import androidx.room.withTransaction
import id.famos.app.core.db.BudgetLimitEntity
import id.famos.app.core.db.CategoryEntity
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.domain.BudgetCalculator
import id.famos.app.core.domain.BudgetStatus
import id.famos.app.core.domain.CategoryKind
import id.famos.app.core.sync.NoSync
import id.famos.app.core.sync.SyncSink
import id.famos.app.core.sync.SyncedWrites
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

data class BudgetRow(val category: CategoryEntity, val status: BudgetStatus)

/** Budgets per expense category: versioned limits, joined with ledger spending for a month. */
class BudgetRepository(private val db: FamosDatabase, private val clock: Clock, sync: SyncSink = NoSync) {
    private val dao = db.budgetDao()
    private val ledger = db.ledgerDao()
    private val writes = SyncedWrites(db, sync)

    fun today(): LocalDate = LocalDate.now(clock)

    /** Budgeted categories for [month] with their status, sorted most critical first. */
    fun observeMonth(month: YearMonth): Flow<List<BudgetRow>> = combine(
        dao.observeLimits(month.toString()),
        ledger.observeCategoryTotals(month.atDay(1), month.atEndOfMonth()),
        ledger.observeCategories(),
    ) { limits, totals, categories ->
        val spent = totals.associate { it.categoryId to -it.total }
        val byId = categories.associateBy { it.id }
        limits.mapNotNull { l ->
            val cat = byId[l.categoryId] ?: return@mapNotNull null
            BudgetRow(cat, BudgetCalculator.status(l.amount, (spent[l.categoryId] ?: 0L).coerceAtLeast(0), month, today()))
        }.sortedWith(compareBy({ -it.status.level.ordinal }, { if (it.status.ahead) 0 else 1 }, { -it.status.percent }, { it.category.name }))
    }

    suspend fun limitFor(categoryId: String, month: YearMonth): Long =
        dao.limits(month.toString()).firstOrNull { it.categoryId == categoryId }?.amount ?: 0L

    suspend fun spentFor(categoryId: String, month: YearMonth): Long =
        ledger.monthCategoryTotals(month.atDay(1), month.atEndOfMonth()).firstOrNull { it.categoryId == categoryId }?.let { -it.total } ?: 0L

    /**
     * Sets the limit from [month] on, or only for [month]. Setting the default also removes a
     * one-month exception for that month so the new value is what the user sees.
     */
    suspend fun setLimit(categoryId: String, month: YearMonth, amount: Long, onlyThisMonth: Boolean) = db.withTransaction {
        val category = ledger.category(categoryId) ?: throw LedgerException("Kategori tidak ditemukan")
        if (category.kind != CategoryKind.EXPENSE) throw LedgerException("Anggaran hanya untuk kategori pengeluaran")
        if (amount < 0) throw LedgerException("Nominal tidak valid")
        val key = month.toString()
        val now = Instant.now(clock)
        val id = BudgetLimitEntity.idFor(categoryId, key, onlyThisMonth)
        val existing = dao.get(id)
        writes.budget(
            BudgetLimitEntity(
                id = id, categoryId = categoryId, amount = amount, fromMonth = key, onlyThisMonth = onlyThisMonth,
                createdAt = existing?.createdAt ?: now, updatedAt = now,
            ),
        )
        if (!onlyThisMonth) {
            dao.get(BudgetLimitEntity.idFor(categoryId, key, true))?.takeIf { it.deletedAt == null }?.let {
                writes.budget(it.copy(deletedAt = now, updatedAt = now))
            }
        }
    }

    /** No budget for the category from [month] on; earlier months keep theirs. */
    suspend fun removeLimit(categoryId: String, month: YearMonth) = setLimit(categoryId, month, 0, onlyThisMonth = false)

    /** Average spend of the 3 complete months before [month], or null without enough data. */
    suspend fun suggestion(categoryId: String, month: YearMonth): Long? {
        val from = month.minusMonths(3)
        val totals = ledger.monthCategoryTotals(from.atDay(1), month.minusMonths(1).atEndOfMonth())
            .filter { it.categoryId == categoryId }.associate { it.month to -it.total }
        val months = (3 downTo 1).map { totals[month.minusMonths(it.toLong()).toString()] ?: 0L }
        if (months.count { it > 0 } < 3) return null
        return BudgetCalculator.suggestion(months)
    }
}

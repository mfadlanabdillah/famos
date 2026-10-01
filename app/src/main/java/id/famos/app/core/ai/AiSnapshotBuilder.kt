package id.famos.app.core.ai

import id.famos.app.core.data.AssetRepository
import id.famos.app.core.data.BillRepository
import id.famos.app.core.data.StockRepository
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.domain.CategoryKind
import id.famos.app.core.domain.ExpenseCalculator
import id.famos.app.core.domain.IntervalSource
import id.famos.app.core.time.daysBetween
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.LocalDate

class AiSnapshotBuilder(
    private val db: FamosDatabase,
    private val assets: AssetRepository,
    private val bills: BillRepository,
    private val stock: StockRepository,
    private val clock: Clock,
) {
    suspend fun build(): AiSnapshot {
        val today = LocalDate.now(clock)
        val since = today.minusMonths(12)
        val records = db.recordDao().observeActive().first().filter { it.doneAt >= since }
        val byRef = records.groupBy { it.refId }

        val billSnaps = db.billDao().active().map { b ->
            BillSnap(
                name = b.name,
                amount = b.amount,
                intervalMonths = b.intervalMonths,
                nextDue = bills.activeDue(b).toString(),
                payments = byRef[b.id].orEmpty().sortedBy { it.doneAt }.map {
                    PaymentSnap(it.doneAt.toString(), it.periodDueDate.toString(), it.amount, maxOf(0, daysBetween(it.periodDueDate, it.doneAt)))
                },
            )
        }
        val assetSnaps = db.assetDao().active().map { a ->
            AssetSnap(
                name = a.name,
                type = a.type.name,
                intervalMonths = a.intervalMonths,
                intervalKm = a.intervalKm,
                currentKm = a.currentKm,
                nextService = assets.dueDate(a).toString(),
                services = byRef[a.id].orEmpty().sortedBy { it.doneAt }.map { ServiceSnap(it.doneAt.toString(), it.amount, it.km) },
            )
        }
        val stockSnaps = db.stockDao().active().map { s ->
            val status = stock.status(s)
            StockSnap(
                name = s.name,
                estimateDays = s.estimateDays,
                intervalDays = status.intervalDays,
                intervalFromHistory = status.source == IntervalSource.HISTORY,
                estimatedEmpty = status.effectiveDue.toString(),
                refills = byRef[s.id].orEmpty().sortedBy { it.doneAt }.map { RefillSnap(it.doneAt.toString(), it.amount) },
            )
        }
        val activeIds = (db.billDao().active().map { it.id } + db.assetDao().active().map { it.id } + db.stockDao().active().map { it.id }).toSet()
        return AiSnapshot(
            today.toString(), billSnaps, assetSnaps, stockSnaps, monthlyTotals(records.filter { it.refId in activeIds }, today),
            wallets = walletSnaps(today), finance = finance(today), budgets = budgetSnaps(today),
        )
    }

    suspend fun buildJson(): String = SnapshotJson.encodeToString(AiSnapshot.serializer(), build())

    private suspend fun walletSnaps(today: LocalDate): List<WalletSnap> =
        db.ledgerDao().observeBalances(today).first().filter { !it.wallet.archived }
            .map { WalletSnap(it.wallet.name, it.wallet.type.name, it.balance) }

    private suspend fun budgetSnaps(today: LocalDate): List<BudgetSnap> {
        val repo = id.famos.app.core.data.BudgetRepository(db, clock)
        val current = java.time.YearMonth.from(today)
        return (2 downTo 0).flatMap { back ->
            val m = current.minusMonths(back.toLong())
            repo.observeMonth(m).first().map { BudgetSnap(m.toString(), it.category.name, it.status.limit, it.status.spent) }
        }
    }

    private suspend fun finance(today: LocalDate): List<FinanceMonth> {
        val dao = db.ledgerDao()
        val from = java.time.YearMonth.from(today).minusMonths(11).atDay(1)
        val categories = dao.allCategories().associateBy { it.id }
        return dao.monthCategoryTotals(from, today).groupBy { it.month }.toSortedMap().map { (month, rows) ->
            val kinds = rows.map { categories[it.categoryId]?.kind to it.total }
            FinanceMonth(
                month = month,
                income = kinds.filter { it.first == CategoryKind.INCOME }.sumOf { it.second },
                expense = -kinds.filter { it.first == CategoryKind.EXPENSE }.sumOf { it.second },
                byCategory = rows.associate { (categories[it.categoryId]?.name ?: "Lainnya") to kotlin.math.abs(it.total) },
            )
        }
    }

    private fun monthlyTotals(records: List<RecordEntity>, today: LocalDate): List<MonthTotal> =
        ExpenseCalculator.monthly(records, 12, today).map { MonthTotal(it.month.toString(), it.bills, it.services, it.stock) }

    private companion object {
        val SnapshotJson = Json { encodeDefaults = true; explicitNulls = false }
    }
}

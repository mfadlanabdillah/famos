package id.famos.app.core.ai

import id.famos.app.core.data.AssetRepository
import id.famos.app.core.data.BillRepository
import id.famos.app.core.data.StockRepository
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.domain.IntervalSource
import id.famos.app.core.domain.RefType
import id.famos.app.core.time.daysBetween
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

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
        return AiSnapshot(today.toString(), billSnaps, assetSnaps, stockSnaps, monthlyTotals(records.filter { it.refId in activeIds }, today))
    }

    suspend fun buildJson(): String = SnapshotJson.encodeToString(AiSnapshot.serializer(), build())

    private fun monthlyTotals(records: List<RecordEntity>, today: LocalDate): List<MonthTotal> {
        val current = YearMonth.from(today)
        return (11 downTo 0).map { back ->
            val month = current.minusMonths(back.toLong())
            val inMonth = records.filter { YearMonth.from(it.doneAt) == month }
            fun sum(type: RefType) = inMonth.filter { it.refType == type }.sumOf { it.amount ?: 0L }
            MonthTotal(month.toString(), sum(RefType.BILL), sum(RefType.ASSET), sum(RefType.STOCK))
        }
    }

    private companion object {
        val SnapshotJson = Json { encodeDefaults = true; explicitNulls = false }
    }
}

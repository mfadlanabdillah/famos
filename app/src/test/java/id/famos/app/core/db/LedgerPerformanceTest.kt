package id.famos.app.core.db

import androidx.room.withTransaction
import id.famos.app.core.domain.TxType
import id.famos.app.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import kotlin.system.measureTimeMillis

/** Spec target: Keuangan opens in under 300 ms with 10,000 transactions (balances + month summary + first page). */
@RunWith(RobolectricTestRunner::class)
class LedgerPerformanceTest {
    private lateinit var db: FamosDatabase
    private val today = LocalDate.of(2026, 9, 30)

    @Before fun setUp() { db = inMemoryDb() }
    @After fun tearDown() = db.close()

    @Test fun tenThousandTransactions() = runTest {
        val dao = db.ledgerDao()
        val cats = listOf("cat-food", "cat-groceries", "cat-transport", "cat-health")
        db.withTransaction {
            val txs = ArrayList<TransactionEntity>()
            val lines = ArrayList<TransactionLineEntity>()
            repeat(10_000) { i ->
                val date = today.minusDays((i % 730).toLong())
                val id = "t$i"
                val income = i % 25 == 0
                txs += TransactionEntity(id, if (income) TxType.INCOME else TxType.EXPENSE, date, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
                lines += TransactionLineEntity("l$i", id, "wallet-main", if (income) "cat-salary" else cats[i % cats.size], if (income) 5_000_000 else -(10_000L + i % 90_000), date = date)
            }
            dao.insertTransactions(txs)
            dao.insertLines(lines)
        }
        // Warm up the connection and statement cache, as the app does on first screen.
        dao.observeBalances(today).first()

        var firstPage = emptyList<TransactionRow>()
        val ms = measureTimeMillis {
            dao.observeBalances(today).first()
            dao.monthTotals(today.withDayOfMonth(1), today)
            firstPage = dao.rows(today.withDayOfMonth(1), today, 40)
        }
        println("LEDGER_PERF ms=$ms")
        assertEquals(40, firstPage.size)
        assertTrue("took $ms ms", ms < 300)

        // Monthly report spec target: under 150 ms (numbers, budgets, notes) plus the category detail top list.
        val clock = id.famos.app.testutil.fixedClock(today)
        val budgets = id.famos.app.core.data.BudgetRepository(db, clock)
        val reports = id.famos.app.core.data.ReportRepository(db, clock, budgets)
        val month = java.time.YearMonth.from(today).minusMonths(1)
        budgets.setLimit("cat-food", month, 2_000_000, false)
        reports.observe(month.minusMonths(1)).first()
        val reportMs = measureTimeMillis {
            reports.observe(month).first()
            dao.topRowsForCategory("cat-food", month.atDay(1), month.atEndOfMonth(), 5)
        }
        println("REPORT_PERF ms=$reportMs")
        assertTrue("report took $reportMs ms", reportMs < 150)
    }
}

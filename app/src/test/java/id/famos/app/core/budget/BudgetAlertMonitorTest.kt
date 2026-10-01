package id.famos.app.core.budget

import id.famos.app.core.data.BudgetRepository
import id.famos.app.core.data.BudgetRow
import id.famos.app.core.data.LedgerRepository
import id.famos.app.core.data.TxDraft
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxType
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
class BudgetAlertMonitorTest {
    private lateinit var db: FamosDatabase
    private val today = LocalDate.of(2026, 10, 10)
    private val clock = fixedClock(today)
    private val oct = YearMonth.of(2026, 10)
    private val sent = mutableListOf<Pair<String, Int>>()
    private lateinit var budgets: BudgetRepository
    private lateinit var ledger: LedgerRepository
    private lateinit var monitor: BudgetAlertMonitor

    @Before fun setUp() {
        db = inMemoryDb()
        budgets = BudgetRepository(db, clock)
        ledger = LedgerRepository(db, clock)
        monitor = BudgetAlertMonitor(db, budgets, { row: BudgetRow, threshold: Int, _: Int -> sent += row.category.id to threshold }, clock)
    }

    @After fun tearDown() = db.close()

    private suspend fun spend(amount: Long, cat: String = "cat-food") =
        ledger.save(TxDraft(TxType.EXPENSE, today, listOf(LineDraft("wallet-main", cat, -amount))))

    private suspend fun check() = monitor.check(budgets.observeMonth(oct).first(), oct)

    @Test fun oncePerThresholdAndRearmedAfterRaise() = runTest {
        budgets.setLimit("cat-food", oct, 1_000_000, false)
        spend(500_000); check()
        assertEquals(emptyList<Pair<String, Int>>(), sent)
        spend(320_000); check(); check()
        assertEquals(listOf("cat-food" to 80), sent)
        spend(200_000); check()
        assertEquals(listOf("cat-food" to 80, "cat-food" to 100), sent)

        budgets.setLimit("cat-food", oct, 2_000_000, false); check()
        assertEquals(2, sent.size)
        spend(600_000); check()
        assertEquals("cat-food" to 80, sent.last())
        assertEquals(3, sent.size)
    }

    @Test fun jumpStraightOverOnlyNotifiesHighest() = runTest {
        budgets.setLimit("cat-fun", oct, 500_000, false)
        spend(550_000, "cat-fun"); check(); check()
        assertEquals(listOf("cat-fun" to 100), sent)
    }
}

package id.famos.app.core.data

import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.domain.BudgetLevel
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxType
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
class BudgetRepositoryTest {
    private lateinit var db: FamosDatabase
    private val today = LocalDate.of(2026, 10, 10)
    private val clock = fixedClock(today)
    private lateinit var budgets: BudgetRepository
    private lateinit var ledger: LedgerRepository
    private val oct = YearMonth.of(2026, 10)
    private val sep = YearMonth.of(2026, 9)

    @Before fun setUp() {
        db = inMemoryDb()
        budgets = BudgetRepository(db, clock)
        ledger = LedgerRepository(db, clock)
    }

    @After fun tearDown() = db.close()

    private suspend fun spend(date: LocalDate, vararg lines: Pair<String, Long>) =
        ledger.save(TxDraft(TxType.EXPENSE, date, lines.map { LineDraft("wallet-main", it.first, -it.second) }))

    @Test fun versionsKeepPastMonths() = runTest {
        budgets.setLimit("cat-food", sep, 1_500_000, onlyThisMonth = false)
        budgets.setLimit("cat-food", oct, 2_000_000, onlyThisMonth = false)
        assertEquals(1_500_000L, budgets.limitFor("cat-food", sep))
        assertEquals(2_000_000L, budgets.limitFor("cat-food", oct))
        assertEquals(2_000_000L, budgets.limitFor("cat-food", oct.plusMonths(3)))
        assertEquals(0L, budgets.limitFor("cat-food", sep.minusMonths(1)))
    }

    @Test fun exceptionOnlyForThatMonthAndDefaultOverridesIt() = runTest {
        budgets.setLimit("cat-food", oct, 2_000_000, onlyThisMonth = false)
        budgets.setLimit("cat-food", oct.plusMonths(2), 3_000_000, onlyThisMonth = true)
        assertEquals(3_000_000L, budgets.limitFor("cat-food", oct.plusMonths(2)))
        assertEquals(2_000_000L, budgets.limitFor("cat-food", oct.plusMonths(3)))
        budgets.setLimit("cat-food", oct.plusMonths(2), 2_500_000, onlyThisMonth = false)
        assertEquals(2_500_000L, budgets.limitFor("cat-food", oct.plusMonths(2)))
    }

    @Test fun removalIsVersioned() = runTest {
        budgets.setLimit("cat-fun", sep, 500_000, onlyThisMonth = false)
        budgets.removeLimit("cat-fun", oct)
        assertEquals(500_000L, budgets.limitFor("cat-fun", sep))
        assertEquals(0L, budgets.limitFor("cat-fun", oct))
        assertTrue(budgets.observeMonth(oct).first().none { it.category.id == "cat-fun" })
    }

    @Test fun statusUsesLedgerSpendingIncludingSplitsSortedByUrgency() = runTest {
        budgets.setLimit("cat-food", oct, 2_000_000, onlyThisMonth = false)
        budgets.setLimit("cat-fun", oct, 500_000, onlyThisMonth = false)
        budgets.setLimit("cat-transport", oct, 600_000, onlyThisMonth = false)
        spend(today, "cat-food" to 1_500_000, "cat-groceries" to 99_000)
        spend(today.minusDays(1), "cat-food" to 140_000)
        spend(today, "cat-fun" to 550_000)
        spend(today, "cat-transport" to 150_000)
        spend(sep.atDay(20), "cat-food" to 999_000)
        val rows = budgets.observeMonth(oct).first()
        assertEquals(listOf("cat-fun", "cat-food", "cat-transport"), rows.map { it.category.id })
        assertEquals(BudgetLevel.OVER, rows[0].status.level)
        assertEquals(1_640_000L, rows[1].status.spent)
        assertEquals(BudgetLevel.WARN, rows[1].status.level)
        assertTrue(rows[1].status.ahead)
        assertEquals(BudgetLevel.OK, rows[2].status.level)
        assertEquals(1_640_000L, budgets.spentFor("cat-food", oct))
    }

    @Test fun suggestionNeedsThreeMonths() = runTest {
        spend(LocalDate.of(2026, 8, 5), "cat-food" to 1_900_000)
        spend(LocalDate.of(2026, 9, 5), "cat-food" to 1_943_000)
        assertNull(budgets.suggestion("cat-food", oct))
        spend(LocalDate.of(2026, 7, 5), "cat-food" to 1_700_000)
        assertEquals(1_850_000L, budgets.suggestion("cat-food", oct))
    }

    @Test fun incomeCategoryRejected() = runTest {
        val e = runCatching { budgets.setLimit("cat-salary", oct, 1, false) }.exceptionOrNull()
        assertEquals("Anggaran hanya untuk kategori pengeluaran", e!!.message)
    }
}

package id.famos.app.core.db

import id.famos.app.core.domain.CategoryKind
import id.famos.app.core.domain.TxType
import id.famos.app.core.domain.WalletType
import id.famos.app.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class LedgerDaoTest {
    private lateinit var db: FamosDatabase
    private val t = Instant.EPOCH
    private val today = LocalDate.of(2026, 9, 30)

    @Before fun setUp() { db = inMemoryDb() }
    @After fun tearDown() = db.close()

    private suspend fun tx(id: String, type: TxType, date: LocalDate, vararg lines: Triple<String, String?, Long>, deleted: Boolean = false) {
        val del = if (deleted) t else null
        db.ledgerDao().upsertTransaction(TransactionEntity(id, type, date, createdAt = t, updatedAt = t, deletedAt = del))
        db.ledgerDao().insertLines(lines.mapIndexed { i, (w, c, a) -> TransactionLineEntity("$id-$i", id, w, c, a, date = date, deletedAt = del) })
    }

    @Test fun seedAndBalances() = runTest {
        val dao = db.ledgerDao()
        assertEquals(12, dao.allCategories().size)
        dao.upsertWallet(WalletEntity("bca", "BCA", WalletType.BANK, "🏦", 1_000_000, today.minusMonths(2), createdAt = t, updatedAt = t))
        tx("salary", TxType.INCOME, today.minusDays(2), Triple("bca", "cat-salary", 12_500_000))
        tx("lunch", TxType.EXPENSE, today, Triple("bca", "cat-food", -45_000))
        tx("atm", TxType.TRANSFER, today.minusDays(1), Triple("bca", null, -500_000), Triple("wallet-main", null, 500_000))
        tx("future", TxType.EXPENSE, today.plusDays(3), Triple("bca", "cat-bills", -300_000))
        tx("deleted", TxType.EXPENSE, today, Triple("bca", "cat-food", -999), deleted = true)

        val balances = dao.observeBalances(today).first().associate { it.wallet.id to it.balance }
        assertEquals(1_000_000L + 12_500_000 - 45_000 - 500_000, balances.getValue("bca"))
        assertEquals(500_000L, balances.getValue("wallet-main"))
        assertEquals(balances.values.sum(), 1_000_000L + 12_500_000 - 45_000)
    }

    @Test fun monthTotalsExcludeTransfersAndAdjustments() = runTest {
        val dao = db.ledgerDao()
        tx("s", TxType.INCOME, today, Triple("wallet-main", "cat-salary", 10_000))
        tx("e1", TxType.EXPENSE, today, Triple("wallet-main", "cat-food", -2_000), Triple("wallet-main", "cat-groceries", -1_000))
        tx("e2", TxType.EXPENSE, today.minusMonths(1), Triple("wallet-main", "cat-food", -500))
        tx("x", TxType.TRANSFER, today, Triple("wallet-main", null, -100), Triple("bca", null, 100))
        tx("adj", TxType.ADJUSTMENT, today, Triple("wallet-main", "cat-adjustment", -7_000))
        val totals = dao.monthTotals(today.minusMonths(1).withDayOfMonth(1), today)
        val sep = totals.filter { it.month == "2026-09" }.associate { it.kind to it.total }
        assertEquals(mapOf(CategoryKind.INCOME to 10_000L, CategoryKind.EXPENSE to -3_000L), sep)
        assertEquals(-500L, totals.single { it.month == "2026-08" }.total)
        val cats = dao.observeCategoryTotals(today.withDayOfMonth(1), today).first().associate { it.categoryId to it.total }
        assertEquals(mapOf("cat-salary" to 10_000L, "cat-food" to -2_000L, "cat-groceries" to -1_000L), cats)
        val rows = dao.rows(today.withDayOfMonth(1), today, 50).associateBy { it.tx.id }
        assertEquals(3_000L, rows.getValue("e1").outTotal)
        assertEquals(2, rows.getValue("e1").lineCount)
        assertEquals("cat-food", rows.getValue("e1").categoryId)
        assertEquals("wallet-main", rows.getValue("x").fromWalletId)
        assertEquals("bca", rows.getValue("x").toWalletId)
        assertEquals(100L, rows.getValue("x").inTotal)
    }
}

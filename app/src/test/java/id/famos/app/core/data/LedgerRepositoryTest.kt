package id.famos.app.core.data

import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.LedgerSeed
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxType
import id.famos.app.core.domain.WalletType
import id.famos.app.testutil.bill
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import id.famos.app.testutil.stockItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
class LedgerRepositoryTest {
    private lateinit var db: FamosDatabase
    private val today = LocalDate.of(2026, 9, 30)
    private val clock = fixedClock(today)
    private lateinit var ledger: LedgerRepository
    private lateinit var bills: BillRepository
    private lateinit var stock: StockRepository
    private lateinit var records: RecordRepository
    private val main = LedgerSeed.MAIN_WALLET

    @Before fun setUp() = runTest {
        db = inMemoryDb()
        ledger = LedgerRepository(db, clock)
        bills = BillRepository(db, clock)
        stock = StockRepository(db, clock)
        records = RecordRepository(db, clock, stock)
        ledger.saveWallet(WalletEntity("bca", "BCA", WalletType.BANK, "🏦", 1_000_000, today.minusMonths(1), createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH))
    }

    @After fun tearDown() = db.close()

    private suspend fun balances() = ledger.observeBalances().first().associate { it.wallet.id to it.balance }

    @Test fun incomeExpenseTransferAndTotals() = runTest {
        ledger.save(TxDraft(TxType.INCOME, today, listOf(LineDraft("bca", "cat-salary", 12_500_000))))
        ledger.save(TxDraft(TxType.EXPENSE, today, listOf(LineDraft("bca", "cat-food", -200_000), LineDraft("bca", "cat-groceries", -100_000))))
        val before = balances().values.sum()
        ledger.save(TxDraft(TxType.TRANSFER, today, listOf(LineDraft("bca", null, -500_000), LineDraft(main, null, 500_000))))
        assertEquals(before, balances().values.sum())
        assertEquals(1_000_000L + 12_500_000 - 300_000 - 500_000, balances().getValue("bca"))
        assertEquals(500_000L, balances().getValue(main))
        val sep = ledger.observeMonths(1).first().single().second
        assertEquals(12_500_000L, sep.income)
        assertEquals(300_000L, sep.expense)
    }

    @Test fun rulesEnforced() = runTest {
        val error = runCatching { ledger.save(TxDraft(TxType.EXPENSE, today, listOf(LineDraft("bca", "cat-salary", -1)))) }.exceptionOrNull()
        assertTrue(error is LedgerException)
        val noWallet = runCatching { ledger.save(TxDraft(TxType.EXPENSE, today, listOf(LineDraft("nope", "cat-food", -1)))) }.exceptionOrNull()
        assertEquals("Dompet tidak ditemukan", noWallet!!.message)
    }

    @Test fun billPaymentCreatesLinkedExpenseAndDeleteCascades() = runTest {
        val b = bill(name = "IPL", amount = 250_000, firstDueDate = LocalDate.of(2026, 9, 10))
        bills.save(b)
        bills.markPaid(b.id, today, 250_000, null, null, walletId = "bca")
        val record = db.recordDao().all().single()
        assertNotNull(record.transactionId)
        assertEquals(750_000L, balances().getValue("bca"))
        assertEquals(LocalDate.of(2026, 10, 10), bills.activeDue(bills.get(b.id)!!))

        records.deleteTransaction(record.transactionId!!)
        assertEquals(1_000_000L, balances().getValue("bca"))
        assertEquals(LocalDate.of(2026, 9, 10), bills.activeDue(bills.get(b.id)!!))
    }

    @Test fun noAmountNoTransactionAndRecordDeleteRemovesExpense() = runTest {
        val b = bill(firstDueDate = LocalDate.of(2026, 9, 10))
        bills.save(b)
        bills.markPaid(b.id, today, null, null, null)
        assertNull(db.recordDao().all().single().transactionId)

        val gas = stockItem()
        stock.create(gas)
        stock.refill(gas.id, today, 23_000, null, walletId = main)
        assertEquals(-23_000L, balances().getValue(main))
        val refill = db.recordDao().all().single { it.amount == 23_000L }
        records.softDelete(refill.id)
        assertEquals(0L, balances().getValue(main))
        assertTrue(db.ledgerDao().transaction(refill.transactionId!!)!!.deletedAt != null)
    }

    @Test fun editingLinkedTransactionUpdatesRecordAmount() = runTest {
        val b = bill(firstDueDate = LocalDate.of(2026, 9, 10))
        bills.save(b)
        bills.markPaid(b.id, today, 350_000, null, null, walletId = "bca")
        val txId = db.recordDao().all().single().transactionId!!
        ledger.save(TxDraft(TxType.EXPENSE, today, listOf(LineDraft("bca", "cat-bills", -365_000)), id = txId))
        assertEquals(365_000L, db.recordDao().all().single().amount)
        assertEquals(1, db.ledgerDao().lines(txId).size)
    }

    @Test fun adjustmentExcludedFromTotals() = runTest {
        assertEquals(-50_000L, ledger.adjustBalance("bca", 950_000))
        assertEquals(950_000L, ledger.balance("bca"))
        assertEquals(0L, ledger.adjustBalance("bca", 950_000))
        val sep = ledger.observeMonths(1).first().single().second
        assertEquals(0L, sep.expense)
        assertEquals(0L, sep.income)
    }

    @Test fun walletRemovalAndCategoryProtection() = runTest {
        ledger.saveWallet(WalletEntity("empty", "Kosong", WalletType.EWALLET, "📱", 0, today, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH))
        assertEquals(false, ledger.removeWallet("empty"))
        assertNotNull(db.ledgerDao().wallet("empty")!!.deletedAt)
        ledger.save(TxDraft(TxType.EXPENSE, today, listOf(LineDraft("bca", "cat-food", -1_000))))
        assertEquals(true, ledger.removeWallet("bca"))
        assertEquals(true, db.ledgerDao().wallet("bca")!!.archived)
        assertEquals(999_000L, ledger.balance("bca"))
        assertEquals("Dompet Utama tidak bisa dihapus", runCatching { ledger.removeWallet(main) }.exceptionOrNull()!!.message)
        val bills = db.ledgerDao().category("cat-bills")!!
        assertEquals("Kategori bawaan tidak bisa disembunyikan", runCatching { ledger.saveCategory(bills.copy(hidden = true)) }.exceptionOrNull()!!.message)
        ledger.saveCategory(bills.copy(name = "Tagihan rumah"))
        assertEquals("BILLS", db.ledgerDao().category("cat-bills")!!.systemKey)
    }

    @Test fun monthsSeriesHasEmptyMonths() = runTest {
        ledger.save(TxDraft(TxType.EXPENSE, today.minusMonths(2), listOf(LineDraft("bca", "cat-food", -10))))
        val months = ledger.observeMonths(6).first()
        assertEquals(6, months.size)
        assertEquals(YearMonth.of(2026, 9), months.last().first)
        assertEquals(10L, months[3].second.expense)
        assertEquals(0L, months.last().second.expense)
    }
}

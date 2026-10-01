package id.famos.app.core.ai

import id.famos.app.core.data.AssetRepository
import id.famos.app.core.data.BillRepository
import id.famos.app.core.data.StockRepository
import id.famos.app.core.db.FamosDatabase
import id.famos.app.testutil.asset
import id.famos.app.testutil.bill
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import id.famos.app.testutil.stockItem
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class AiSnapshotBuilderTest {
    private lateinit var db: FamosDatabase
    private val today = LocalDate.of(2026, 9, 27)
    private val clock = fixedClock(today)
    private lateinit var builder: AiSnapshotBuilder
    private lateinit var bills: BillRepository
    private lateinit var assets: AssetRepository
    private lateinit var stock: StockRepository

    @Before fun setUp() {
        db = inMemoryDb()
        bills = BillRepository(db, clock)
        assets = AssetRepository(db, clock)
        stock = StockRepository(db, clock)
        builder = AiSnapshotBuilder(db, assets, bills, stock, clock)
    }

    @After fun tearDown() = db.close()

    @Test fun excludesSensitiveAndDeleted() = runTest {
        val b = bill(name = "Listrik", firstDueDate = LocalDate.of(2026, 8, 10)).copy(
            accountRef = "ACC-9988776655", penaltyNote = "DENDA-RAHASIA", note = "NOTE-RAHASIA",
        )
        bills.save(b)
        bills.markPaid(b.id, LocalDate.of(2026, 8, 12), 350_000, "catatan-rahasia", "photos/p.jpg")
        assets.save(asset(name = "Motor").copy(plate = "B 1234 XYZ", note = "ASSET-NOTE"))
        stock.create(stockItem(name = "Gas").copy(note = "STOCK-NOTE"))
        val gone = bill(name = "Dihapus")
        bills.save(gone)
        bills.softDelete(gone.id)

        val json = builder.buildJson()
        listOf("ACC-9988776655", "DENDA-RAHASIA", "NOTE-RAHASIA", "catatan-rahasia", "photos/p.jpg", "B 1234 XYZ", "ASSET-NOTE", "STOCK-NOTE", "Dihapus")
            .forEach { assertFalse("leaked $it", json.contains(it)) }
        assertTrue(json.contains("Listrik"))
        assertTrue(json.contains("Motor"))
        assertTrue(json.contains("Gas"))
    }

    @Test fun paymentsLateDaysAndWindow() = runTest {
        val b = bill(name = "IPL", amount = 250_000, firstDueDate = LocalDate.of(2025, 6, 10))
        bills.save(b)
        bills.markPaid(b.id, LocalDate.of(2025, 6, 10), 250_000, null, null) // > 12 months ago
        bills.markPaid(b.id, LocalDate.of(2025, 7, 15), 250_000, null, null) // cycle 2025-07-10, late 5, still > 12 months
        bills.markPaid(b.id, LocalDate.of(2025, 10, 12), 250_000, null, null) // cycle 2025-08-10, late 63
        val snap = builder.build()
        val ipl = snap.bills.single()
        assertEquals(listOf("2025-10-12"), ipl.payments.map { it.date })
        assertEquals(63, ipl.payments.single().daysLate)
        assertEquals("2025-09-10", ipl.nextDue)
    }

    @Test fun financeAndWallets() = runTest {
        val ledger = id.famos.app.core.data.LedgerRepository(db, clock)
        ledger.save(id.famos.app.core.data.TxDraft(id.famos.app.core.domain.TxType.INCOME, today, listOf(id.famos.app.core.domain.LineDraft("wallet-main", "cat-salary", 10_000_000))))
        ledger.save(id.famos.app.core.data.TxDraft(id.famos.app.core.domain.TxType.EXPENSE, today, listOf(id.famos.app.core.domain.LineDraft("wallet-main", "cat-food", -250_000))))
        val snap = builder.build()
        assertEquals(listOf(WalletSnap("Utama", "CASH", 9_750_000)), snap.wallets)
        val sep = snap.finance.single { it.month == "2026-09" }
        assertEquals(10_000_000L, sep.income)
        assertEquals(250_000L, sep.expense)
        assertEquals(mapOf("Gaji" to 10_000_000L, "Makan" to 250_000L), sep.byCategory)
    }

    @Test fun monthlyTotals() = runTest {
        val b = bill(name = "Listrik", amount = 300_000, firstDueDate = LocalDate.of(2026, 7, 5))
        bills.save(b)
        bills.markPaid(b.id, LocalDate.of(2026, 7, 5), 300_000, null, null)
        bills.markPaid(b.id, LocalDate.of(2026, 8, 5), 330_000, null, null)
        val s = stockItem(name = "Gas", lastRefillDate = LocalDate.of(2026, 8, 1))
        stock.create(s)
        stock.refill(s.id, LocalDate.of(2026, 8, 20), 25_000, null)
        val snap = builder.build()
        assertEquals(12, snap.monthlyTotals.size)
        val aug = snap.monthlyTotals.single { it.month == "2026-08" }
        assertEquals(330_000L, aug.bills)
        assertEquals(25_000L, aug.stock)
        assertEquals(0L, aug.services)
        assertEquals("2026-09", snap.monthlyTotals.last().month)
    }
}

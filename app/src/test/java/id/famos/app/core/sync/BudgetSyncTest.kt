package id.famos.app.core.sync

import id.famos.app.core.budget.BudgetAlertMonitor
import id.famos.app.core.data.BudgetRepository
import id.famos.app.core.data.LedgerRepository
import id.famos.app.core.data.TxDraft
import id.famos.app.core.db.LedgerSeed
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
class BudgetSyncTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = FakeServer()

    @Test fun limitAndSpendingFromOnePhoneAlertTheOther() = runTest {
        val a = SyncTestDevice(server, backgroundScope, tmp.root)
        val b = SyncTestDevice(server, backgroundScope, tmp.root)
        a.join("u1", "Fadlan"); b.join("u2", "Rina")
        val budgetsA = BudgetRepository(a.db, a.clock, a.sync)
        val budgetsB = BudgetRepository(b.db, b.clock, b.sync)
        val ledgerA = LedgerRepository(a.db, a.clock, a.sync)
        val today = LocalDate.now(a.clock)
        val month = YearMonth.from(today)
        a.sync.uploadAll()

        budgetsA.setLimit("cat-food", month, 1_000_000, onlyThisMonth = false)
        b.sync.syncOnce()
        assertEquals(1_000_000L, budgetsB.limitFor("cat-food", month))

        ledgerA.save(TxDraft(TxType.EXPENSE, today, listOf(LineDraft(LedgerSeed.MAIN_WALLET, "cat-food", -850_000))))
        b.sync.syncOnce()

        val sent = mutableListOf<Int>()
        val monitorB = BudgetAlertMonitor(b.db, budgetsB, { _, threshold, _ -> sent += threshold }, b.clock)
        val rows = budgetsB.observeMonth(month).first()
        assertEquals(850_000L, rows.single().status.spent)
        monitorB.check(rows, month)
        assertEquals(listOf(80), sent)
        a.close(); b.close()
    }
}

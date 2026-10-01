package id.famos.app.core.sync

import id.famos.app.core.data.BudgetRepository
import id.famos.app.core.data.LedgerRepository
import id.famos.app.core.data.ReportRepository
import id.famos.app.core.data.SavedAdvice
import id.famos.app.core.data.TxDraft
import id.famos.app.core.db.LedgerSeed
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
class ReportSyncTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = FakeServer()

    @Test fun notesDiscussedAndAdviceReachThePartner() = runTest {
        val a = SyncTestDevice(server, backgroundScope, tmp.root)
        val b = SyncTestDevice(server, backgroundScope, tmp.root)
        a.join("u1", "Fadlan"); b.join("u2", "Rina")
        val ra = ReportRepository(a.db, a.clock, BudgetRepository(a.db, a.clock, a.sync), a.sync)
        val rb = ReportRepository(b.db, b.clock, BudgetRepository(b.db, b.clock, b.sync), b.sync)
        val month = YearMonth.from(LocalDate.now(a.clock)).minusMonths(1)
        a.sync.uploadAll()
        LedgerRepository(a.db, a.clock, a.sync).save(TxDraft(TxType.EXPENSE, month.atDay(5), listOf(LineDraft(LedgerSeed.MAIN_WALLET, "cat-food", -50_000))))

        ra.addNote(month, "Nabung 2 jt", "Fadlan")
        b.sync.syncOnce()
        assertEquals("Nabung 2 jt", rb.observe(month).first().notes.single().text)
        assertTrue(rb.observeUndiscussed(month).first())

        rb.setDiscussed(month, "Rina")
        a.sync.syncOnce()
        assertFalse(ra.observeUndiscussed(month).first())
        assertEquals("Rina", ra.observe(month).first().review!!.discussedBy)

        // Both phones save advice offline; after sync both hold the same whole result.
        a.remote.online = false
        b.remote.online = false
        ra.saveAdvice(month, SavedAdvice("Dari A", emptyList(), "fa", "m", "a"))
        rb.saveAdvice(month, SavedAdvice("Dari B", emptyList(), "fb", "m", "b"))
        a.remote.online = true
        b.remote.online = true
        a.sync.syncOnce(); b.sync.syncOnce(); a.sync.syncOnce()
        val adviceA = ra.observe(month).first().advice!!
        val adviceB = rb.observe(month).first().advice!!
        assertEquals(adviceA, adviceB)
        assertEquals(if (adviceA.prose == "Dari A") "fa" else "fb", adviceA.fingerprint)
        // The discussed mark survives the concurrent AI writes (per-field merge).
        assertEquals("Rina", ra.observe(month).first().review!!.discussedBy)
        a.close(); b.close()
    }
}

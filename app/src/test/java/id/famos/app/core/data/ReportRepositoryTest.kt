package id.famos.app.core.data

import id.famos.app.core.ai.BudgetAction
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxType
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
class ReportRepositoryTest {
    private lateinit var db: FamosDatabase
    private val clock = fixedClock(LocalDate.of(2026, 10, 1))
    private val sep = YearMonth.of(2026, 9)
    private val oct = YearMonth.of(2026, 10)
    private lateinit var budgets: BudgetRepository
    private lateinit var ledger: LedgerRepository
    private lateinit var reports: ReportRepository

    @Before fun setUp() {
        db = inMemoryDb()
        budgets = BudgetRepository(db, clock)
        ledger = LedgerRepository(db, clock)
        reports = ReportRepository(db, clock, budgets)
    }

    @After fun tearDown() = db.close()

    private suspend fun spend(date: LocalDate, cat: String, amount: Long) =
        ledger.save(TxDraft(TxType.EXPENSE, date, listOf(LineDraft("wallet-main", cat, -amount))))

    private suspend fun seedHistory() {
        listOf(6, 7, 8).forEach { m -> spend(LocalDate.of(2026, m, 5), "cat-groceries", 2_000_000) }
        spend(LocalDate.of(2026, 9, 5), "cat-groceries", 2_900_000)
        spend(LocalDate.of(2026, 9, 6), "cat-food", 400_000)
    }

    @Test fun observeBuildsReport() = runTest {
        seedHistory()
        budgets.setLimit("cat-food", sep, 300_000, false)
        val r = reports.observe(sep).first()
        assertTrue(r.hasData)
        assertEquals(3_300_000, r.numbers.summary.expense)
        assertEquals(listOf("cat-groceries", "cat-food"), r.numbers.changes.map { it.categoryId })
        assertEquals("cat-food", r.budgets.single().category.id)
        assertEquals(300_000L, r.nextLimits["cat-food"])
        assertFalse(r.discussed)
    }

    @Test fun notesFlowAcrossMonths() = runTest {
        reports.addNote(sep, "  Nabung 2 jt ", "Rina")
        val note = reports.observe(oct).first().lastNotes.single()
        assertEquals("Nabung 2 jt", note.text)
        assertEquals("Rina", note.authorName)
        assertEquals(note.id, reports.observe(sep).first().notes.single().id)
        reports.setAchieved(note.id, true)
        assertEquals(true, reports.observe(oct).first().lastNotes.single().achieved)
        reports.editNote(note.id, "Nabung 3 jt")
        assertEquals("Nabung 3 jt", reports.observe(oct).first().lastNotes.single().text)
        reports.deleteNote(note.id)
        assertTrue(reports.observe(oct).first().lastNotes.isEmpty())
        assertEquals("Catatan 1–200 karakter", runCatching { reports.addNote(sep, "  ", null) }.exceptionOrNull()!!.message)
        assertTrue(runCatching { reports.addNote(sep, "x".repeat(201), null) }.isFailure)
    }

    @Test fun discussedAndUndo() = runTest {
        seedHistory()
        assertTrue(reports.observeUndiscussed(sep).first())
        reports.setDiscussed(sep, "Rina")
        assertFalse(reports.observeUndiscussed(sep).first())
        assertEquals("Rina", reports.observe(sep).first().review!!.discussedBy)
        reports.setDiscussed(sep, null)
        assertTrue(reports.observeUndiscussed(sep).first())
        assertFalse(reports.observeUndiscussed(YearMonth.of(2020, 1)).first())
    }

    @Test fun adviceStaleAfterNewTransaction() = runTest {
        seedHistory()
        val fp = reports.numbers(sep).fingerprint
        reports.saveAdvice(sep, SavedAdvice("Oke", listOf(BudgetAction("cat-food", 500_000)), fp, "m", "2026-10-01T00:00:00Z"))
        val r = reports.observe(sep).first()
        assertEquals("Oke", r.advice!!.prose)
        assertFalse(r.adviceStale)
        spend(LocalDate.of(2026, 9, 20), "cat-food", 10_000)
        assertTrue(reports.observe(sep).first().adviceStale)
    }

    @Test fun applyActionSetsNextMonthBudget() = runTest {
        reports.applyAction(sep, BudgetAction("cat-food", 1_500_000))
        assertEquals(1_500_000L, budgets.limitFor("cat-food", oct))
        assertEquals(1_500_000L, reports.observe(sep).first().nextLimits["cat-food"])
        assertEquals(0L, budgets.limitFor("cat-food", sep))
    }

    @Test fun emptyMonth() = runTest {
        val r = reports.observe(YearMonth.of(2020, 1)).first()
        assertFalse(r.hasData)
        assertEquals(0L, r.numbers.summary.expense)
        assertNull(r.advice)
    }
}

package id.famos.app.core.reminder

import id.famos.app.core.data.BudgetRepository
import id.famos.app.core.data.LedgerRepository
import id.famos.app.core.data.ReportRepository
import id.famos.app.core.data.TxDraft
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxType
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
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
class MonthlyReportReminderTest {
    private lateinit var db: FamosDatabase
    private val clock = fixedClock(LocalDate.of(2026, 10, 1))
    private val posted = mutableListOf<YearMonth>()
    private lateinit var reminder: MonthlyReportReminder

    @Before fun setUp() {
        db = inMemoryDb()
        reminder = MonthlyReportReminder(db, ReportRepository(db, clock, BudgetRepository(db, clock))) { posted += it }
    }

    @After fun tearDown() = db.close()

    private suspend fun spendIn(month: YearMonth) = LedgerRepository(db, clock)
        .save(TxDraft(TxType.EXPENSE, month.atDay(10), listOf(LineDraft("wallet-main", "cat-food", -10_000))))

    @Test fun onceOnDayOne() = runTest {
        spendIn(YearMonth.of(2026, 9))
        reminder.run(LocalDate.of(2026, 10, 1))
        reminder.run(LocalDate.of(2026, 10, 1))
        reminder.run(LocalDate.of(2026, 10, 2))
        assertEquals(listOf(YearMonth.of(2026, 9)), posted)
    }

    @Test fun catchUpWithinFirstWeekOnly() = runTest {
        spendIn(YearMonth.of(2026, 9))
        reminder.run(LocalDate.of(2026, 10, 8))
        assertEquals(emptyList<YearMonth>(), posted)
        reminder.run(LocalDate.of(2026, 10, 3))
        assertEquals(listOf(YearMonth.of(2026, 9)), posted)
    }

    @Test fun noTransactionsNoReminder() = runTest {
        reminder.run(LocalDate.of(2026, 10, 1))
        assertEquals(emptyList<YearMonth>(), posted)
    }
}

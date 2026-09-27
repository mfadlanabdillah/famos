package id.famos.app.core.data

import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.domain.IntervalSource
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import id.famos.app.testutil.stockItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class StockRepositoryTest {
    private lateinit var db: FamosDatabase
    private val today = LocalDate.of(2026, 5, 1)
    private val clock = fixedClock(today)
    private lateinit var stock: StockRepository
    private lateinit var records: RecordRepository

    @Before fun setUp() {
        db = inMemoryDb()
        stock = StockRepository(db, clock)
        records = RecordRepository(db, clock, stock)
    }

    @After fun tearDown() = db.close()

    @Test fun createRecordsInitialRefill() = runTest {
        val item = stockItem(lastRefillDate = LocalDate.of(2026, 4, 20))
        stock.create(item)
        assertEquals(listOf(LocalDate.of(2026, 4, 20)), stock.refillDates(item.id))
        val s = stock.status(stock.get(item.id)!!)
        assertEquals(IntervalSource.ESTIMATE, s.source)
        assertEquals(LocalDate.of(2026, 5, 4), s.effectiveDue)
    }

    @Test fun refillLearnsIntervalAndClearsSnooze() = runTest {
        val item = stockItem(lastRefillDate = LocalDate.of(2026, 4, 20))
        stock.create(item)
        stock.snooze(item.id, 3)
        assertEquals(today.plusDays(3), stock.get(item.id)!!.snoozedUntil)
        val s = stock.refill(item.id, today, 32_000, null)
        val updated = stock.get(item.id)!!
        assertEquals(today, updated.lastRefillDate)
        assertNull(updated.snoozedUntil)
        assertEquals(11, s.intervalDays)
        assertEquals(IntervalSource.HISTORY, s.source)
        assertEquals(today.plusDays(11), s.effectiveDue)
    }

    @Test fun deletingLatestRefillRollsBack() = runTest {
        val item = stockItem(lastRefillDate = LocalDate.of(2026, 4, 20))
        stock.create(item)
        stock.refill(item.id, today, null, null)
        val latest = records.observeFor(item.id).first().first { it.doneAt == today }
        records.softDelete(latest.id)
        assertEquals(LocalDate.of(2026, 4, 20), stock.get(item.id)!!.lastRefillDate)
    }

    @Test fun updateKeepsLastRefillDate() = runTest {
        val item = stockItem()
        stock.create(item)
        stock.update(item.copy(name = "Gas 12 kg", lastRefillDate = LocalDate.of(2020, 1, 1)))
        val updated = stock.get(item.id)!!
        assertEquals("Gas 12 kg", updated.name)
        assertEquals(item.lastRefillDate, updated.lastRefillDate)
    }
}
